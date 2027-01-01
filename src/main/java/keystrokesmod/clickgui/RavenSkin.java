package keystrokesmod.clickgui;

import java.awt.Color;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.clickgui.components.impl.BindComponent;
import keystrokesmod.clickgui.components.impl.CategoryComponent;
import keystrokesmod.clickgui.components.impl.GroupComponent;
import keystrokesmod.clickgui.components.impl.SliderComponent;
import keystrokesmod.clickgui.components.impl.SelectorComponent;
import keystrokesmod.clickgui.components.impl.StyleComponent;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.profile.ProfileModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import static keystrokesmod.clickgui.GuiStyle.rect;

/** Original Raven appearance, using the same input and settings model as the other layouts. */
final class RavenSkin {
   static final int WIDTH = 92;
   private static final Item[] ITEMS = {
      Items.diamond_sword, Items.diamond_boots, Items.golden_apple, Items.map, Items.ender_eye,
      Items.gold_ingot, Items.slime_ball, Items.clock, Items.compass, Items.book, Items.redstone
   };
   private static final ItemStack[][] ICONS = new ItemStack[ITEMS.length][2];

   static void logo(int width, int height, long elapsed) {
      int cx = width / 2, cy = height / 4;
      int shift = Math.round(30 * (float)Math.pow(Math.max(0, 1 - elapsed / 500f), 3));
      FontRenderer font = Minecraft.getMinecraft().fontRendererObj;
      for (int i = 0; i < 6; i++) {
         String letter = i == 5 ? "bS" : "raven".substring(i, i + 1);
         int x = cx + (i == 5 ? shift + 1 : -shift) - font.getStringWidth(letter) / 2;
         font.drawStringWithShadow(letter, x, cy + (i == 5 ? 30 : i * 10 - 25), Utils.getChroma(2, (5 - i) * 300L));
      }
      rect(cx - 10 - shift, cy - 29, 1, 72, -1);
      rect(cx + 10 + shift, cy - 29, 1, 72, -1);
      int length = (int)Math.min(21, (elapsed - 650) * 21 / 650);
      rect(cx - 10, cy - 29, length, 1, -1);
      rect(cx + 11 - length, cy + 42, length, 1, -1);
   }

   static void panel(CategoryComponent c, int x, int y, int height, boolean hover) {
      boolean active = c.opened || hover;
      boolean rainbow = active && Gui.rainBowOutlines.isToggled();
      GuiStyle.softBorder(x - 2, y, WIDTH + 4, height, 0x38202437);
      RenderUtils.drawRoundedGradientOutlinedRectangle(x - 2, y, x + WIDTH + 2, y + height, 10, 0x6E000000,
         rainbow ? RenderUtils.setAlpha(Utils.getChroma(2, 0L), 0.35) : 0x80516395,
         rainbow ? RenderUtils.setAlpha(Utils.getChroma(2, 700L), 0.35) : 0x80614385);
      drawItem(c.category, x + 1, y + 4, active);
      FontRenderer font = Minecraft.getMinecraft().fontRendererObj;
      String title = c.category.name();
      font.drawString(title, x + (c.opened ? (WIDTH - font.getStringWidth(title)) / 2 : 12), y + 4, 0xFFDCDCDC, false);
   }

   private static void drawItem(Module.category category, int x, int y, boolean active) {
      int id = category.ordinal(), variant = active ? 1 : 0;
      ItemStack stack = ICONS[id][variant];
      if (stack == null) {
         stack = new ItemStack(ITEMS[id]);
         if (active && category == Module.category.player) stack.setItemDamage(1);
         else if (active) stack.addEnchantment(Enchantment.unbreaking, 2);
         ICONS[id][variant] = stack;
      }
      GlStateManager.pushMatrix();
      GlStateManager.translate(x, y, 0);
      GlStateManager.scale(0.55f, 0.55f, 0.55f);
      RenderHelper.enableGUIStandardItemLighting();
      GlStateManager.enableDepth();
      Minecraft.getMinecraft().getRenderItem().renderItemAndEffectIntoGUI(stack, 0, 0);
      GlStateManager.disableDepth();
      RenderHelper.disableStandardItemLighting();
      GlStateManager.disableBlend();
      GlStateManager.popMatrix();
   }

   static void module(Module mod, int x, int y, float hover) {
      if (hover > 0) RenderUtils.drawRoundedRectangle(x, y, x + WIDTH, y + 16, 8, Math.round(120 * hover) << 24);
      int color = mod.isEnabled() ? GuiStyle.mix(0xFF189AFF, 0xFF70C3FF, hover) : GuiStyle.mix(0xFFC0C0C0, -1, hover);
      if (mod.script != null && mod.script.error) color = 0xFFFF5050;
      if (mod instanceof ProfileModule && mod.isEnabled() && !((ProfileModule)mod).saved) color = 0xFF72BCFA;
      FontRenderer font = Minecraft.getMinecraft().fontRendererObj;
      font.drawStringWithShadow(mod.getName(), x + (WIDTH - font.getStringWidth(mod.getName())) / 2f, y + 4, color);
   }

   static void setting(GuiStyle ui, Module mod, Component row) {
      if (row instanceof StyleComponent) {
         row.render(ui);
         return;
      }
      int x = row.x, y = row.y;
      int color = -1;
      boolean shadow = true;
      String text;
      if (row instanceof SelectorComponent) {
         SelectorComponent choice = (SelectorComponent)row;
         String selected = choice.count() == 0 ? "-" : choice.option(choice.index());
         text = row.setting.getName() + "  §e< " + selected + " >";
      } else if (row instanceof SliderComponent) {
         SliderComponent slider = (SliderComponent)row;
         SliderSetting setting = (SliderSetting)row.setting;
         double value = setting.getInput();
         float fill = (float)(slider.fraction(value) * row.width);
         RenderUtils.drawRoundedRectangle(x, y + 11, x + row.width, y + 15, 4, 0xFF444647);
         if (fill > 0) RenderUtils.drawRoundedRectangle(x, y + 11, x + fill, y + 15, 4,
            Color.HSBtoRGB(System.currentTimeMillis() % 11000L / 11000f, 0.75f, 0.9f));
         text = setting.getName() + ": " + (setting.isString ? "§e" : "§b") + slider.valueText(value);
      } else if (row.setting instanceof ButtonSetting) {
         ButtonSetting button = (ButtonSetting)row.setting;
         text = (button.isMethodButton ? "[=]  " : button.isToggled() ? "[+]  " : "[-]  ") + button.getName();
         if (button.isToggled()) color = 0xFF14FF00;
         shadow = false;
      } else if (row instanceof GroupComponent) {
         text = (((GroupComponent)row).isOpened() ? "[v]  " : "[>]  ") + row.setting.getName();
         shadow = false;
      } else {
         Color[] gradient = row.setting == null && mod.isHidden() ? Theme.hiddenBind : Theme.descriptor;
         color = Theme.getGradient(gradient[0], gradient[1], 0);
         if (row.setting instanceof DescriptionSetting) {
            text = ((DescriptionSetting)row.setting).getDesc();
         } else {
            BindComponent bind = (BindComponent)row;
            String name = row.setting == null ? "Current bind" : row.setting.getName();
            text = bind.binding ? "Press a key..." : name + ": '§e" + bind.currentKey() + "§r'";
            if (row.setting == null && !mod.canBeEnabled()) text = "Module cannot be bound.";
         }
      }
      GlStateManager.pushMatrix();
      GlStateManager.scale(0.5f, 0.5f, 0.5f);
      Minecraft.getMinecraft().fontRendererObj.drawString(text, x * 2, (y + (shadow ? 3 : 4)) * 2, color, shadow);
      GlStateManager.popMatrix();
   }
}
