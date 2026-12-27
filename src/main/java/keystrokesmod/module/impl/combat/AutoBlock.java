package keystrokesmod.module.impl.combat;

import keystrokesmod.event.PostMotionEvent;
import keystrokesmod.event.PreEntityVelocityEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.event.entity.EntityJoinWorldEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

public class AutoBlock extends Module {
   private final AutoBlockController controller;

   public AutoBlock() {
      super("AutoBlock", Module.category.combat, 0);
      this.controller = new AutoBlockController(this);
   }

   @Override
   public void onEnable() {
      this.controller.reset();
   }

   @Override
   public void onDisable() {
      this.controller.reset();
   }

   public boolean isFakeBlocking() {
      return this.controller.isFakeBlocking();
   }

   public static boolean isTimingBlocks() {
      return activeController() != null;
   }

   static AutoBlockController activeController() {
      KillAura aura = ModuleManager.killAura;
      if (aura != null && aura.isEnabled()) {
         if (aura.isBlinkMode()) {
            return aura.blinkBlock;
         }
         if (KillAura.target != null && aura.autoBlockMode.getInput() > 0.0) {
            return null;
         }
      }
      AutoBlock standalone = ModuleManager.autoBlock;
      return standalone != null && standalone.isEnabled() ? standalone.controller : null;
   }

   @SubscribeEvent
   public void onPostMotion(PostMotionEvent e) {
      if (activeController() == this.controller) {
         this.controller.tick();
      } else {
         this.controller.reset();
      }
   }

   @SubscribeEvent
   public void onRenderTick(TickEvent.RenderTickEvent e) {
      this.controller.onRenderTick(e);
   }

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onSendPacket(SendPacketEvent e) {
      if (activeController() == this.controller) {
         this.controller.onSendPacket(e);
      }
   }

   @SubscribeEvent
   public void onPreEntityVelocity(PreEntityVelocityEvent e) {
      this.controller.onPreEntityVelocity(e);
   }

   @SubscribeEvent
   public void onWorldJoin(EntityJoinWorldEvent e) {
      if (e.entity == mc.thePlayer) {
         this.controller.onWorldChange();
      }
   }

   @SubscribeEvent
   public void onMouse(MouseEvent e) {
      if (activeController() == this.controller) {
         this.controller.onMouse(e);
      }
   }
}
