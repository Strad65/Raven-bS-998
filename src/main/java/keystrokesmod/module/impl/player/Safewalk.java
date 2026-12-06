package keystrokesmod.module.impl.player;

import keystrokesmod.event.PrePlayerInputEvent;
import keystrokesmod.event.PreUpdateEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.script.ScriptDefaults;
import keystrokesmod.script.model.Simulation;
import keystrokesmod.script.model.Vec3;
import keystrokesmod.utility.Utils;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

public class Safewalk extends Module {
    private SliderSetting motion;
    public static ButtonSetting blocksOnly;
    public static ButtonSetting pitchCheck;
    public static ButtonSetting disableOnForward;
    public static ButtonSetting legit;

    private SliderSetting edgeOffsetMin;
    private SliderSetting edgeOffsetMax;
    private SliderSetting unsneakDelayMin;
    private SliderSetting unsneakDelayMax;
    private SliderSetting sneakOnJump;

    public static ButtonSetting sneakKeyPressed;
    public static ButtonSetting holdingBlocks;
    public static ButtonSetting rmbDown;
    public static ButtonSetting lookingDown;
    public static ButtonSetting disableForward;

    public boolean isSneaking;
    private boolean wasOn;
    private boolean setSneaking;

    private static final double HW = 0.3;
    private static final double[][] CORNERS = {
        {-HW, -HW}, {HW, -HW}, {-HW, HW}, {HW, HW}
    };

    // NaN 表示当前还没有为这次探出边缘抽取阈值。
    private double activeEdgeOffset = Double.NaN;

    private int sneakJumpDelayTicks;
    private int sneakJumpStartTick = -1;
    private int unsneakDelayTicks;
    private int unsneakStartTick = -1;

    public Safewalk() {
        super("Safewalk", Module.category.player, 0);

        this.registerSetting(this.motion =
            new SliderSetting("Motion", "x", 1.0, 0.5, 1.2, 0.01));
        this.registerSetting(blocksOnly = new ButtonSetting("Blocks only", true));
        this.registerSetting(disableOnForward = new ButtonSetting("Disable on forward", false));
        this.registerSetting(pitchCheck = new ButtonSetting("Pitch check", false));
        this.registerSetting(legit = new ButtonSetting("Legit", false));

        this.registerSetting(this.edgeOffsetMin =
            new SliderSetting("Edge offset min", " blocks", 0.0, 0.0, 0.3, 0.01));
        this.registerSetting(this.edgeOffsetMax =
            new SliderSetting("Edge offset max", " blocks", 0.0, 0.0, 0.3, 0.01));
        this.registerSetting(this.unsneakDelayMin =
            new SliderSetting("Unsneak delay min", "ms", 50.0, 50.0, 300.0, 5.0));
        this.registerSetting(this.unsneakDelayMax =
            new SliderSetting("Unsneak delay max", "ms", 50.0, 50.0, 300.0, 5.0));
        this.registerSetting(this.sneakOnJump =
            new SliderSetting("Sneak on jump", "ms", 50.0, 50.0, 300.0, 5.0));

        this.registerSetting(sneakKeyPressed = new ButtonSetting("Sneak key pressed", false));
        this.registerSetting(holdingBlocks = new ButtonSetting("Holding blocks", false));
        this.registerSetting(rmbDown = new ButtonSetting("RMB down", false));
        this.registerSetting(lookingDown = new ButtonSetting("Looking down", false));
        this.registerSetting(disableForward = new ButtonSetting("Disable on forward", false));
    }

    @Override
    public void guiUpdate() {
        boolean legitMode = legit.isToggled();

        blocksOnly.setVisible(!legitMode, this);
        disableOnForward.setVisible(!legitMode, this);
        pitchCheck.setVisible(!legitMode, this);

        this.edgeOffsetMin.setVisible(legitMode, this);
        this.edgeOffsetMax.setVisible(legitMode, this);
        this.unsneakDelayMin.setVisible(legitMode, this);
        this.unsneakDelayMax.setVisible(legitMode, this);
        this.sneakOnJump.setVisible(legitMode, this);
        sneakKeyPressed.setVisible(legitMode, this);
        holdingBlocks.setVisible(legitMode, this);
        rmbDown.setVisible(legitMode, this);
        lookingDown.setVisible(legitMode, this);
        disableForward.setVisible(legitMode, this);
    }

    @Override
    public String getInfo() {
        if (!legit.isToggled()) {
            return "";
        }

        int a = (int) this.unsneakDelayMin.getInput();
        int b = (int) this.unsneakDelayMax.getInput();
        return a == b ? a + "ms" : Math.min(a, b) + "-" + Math.max(a, b) + "ms";
    }

    @Override
    public void onDisable() {
        this.reset();
    }

    @Override
    public void onUpdate() {
        double multiplier = this.motion.getInput();
        if (multiplier != 1.0 && mc.thePlayer.onGround
            && Utils.isMoving() && safewalkSettingsMet()) {
            mc.thePlayer.motionX *= multiplier;
            mc.thePlayer.motionZ *= multiplier;
        }
    }

    public static boolean canSafeWalk() {
        return ModuleManager.safeWalk != null
            && ModuleManager.safeWalk.isEnabled()
            && !legit.isToggled()
            && safewalkSettingsMet();
    }

    private static boolean safewalkSettingsMet() {
        if (ModuleManager.scaffold.isEnabled) {
            return false;
        }

        if (blocksOnly.isToggled()) {
            ItemStack held = mc.thePlayer.getHeldItem();
            if (held == null || !(held.getItem() instanceof ItemBlock)) {
                return false;
            }
        }

        if (disableOnForward.isToggled() && mc.thePlayer.moveForward > -0.2) {
            return false;
        }

        return !pitchCheck.isToggled() || mc.thePlayer.rotationPitch >= 70.0F;
    }

    public boolean legitScafSettingsMet() {
        if (!Utils.tabbedIn() || ModuleManager.scaffold.isEnabled) {
            return false;
        }

        if (holdingBlocks.isToggled()) {
            ItemStack held = mc.thePlayer.getHeldItem();
            if (held == null || !(held.getItem() instanceof ItemBlock)) {
                return false;
            }
        }

        if (disableForward.isToggled() && mc.thePlayer.moveForward > -0.2) {
            return false;
        }

        if (lookingDown.isToggled() && mc.thePlayer.rotationPitch < 70.0F) {
            return false;
        }

        if (sneakKeyPressed.isToggled() != Utils.isBindDown(mc.gameSettings.keyBindSneak)) {
            return false;
        }

        return !rmbDown.isToggled() || Utils.keybinds.isMouseDown(1);
    }

    private static double sampleRange(SliderSetting first, SliderSetting second) {
        double a = first.getInput();
        double b = second.getInput();

        if (a == b) {
            return a;
        }

        return Utils.randomizeDouble(Math.min(a, b), Math.max(a, b));
    }

    // 保留原来的概率取整：例如 1.2 tick，有 20% 概率取 2 tick。
    private static int randomRoundTicks(double ticks) {
        int base = (int) ticks;
        double fraction = ticks - base;
        return base + (fraction > 0.0 && Utils.randomizeDouble(0.0, 1.0) < fraction ? 1 : 0);
    }

    private void reset() {
        this.activeEdgeOffset = Double.NaN;
        this.setSneaking = false;
        this.sneakJumpDelayTicks = 0;
        this.unsneakDelayTicks = 0;
        this.sneakJumpStartTick = -1;
        this.unsneakStartTick = -1;

        if (!this.wasOn) {
            return;
        }

        this.wasOn = false;
        if (mc.thePlayer == null) {
            return;
        }

        if (!Utils.tabbedIn()) {
            if (mc.thePlayer.isSneaking()) {
                Utils.setSneak(false);
            }
        } else {
            boolean keyDown = Utils.sneakDown();
            if (mc.thePlayer.isSneaking() != keyDown) {
                Utils.setSneak(keyDown);
            }
        }
    }

    @SubscribeEvent
    public void onPrePlayerInput(PrePlayerInputEvent e) {
        if (!legit.isToggled()) {
            return;
        }

        if (!this.legitScafSettingsMet()) {
            this.reset();
        } else if (!this.setSneaking) {
            e.setSneak(false);
        }
    }

    @SubscribeEvent
    public void onPreUpdate(PreUpdateEvent e) {
        if (!legit.isToggled()) {
            if (this.wasOn) {
                this.reset();
            }
            return;
        }

        if (!this.legitScafSettingsMet()) {
            this.reset();
            return;
        }

        this.wasOn = true;

        if (Utils.jumpDown()
            && mc.thePlayer.onGround
            && (mc.thePlayer.moveForward != 0.0F || mc.thePlayer.moveStrafing != 0.0F)
            && this.sneakOnJump.getInput() > 0.0) {
            this.sneakJumpStartTick = mc.thePlayer.ticksExisted;
            this.sneakJumpDelayTicks = randomRoundTicks(this.sneakOnJump.getInput() / 50.0);
            this.pressSneak(true);
            return;
        }

        Vec3 position = new Vec3(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
        Simulation sim = Simulation.create();

        if (mc.thePlayer.isSneaking()) {
            sim.setForward(mc.thePlayer.moveForward / 0.3F);
            sim.setStrafe(mc.thePlayer.moveStrafing / 0.3F);
            sim.setSneak(false);
        }

        sim.tick();
        double offset = this.computeEdgeOffset(sim.getPosition(), position);

        if (Double.isNaN(offset) || offset <= 0.0) {
            this.activeEdgeOffset = Double.NaN;
        } else {
            if (Double.isNaN(this.activeEdgeOffset)) {
                this.activeEdgeOffset = sampleRange(this.edgeOffsetMin, this.edgeOffsetMax);
            }

            if (offset > this.activeEdgeOffset) {
                this.pressSneak(true);
                return;
            }
        }

        if (this.setSneaking) {
            this.tryReleaseSneak();
        }
    }

    private void pressSneak(boolean resetDelay) {
        Utils.setSneak(true);
        this.setSneaking = true;

        if (resetDelay) {
            this.unsneakStartTick = -1;
        }
    }

    private void tryReleaseSneak() {
        int now = mc.thePlayer.ticksExisted;

        if (this.unsneakStartTick == -1 && this.sneakJumpStartTick == -1) {
            this.unsneakStartTick = now;
            double delayMs = sampleRange(this.unsneakDelayMin, this.unsneakDelayMax);

            // 沿用原模块语义：50ms 在首次允许松开的 tick 就松开。
            this.unsneakDelayTicks = randomRoundTicks((delayMs - 50.0) / 50.0);
        }

        boolean waitingForJump = this.sneakJumpStartTick != -1
            && now - this.sneakJumpStartTick < this.sneakJumpDelayTicks;
        boolean waitingForUnsneak = this.unsneakStartTick != -1
            && now - this.unsneakStartTick < this.unsneakDelayTicks;

        if (waitingForJump || waitingForUnsneak) {
            this.pressSneak(false);
            return;
        }

        Utils.setSneak(false);
        this.setSneaking = false;
        this.unsneakStartTick = -1;
        this.sneakJumpStartTick = -1;
    }

    private double computeEdgeOffset(Vec3 predicted, Vec3 current) {
        int floorY = (int) (predicted.y - 0.01);
        double best = Double.NaN;

        for (double[] corner : CORNERS) {
            int bx = (int) Math.floor(current.x + corner[0]);
            int bz = (int) Math.floor(current.z + corner[1]);

            if (ScriptDefaults.world.getBlockAt(bx, floorY, bz).name.equals("air")) {
                continue;
            }

            double offX = Math.abs(predicted.x - (bx + (predicted.x < bx + 0.5 ? 0 : 1)));
            double offZ = Math.abs(predicted.z - (bz + (predicted.z < bz + 0.5 ? 0 : 1)));
            boolean xDiff = (int) Math.floor(predicted.x) != bx;
            boolean zDiff = (int) Math.floor(predicted.z) != bz;

            double cornerDist = Math.max(xDiff ? offX : 0.0, zDiff ? offZ : 0.0);
            best = Double.isNaN(best) ? cornerDist : Math.min(best, cornerDist);
        }

        return best;
    }
}
