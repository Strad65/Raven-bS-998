package keystrokesmod.module.impl.combat;

import keystrokesmod.event.PostUpdateEvent;
import keystrokesmod.event.SendPacketEvent;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.utility.PacketsHandler;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;
import net.minecraft.network.play.client.C02PacketUseEntity;
import net.minecraft.network.play.client.C07PacketPlayerDigging;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.network.play.client.C09PacketHeldItemChange;
import net.minecraft.util.BlockPos;
import net.minecraft.util.EnumFacing;

/** Runs without a world or network connection. A queued packet only gets dispatched on replay. */
public final class AutoBlockPacketCheck {
   public static void main(String[] args) {
      KillAura aura = ModuleManager.killAura = new KillAura();
      aura.setEnabled(true);
      aura.autoBlockMode.setValue(8);
      check(aura.isBlinkMode(), "Blink mode index changed");

      PacketsHandler packets = new PacketsHandler();
      ItemStack sword = new ItemStack(new ItemSword(Item.ToolMaterial.IRON));
      C08PacketPlayerBlockPlacement block = new C08PacketPlayerBlockPlacement(sword);
      C07PacketPlayerDigging release = new C07PacketPlayerDigging(
         C07PacketPlayerDigging.Action.RELEASE_USE_ITEM, BlockPos.ORIGIN, EnumFacing.DOWN);
      C02PacketUseEntity attack = new C02PacketUseEntity() {
         @Override public Action getAction() {
            return Action.ATTACK;
         }
      };

      packets.onSendPacket(new SendPacketEvent(block));
      check(!packets.isSwordInUse(), "a cancelled or buffered press started blocking");
      packets.allowDispatch(block);
      packets.onPostUpdate(new PostUpdateEvent());
      check(!packets.allowDispatch(attack), "attack during a multi-tick hold");
      packets.allowDispatch(new C07PacketPlayerDigging(
         C07PacketPlayerDigging.Action.START_DESTROY_BLOCK, BlockPos.ORIGIN, EnumFacing.DOWN));
      packets.allowDispatch(new C09PacketHeldItemChange(1));
      check(!packets.allowDispatch(attack), "digging or a slot change was mistaken for a release");

      packets.onSendPacket(new SendPacketEvent(release));
      packets.onPostUpdate(new PostUpdateEvent());
      check(!packets.allowDispatch(attack), "release still buffered");
      packets.allowDispatch(release);
      check(!packets.allowDispatch(attack), "attack on the release tick");
      packets.onPostUpdate(new PostUpdateEvent());
      check(packets.allowDispatch(attack), "attack blocked after the release tick");

      packets.allowDispatch(block);
      aura.autoBlockMode.setValue(1);
      check(packets.allowDispatch(attack), "Blink changed Vanilla mode");
      aura.setEnabled(false);
      ModuleManager.autoBlock = new AutoBlock();
      ModuleManager.autoBlock.setEnabled(true);
      check(!packets.allowDispatch(attack), "standalone AutoBlock missed a held sword");
   }

   private static void check(boolean condition, String message) {
      if (!condition) {
         throw new AssertionError(message);
      }
   }
}
