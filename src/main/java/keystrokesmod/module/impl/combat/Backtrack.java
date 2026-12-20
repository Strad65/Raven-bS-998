package keystrokesmod.module.impl.combat;

import keystrokesmod.event.GameTickEvent;
import keystrokesmod.event.RunGameLoopEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.render.HUD;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.network.Packet;
import net.minecraft.network.play.INetHandlerPlayClient;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraft.network.play.server.S18PacketEntityTeleport;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.TimeUnit;

public class Backtrack extends Module {
    private static final int MAX_PACKETS = 128;
    private static final double MAX_DISTANCE = 6.0;
    private static final double MAX_DISTANCE_SQ = MAX_DISTANCE * MAX_DISTANCE;

    public final SliderSetting targetMode = new SliderSetting("Target mode", 0, new String[]{"On Attack", "Always"});
    private final SliderSetting style = new SliderSetting("Style", 0, new String[]{"Smooth", "Pulse"});
    public final SliderSetting delay = new SliderSetting("Delay", "ms", 80, 0, 2000, 10);
    private final SliderSetting minDelay = new SliderSetting("Min delay", "ms", "Fixed", 0, 0, 2000, 10);
    private final SliderSetting nextDelay = new SliderSetting("Next delay", "ms", 0, 0, 2000, 10);
    private final SliderSetting minRange = new SliderSetting("Min range", 2.0, 0, MAX_DISTANCE, 0.1);
    public final SliderSetting maxRange = new SliderSetting("Max range", 3.0, 0, MAX_DISTANCE, 0.1);
    private final ButtonSetting smart = new ButtonSetting("Smart", true);
    public final ButtonSetting weaponsOnly = new ButtonSetting("Weapons only", true);
    public final ButtonSetting botCheck = new ButtonSetting("Bot check", true);
    public final ButtonSetting teams = new ButtonSetting("Teams", true);
    public final ButtonSetting invisibles = new ButtonSetting("Invisibles", false);
    public final SliderSetting showPosition = new SliderSetting("Show position", 1, new String[]{"Off", "On"});

    private final Deque<Movement> movements = new ArrayDeque<>();
    private EntityPlayer target;
    private boolean automatic;
    private boolean replaying;
    private int activeDelay;
    private long pulseStart;
    private long nextStart;

    public Backtrack() {
        super("Backtrack", Module.category.combat, 0);
        registerSetting(targetMode);
        registerSetting(style);
        registerSetting(delay);
        registerSetting(minDelay);
        registerSetting(nextDelay);
        registerSetting(minRange);
        registerSetting(maxRange);
        registerSetting(smart);
        registerSetting(weaponsOnly);
        registerSetting(botCheck);
        registerSetting(teams);
        registerSetting(invisibles);
        registerSetting(showPosition);
    }

    @Override
    public String getInfo() {
        return (movements.isEmpty() ? delay.getInputAsInt() : activeDelay) + "ms";
    }

    @Override
    public void onEnable() {
        automatic = targetMode.getInputAsInt() == 1;
        nextStart = nowMillis();
    }

    @Override
    public void onDisable() {
        selectTarget(null);
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        if (target != null && event.world == target.worldObj) {
            movements.clear();
            target = null;
            nextStart = nowMillis();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onAttack(SendPacketEvent event) {
        if (!(event.getPacket() instanceof C02PacketUseEntity) || !mc.isCallingFromMinecraftThread()
                || targetMode.getInputAsInt() != 0 || !canTrack()) {
            return;
        }
        C02PacketUseEntity packet = (C02PacketUseEntity) event.getPacket();
        if (packet.getAction() == C02PacketUseEntity.Action.ATTACK) {
            Entity entity = packet.getEntityFromWorld(mc.theWorld);
            EntityPlayer player = entity instanceof EntityPlayer ? (EntityPlayer) entity : null;
            automatic = false;
            selectTarget(player != null && isValid(player) ? player : null);
        }
    }

    @SubscribeEvent
    public void onTick(GameTickEvent event) {
        boolean always = targetMode.getInputAsInt() == 1;
        if (automatic != always) {
            selectTarget(null);
            automatic = always;
        }
        if (!canTrack()) {
            selectTarget(null);
        } else if (automatic) {
            selectTarget(findNearest());
        } else if (target != null && (!isCurrentTarget() || !isValid(target)
                || mc.thePlayer.getDistanceSqToEntity(target) > MAX_DISTANCE_SQ)) {
            selectTarget(null);
        }
    }

    private boolean canTrack() {
        return Utils.nullCheck() && !mc.isSingleplayer() && mc.thePlayer.isEntityAlive()
                && !mc.thePlayer.isSpectator() && (!weaponsOnly.isToggled() || Utils.holdingWeapon());
    }

    private boolean isValid(EntityPlayer player) {
        return player.isEntityAlive() && !player.isSpectator() && (invisibles.isToggled() || !player.isInvisible())
                && Utils.isValidCombatTarget(player, teams.isToggled(), botCheck.isToggled());
    }

    private EntityPlayer findNearest() {
        EntityPlayer nearest = null;
        double best = maxRange.getInput();
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        for (EntityPlayer player : mc.theWorld.playerEntities) {
            if (player == mc.thePlayer || mc.thePlayer.getDistanceSqToEntity(player) > MAX_DISTANCE_SQ) {
                continue;
            }
            double distance = Utils.distanceToBox(eyes, hitBox(player));
            if (distance <= best && isValid(player)) {
                nearest = player;
                best = distance;
            }
        }
        return nearest;
    }

    private boolean isCurrentTarget() {
        return target != null && Utils.nullCheck() && target.worldObj == mc.theWorld
                && mc.theWorld.getEntityByID(target.getEntityId()) == target && mc.getNetHandler() != null;
    }

    private void selectTarget(EntityPlayer player) {
        if (target != player) {
            flush();
            target = player;
        }
    }

    // NetHandlerPlayClient is entered first on Netty and again on the client thread.
    // Only intercept the latter so vanilla orders these packets with spawns and removals.
    public boolean delayMovement(Packet<INetHandlerPlayClient> packet) {
        if (!mc.isCallingFromMinecraftThread() || !isEnabled() || replaying || !isCurrentTarget()) {
            return false;
        }

        Vec3 position = targetPosition(packet);
        if (position == null) {
            return false;
        }

        long now = nowMillis();
        if (!canTrack() || !isValid(target) || !shouldDelay(position) || movements.size() >= MAX_PACKETS) {
            flush();
            return false;
        }
        if (movements.isEmpty()) {
            int maximum = delay.getInputAsInt();
            if (now < nextStart || maximum <= 0 || !inRange(hitBox(target))) {
                return false;
            }
            int minimum = minDelay.getInputAsInt();
            activeDelay = minimum > 0 && minimum < maximum ? Utils.randomizeInt(minimum, maximum) : maximum;
            pulseStart = now;
        }
        movements.addLast(new Movement(packet, position, now));
        return true;
    }

    private Vec3 targetPosition(Packet<?> packet) {
        if (packet instanceof S14PacketEntity) {
            S14PacketEntity move = (S14PacketEntity) packet;
            if (move.getEntity(mc.theWorld) == target) {
                Vec3 base = movements.isEmpty() ? serverPosition() : movements.getLast().position;
                return base.addVector(move.func_149062_c() / 32.0, move.func_149061_d() / 32.0, move.func_149064_e() / 32.0);
            }
        } else if (packet instanceof S18PacketEntityTeleport) {
            S18PacketEntityTeleport teleport = (S18PacketEntityTeleport) packet;
            if (teleport.getEntityId() == target.getEntityId()) {
                return new Vec3(teleport.getX() / 32.0, teleport.getY() / 32.0, teleport.getZ() / 32.0);
            }
        }
        return null;
    }

    private Vec3 serverPosition() {
        return new Vec3(target.serverPosX / 32.0, target.serverPosY / 32.0, target.serverPosZ / 32.0);
    }

    private boolean shouldDelay(Vec3 position) {
        double distanceSq = mc.thePlayer.getDistanceSq(position.xCoord, position.yCoord, position.zCoord);
        if (distanceSq > MAX_DISTANCE_SQ) {
            return false;
        }
        if (!smart.isToggled()) {
            return true;
        }

        // The entity can still be moving towards the last position vanilla applied.
        Vec3 applied = serverPosition();
        if (distanceSq < mc.thePlayer.getDistanceSqToEntity(target)
                || distanceSq < mc.thePlayer.getDistanceSq(applied.xCoord, applied.yCoord, applied.zCoord)) {
            return false;
        }
        Vec3 eyes = mc.thePlayer.getPositionEyes(1.0F);
        AxisAlignedBB current = hitBox(target);
        double latest = Utils.distanceToBox(eyes, boxAt(current, position));
        return latest >= Utils.distanceToBox(eyes, current)
                && latest >= Utils.distanceToBox(eyes, boxAt(current, applied));
    }

    private AxisAlignedBB boxAt(AxisAlignedBB box, Vec3 position) {
        return box.offset(position.xCoord - target.posX, position.yCoord - target.posY, position.zCoord - target.posZ);
    }

    private static AxisAlignedBB hitBox(EntityPlayer player) {
        float border = player.getCollisionBorderSize();
        return player.getEntityBoundingBox().expand(border, border, border);
    }

    private boolean inRange(AxisAlignedBB box) {
        double distance = Utils.distanceToBox(mc.thePlayer.getPositionEyes(1.0F), box);
        double maximum = maxRange.getInput();
        return distance >= Math.min(minRange.getInput(), maximum) && distance <= maximum;
    }

    @SubscribeEvent
    public void onGameLoop(RunGameLoopEvent event) {
        if (movements.isEmpty()) {
            return;
        }
        if (!isCurrentTarget() || !canTrack() || !target.isEntityAlive()) {
            selectTarget(null);
            return;
        }
        long now = nowMillis();
        int duration = Math.min(activeDelay, delay.getInputAsInt());
        if (duration <= 0) {
            flush();
            return;
        }
        if (style.getInputAsInt() == 1) {
            if (now - pulseStart >= duration) {
                flush();
                return;
            }
        } else {
            while (!movements.isEmpty() && now - movements.getFirst().time >= duration) {
                replayFirst();
            }
        }

        if (!movements.isEmpty()) {
            catchUpToRange();
        }
        // A partial replay can aim interpolation past a newer, closer position.
        // Resolve that before the next entity tick, even if no new packet arrives.
        if (!movements.isEmpty() && !shouldDelay(movements.getLast().position)) {
            flush();
        }
    }

    private void catchUpToRange() {
        AxisAlignedBB box = hitBox(target);
        if (inRange(box)) {
            return;
        }
        // Vanilla interpolates posX/Y/Z over several ticks. Stop at the first
        // in-range server position even while the visible player is catching up.
        while (!movements.isEmpty() && !inRange(boxAt(box, serverPosition()))) {
            replayFirst();
        }
    }

    private void flush() {
        if (movements.isEmpty()) {
            return;
        }
        if (isCurrentTarget()) {
            while (!movements.isEmpty()) {
                replayFirst();
            }
        } else {
            movements.clear();
        }
    }

    private void replayFirst() {
        replaying = true;
        try {
            movements.removeFirst().packet.processPacket(mc.getNetHandler());
        } finally {
            replaying = false;
        }
        if (movements.isEmpty()) {
            nextStart = nowMillis() + nextDelay.getInputAsInt();
        }
    }

    @SubscribeEvent
    public void onRenderWorld(RenderWorldLastEvent event) {
        if (!movements.isEmpty() && showPosition.getInputAsInt() == 1 && isCurrentTarget()) {
            int color = Theme.getGradient(HUD.theme.getInputAsInt(), 0.0);
            RenderUtils.drawPlayerBoundingBox(target, movements.getLast().position, Utils.mergeAlpha(color, 64));
        }
    }

    private static long nowMillis() {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
    }

    private static class Movement {
        final Packet<INetHandlerPlayClient> packet;
        final Vec3 position;
        final long time;

        Movement(Packet<INetHandlerPlayClient> packet, Vec3 position, long time) {
            this.packet = packet;
            this.position = position;
            this.time = time;
        }
    }
}
