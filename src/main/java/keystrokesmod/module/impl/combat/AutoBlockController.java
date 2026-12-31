package keystrokesmod.module.impl.combat;

import static keystrokesmod.Raven.mc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import keystrokesmod.Raven;
import keystrokesmod.event.PreEntityVelocityEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.world.AntiBot;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.BlockUtils;
import keystrokesmod.utility.PacketUtils;
import keystrokesmod.utility.ReflectionUtils;
import keystrokesmod.utility.RotationUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityGolem;
import net.minecraft.entity.monster.EntityMob;
import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.Packet;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Mouse;

/**
 * Port of OpenB4's {@code xyz.daikirai.module.combat.AutoBlockModule}.
 *
 * <p>Holds the use-item key for a short duration while an enemy is in range so the
 * server receives a block packet right before/after each hit, optionally faking the
 * client-side block animation (force block animation) and optionally lagging the
 * outgoing packet stream (lag chance / lag duration) in the same way OpenB4 does.
 *
 * <p>Mapping notes versus the source module:
 * <ul>
 *    <li>{@code PacketQueue} -&gt; a local held-packet list guarded by {@link SendPacketEvent}.</li>
 *    <li>{@code isFakeBlocking()} -&gt; {@link ReflectionUtils#setItemInUse(boolean)} which is the
 *        same client-side block animation switch used by KillAura/NoSlow in this client.</li>
 *    <li>{@code onSendPacket}/{@code onKnockback}/{@code onPostMotion} -&gt; the equivalent Forge
 *        events of this client ({@link SendPacketEvent}, {@link PreEntityVelocityEvent},
 *        the post-motion tick).</li>
 *    <li>{@code PlayerUtils/BotCheck/Hypixel} helpers -&gt; {@link Utils}, {@link AntiBot} and
 *        {@link RotationUtils}.</li>
 * </ul>
 */
final class AutoBlockController {
   private static final Random RANDOM = new Random();

   private final Module owner;
   private final List<Setting> settings;
   private final SliderSetting maxHurtTime = new SliderSetting("Max hurt time", "ms", 100.0, 0.0, 500.0, 50.0);
   private final SliderSetting maxHoldDuration = new SliderSetting("Max hold duration", "ms", 150.0, 50.0, 1000.0, 50.0);
   private final SliderSetting randomHoldDuration = new SliderSetting("Random hold duration", "ms", 0.0, 0.0, 1000.0, 50.0);
   private final SliderSetting cooldown = new SliderSetting("Cooldown", "ms", 250.0, 0.0, 1000.0, 50.0);
   private final SliderSetting range = new SliderSetting("Range", 3.0, 1.0, 6.1, 0.1);
   private final ButtonSetting disableBlockOutOfRange = new ButtonSetting("Disable block out of range", false);
   private final ButtonSetting disableWhileChasing = new ButtonSetting("Disable while chasing", false);
   private final ButtonSetting forceBlockAnimation = new ButtonSetting("Force block animation", false);
   private final ButtonSetting ignoreMobs = new ButtonSetting("Ignore mobs", false);
   private final ButtonSetting ignoreTeammates;
   private final ButtonSetting onlyWhileLeftClicking = new ButtonSetting("Only while left clicking", false);
   private final ButtonSetting onlyWhileRightClicking = new ButtonSetting("Only while right clicking", false);
   private final ButtonSetting onlyWhileTargeting = new ButtonSetting("Only while targeting", false);
   private final SliderSetting lagChance = new SliderSetting("Lag chance", "%", 0.0, 0.0, 100.0, 2.0);
   private final SliderSetting lagDuration = new SliderSetting("Lag duration", "ms", 200.0, 10.0, 800.0, 10.0);
   private final ButtonSetting flushOnAttack = new ButtonSetting("Flush on attack", true);
   private final ButtonSetting flushOnInteractItem = new ButtonSetting("Flush on interact item", true);

   /** Outgoing packets held while {@link #lagging} is active (replacement for OpenB4's PacketQueue). */
   private final List<Packet<?>> heldPackets = new ArrayList<>();

   /** True while the client is only pretending to block (block animation without a block packet). */
   private boolean fakeBlocking;

   private int holdTicks;
   private int cooldownTicks;
   private boolean hadSword;

   private boolean lagging;
   private long lagUntil;
   private boolean startLag;
   private boolean flush;
   private int lagAccumulator;

   private double rangeValue;
   private double rangeSq;

   AutoBlockController(Module owner) {
      this.owner = owner;
      // ProfileManager uses each setting name as a key within its module.
      this.ignoreTeammates = new ButtonSetting(owner instanceof KillAura ? "Blink ignore teammates" : "Ignore teammates", true);
      this.settings = Arrays.asList(
         this.maxHurtTime, this.maxHoldDuration, this.randomHoldDuration, this.cooldown, this.range,
         this.disableBlockOutOfRange, this.disableWhileChasing, this.forceBlockAnimation, this.ignoreMobs,
         this.ignoreTeammates, this.onlyWhileLeftClicking, this.onlyWhileRightClicking, this.onlyWhileTargeting,
         this.lagChance, this.lagDuration, this.flushOnAttack, this.flushOnInteractItem
      );
      this.settings.forEach(owner::registerSetting);
      this.updateRange();
   }

   void setVisible(boolean visible) {
      for (Setting setting : this.settings) {
         setting.setVisible(visible, this.owner);
      }
   }

   boolean isHolding() {
      return this.holdTicks > 0;
   }

   boolean mustWaitForRelease() {
      return this.isHolding() || mc.thePlayer.isUsingItem() || Raven.packetsHandler.mustWaitForSwordRelease();
   }

   void prepareAttack() {
      if (this.isHolding() || mc.thePlayer.isUsingItem() || mc.gameSettings.keyBindUseItem.isKeyDown()
         || Mouse.isButtonDown(1) && !this.rightClickOnly()) {
         return;
      }

      // A pending attack may flush the release, but the attack itself must wait for the next tick.
      if (this.lagging && this.flushOnAttack.isToggled()) {
         this.stopLag();
      }
      this.releaseStaleBlock();
   }

   private void releaseStaleBlock() {
      // Slot changes can clear local item use without vanilla sending RELEASE_USE_ITEM.
      if (!this.lagging && Raven.packetsHandler.isSwordInUse() && !Raven.packetsHandler.C07.sentCurrentTick.get()
         && !mc.thePlayer.isUsingItem() && !mc.gameSettings.keyBindUseItem.isKeyDown()) {
         mc.getNetHandler().addToSendQueue(new C07PacketPlayerDigging(
            C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN));
      }
   }

   /** Mirrors OpenB4's {@code Module#isFakeBlocking()} hook. */
   boolean isFakeBlocking() {
      return this.fakeBlocking;
   }

   void reset() {
      this.hadSword = false;
      this.flush = false;
      this.startLag = false;
      this.stopLag();
      this.applyFakeBlocking(false);
      if (this.holdTicks > 0) {
         this.holdTicks = 0;
         this.releaseUseItem();
      }

      this.cooldownTicks = 0;
   }

   private boolean rightClickOnly() {
      return this.onlyWhileRightClicking.isToggled()
         || this.owner instanceof KillAura && ((KillAura)this.owner).manualBlock.isToggled();
   }

   private boolean takeoverRightClickBlock(boolean right, boolean sword) {
      return this.rightClickOnly()
         && right
         && sword
         && mc.thePlayer.isUsingItem()
         && mc.gameSettings.keyBindUseItem.isKeyDown();
   }

   void tick() {
      if (!Utils.nullCheck()) {
         this.onWorldChange();
         return;
      }

      if (this.flush) {
         this.flush = false;
         if (this.lagging) {
            this.stopLag();
         }
      }

      if (this.startLag) {
         this.startLag = false;
         if (!this.lagging) {
            this.lagging = true;
         }

         this.lagUntil = System.currentTimeMillis() + (long)(int)this.lagDuration.getInput();
      }

      boolean right = Mouse.isButtonDown(1);
      boolean sword = Utils.holdingSword();
      boolean rightClickOnly = this.rightClickOnly();
      boolean manual = right && !rightClickOnly;
      boolean keepHeld = manual || right && !sword;
      boolean hurtTimeOk = this.hurtTimeOk();
      boolean animate = this.forceBlockAnimation.isToggled();
      boolean eligible = (hurtTimeOk || animate) && (!rightClickOnly || right) && this.canBlock() && this.conditions();
      this.applyFakeBlocking(animate && eligible);
      boolean block = eligible && hurtTimeOk;

      if (this.cooldownTicks > 0) {
         this.cooldownTicks--;
      }

      if (this.holdTicks > 0) {
         this.holdTicks--;
         if (!block || this.holdTicks == 0) {
            this.holdTicks = 0;
            if (!keepHeld) {
               this.release();
            }
         }
      } else if (block && !manual && this.cooldownTicks == 0) {
         this.releaseStaleBlock();
         // With "Only while right clicking", vanilla has already started using the sword
         // when the button goes down. Adopt that use for this timed hold instead of
         // waiting for a release that this controller would otherwise never send.
         boolean takeover = this.takeoverRightClickBlock(right, sword);
         if (this.mustWaitForRelease() && !takeover) {
            return;
         }

         int hold = (int)Math.ceil((double)(int)this.maxHoldDuration.getInput() / 50.0);
         int random = 0;
         if (!(this.randomHoldDuration.getInput() <= this.randomHoldDuration.getMin())) {
            random = (int)Math.ceil((double)(int)this.randomHoldDuration.getInput() / 50.0);
            random = Math.min(RANDOM.nextInt(random + 1), RANDOM.nextInt(random + 1));
         }

         this.holdTicks = hold + random;
         if (!takeover) {
            pressUseItem();
         }
      }

      if (rightClickOnly && right && !sword && this.hadSword) {
         pressUseItem();
      }

      this.hadSword = sword;
   }

   void onRenderTick(TickEvent.RenderTickEvent e) {
      if (!this.lagging || e.phase == TickEvent.Phase.START) {
         return;
      }

      if (System.currentTimeMillis() >= this.lagUntil) {
         this.stopLag();
      }
   }

   void onSendPacket(SendPacketEvent e) {
      if (e.isCanceled() || !Utils.nullCheck() || mc.isSingleplayer()) {
         return;
      }

      Packet<?> packet = e.getPacket();
      if (this.lagging) {
         if (packet instanceof C02PacketUseEntity) {
            if (this.flushOnAttack.isToggled() && ((C02PacketUseEntity)packet).getAction() == C02PacketUseEntity.Action.ATTACK) {
               this.flush = true;
            }
         } else if (packet instanceof C08PacketPlayerBlockPlacement
            && this.flushOnInteractItem.isToggled()
            && !isSword(((C08PacketPlayerBlockPlacement)packet).getStack())) {
            this.flush = true;
         }

         this.heldPackets.add(packet);
         e.setCanceled(true);
      } else if (packet instanceof C08PacketPlayerBlockPlacement) {
         C08PacketPlayerBlockPlacement placement = (C08PacketPlayerBlockPlacement)packet;
         if (placement.getPlacedBlockDirection() == 255 && isSword(placement.getStack()) && this.rollLag()) {
            this.startLag = true;
         }
      }
   }

   void onPreEntityVelocity(PreEntityVelocityEvent e) {
      if (!Utils.nullCheck()) {
         return;
      }

      S12PacketEntityVelocity packet = e.packet;
      if (packet.getEntityID() != mc.thePlayer.getEntityId()) {
         return;
      }

      if (this.holdTicks > 0) {
         this.holdTicks = 0;
         this.release();
      }
   }

   void onWorldChange() {
      this.discardHeldPackets();
      this.lagAccumulator = 0;
      this.reset();
   }

   void onMouse(MouseEvent e) {
      if (e.button != 1 || !e.buttonstate || !Utils.nullCheck()) {
         return;
      }

      // In Blink, an initial vanilla press would bypass the hurt-time and cooldown checks.
      boolean timedRightClick = this.owner instanceof KillAura && KillAura.target != null && this.rightClickOnly();
      if ((this.disableBlockOutOfRange.isToggled() || timedRightClick)
         && this.canBlock()
         && !BlockUtils.isInteractable(mc.objectMouseOver)
         && !this.lookingAtBot()) {
         e.setCanceled(true);
      }
   }

   private void updateRange() {
      double value = this.range.getInput();
      if (value != this.rangeValue) {
         this.rangeValue = value;
         double expanded = value + 1.2;
         this.rangeSq = expanded * expanded;
      }
   }

   private boolean hurtTimeOk() {
      int ticks = (int)Math.ceil((double)(int)this.maxHurtTime.getInput() / 50.0);
      return mc.thePlayer.hurtTime <= ticks;
   }

   private boolean canBlock() {
      return Utils.nullCheck() && mc.currentScreen == null && Utils.holdingSword();
   }

   private boolean conditions() {
      if (this.onlyWhileTargeting.isToggled() && !this.targetMatches(this.ignoreMobs.isToggled() ? 0 : 1)) {
         return false;
      }

      if (this.onlyWhileLeftClicking.isToggled() && !Utils.isClicking()) {
         return false;
      }

      return this.enemyInRange();
   }

   private boolean enemyInRange() {
      this.updateRange();
      if (this.range.getInput() >= this.range.getMax()) {
         return true;
      }

      if (this.owner instanceof KillAura) {
         return KillAura.target != null && this.canBlockAgainst(KillAura.target);
      }

      for (Entity entity : mc.theWorld.loadedEntityList) {
         if (entity instanceof EntityLivingBase && this.canBlockAgainst((EntityLivingBase)entity)) {
            return true;
         }
      }
      return false;
   }

   private boolean canBlockAgainst(EntityLivingBase living) {
      if (living == mc.thePlayer || living.deathTime != 0 || AntiBot.isBot(living)
         || mc.thePlayer.getDistanceSqToEntity(living) > this.rangeSq) {
         return false;
      }

      if (living instanceof EntityPlayer) {
         if (Utils.isFriended((EntityPlayer)living)) {
            return false;
         }
      } else if (this.ignoreMobs.isToggled() || !isMob(living)) {
         return false;
      }

      return !(this.disableWhileChasing.isToggled() && awayFromPlayer(living))
         && RotationUtils.isPossibleToHit(living, this.rangeValue, RotationUtils.getRotations(living))
         && !(this.ignoreTeammates.isToggled() && Utils.isTeammate(living));
   }

   /** Same target sources OpenB4's {@code PlayerUtils.targetMatches} uses (KillAura + crosshair). */
   private boolean targetMatches(int type) {
      Entity mouseOver = mc.objectMouseOver != null ? mc.objectMouseOver.entityHit : null;
      return matches(KillAura.target, type) || matches(mouseOver, type);
   }

   private static boolean matches(Entity entity, int type) {
      if (entity == null) {
         return false;
      }

      switch (type) {
         case 0:
            return entity instanceof EntityPlayer;
         case 1:
            return entity instanceof EntityPlayer || isMob(entity);
         default:
            return true;
      }
   }

   /** Same mob set as OpenB4's {@code DamageTagsModule.isMob}. */
   private static boolean isMob(Entity entity) {
      return entity instanceof EntityMob || entity instanceof EntityGolem || entity instanceof EntitySlime;
   }

   private boolean lookingAtBot() {
      return mc.objectMouseOver != null
         && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY
         && AntiBot.isBot(mc.objectMouseOver.entityHit);
   }

   private static boolean awayFromPlayer(EntityLivingBase entity) {
      double distance = mc.thePlayer.getDistanceSqToEntity(entity);
      return distance > 1.0 && !facingPlayer(entity, 90.0F);
   }

   private static boolean facingPlayer(EntityLivingBase entity, float fov) {
      float yawToPlayer = yawBetween(entity.posX, entity.posZ, mc.thePlayer.posX, mc.thePlayer.posZ);
      double delta = MathHelper.wrapAngleTo180_double((double)(yawToPlayer - entity.rotationYaw));
      return Math.abs(delta) <= (double)fov;
   }

   private static float yawBetween(double fromX, double fromZ, double toX, double toZ) {
      double dx = toX - fromX;
      double dz = toZ - fromZ;
      return (float)(Math.atan2(dz, dx) * 180.0 / Math.PI) - 90.0F;
   }

   private boolean rollLag() {
      if (this.lagChance.getInput() <= this.lagChance.getMin() || mc.isSingleplayer()) {
         return false;
      }

      this.lagAccumulator += (int)this.lagChance.getInput();
      if (this.lagAccumulator >= 100) {
         this.lagAccumulator -= 100;
         return true;
      }

      return false;
   }

   private void stopLag() {
      this.flush = false;
      this.lagging = false;
      this.flushHeldPackets();
   }

   private void flushHeldPackets() {
      if (this.heldPackets.isEmpty()) {
         return;
      }

      if (Utils.nullCheck()) {
         List<Packet<?>> packets = new ArrayList<>(this.heldPackets);
         this.heldPackets.clear();

         for (Packet<?> packet : packets) {
            PacketUtils.sendPacketNoEvent(packet);
         }
      } else {
         this.heldPackets.clear();
      }
   }

   private void discardHeldPackets() {
      this.lagging = false;
      this.flush = false;
      this.startLag = false;
      this.heldPackets.clear();
   }

   private void release() {
      this.releaseUseItem();
      if (!(this.cooldown.getInput() <= this.cooldown.getMin())) {
         this.cooldownTicks = (int)Math.ceil((double)(int)this.cooldown.getInput() / 50.0);
      }
   }

   private void applyFakeBlocking(boolean state) {
      if (mc.thePlayer != null && !mc.thePlayer.isUsingItem()
         && (state != this.fakeBlocking || state && mc.thePlayer.getItemInUseCount() == 0)) {
         ReflectionUtils.setItemInUse(state);
      }
      this.fakeBlocking = state;
   }

   private static boolean isSword(ItemStack stack) {
      return stack != null && stack.getItem() instanceof ItemSword;
   }

   private static void pressUseItem() {
      int key = mc.gameSettings.keyBindUseItem.getKeyCode();
      KeyBinding.setKeyBindState(key, true);
      KeyBinding.onTick(key);
   }

   private void releaseUseItem() {
      KeyBinding use = mc.gameSettings.keyBindUseItem;
      boolean manual = mc.thePlayer != null && mc.currentScreen == null && Mouse.isButtonDown(1) && !this.rightClickOnly();
      // setKeyBindState does not clear the click queued by onTick. Undo one unconsumed press on interruption.
      if (!manual && use.isKeyDown() && (mc.thePlayer == null || !mc.thePlayer.isUsingItem())) {
         use.isPressed();
      }
      KeyBinding.setKeyBindState(use.getKeyCode(), manual);
   }
}
