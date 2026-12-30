package keystrokesmod.clickgui;

import java.awt.Color;
import keystrokesmod.clickgui.components.impl.CategoryComponent;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.utility.profile.ProfileModule;
import net.minecraft.client.gui.GuiTextField;

import static keystrokesmod.clickgui.GuiStyle.*;

final class DropdownSkin {
   static final int SEARCH_WIDTH = 112;
   private static final int[] COLORS = {
      0xFFFF928D, 0xFF79E2C5, 0xFF8DC6FF, 0xFFFFCE80, 0xFFBFA8FF,
      0xFFFFAF71, 0xFFECA8D5, 0xFF95C1E3, 0xFF90B7FF, 0xFFB0E19C, 0xFF8AD4DF
   };
   private static final int EDGE = 0xFF394056, INK = 0xFF111622;

   static int accent(int index) {
      if (!Gui.rainBowOutlines.isToggled()) return COLORS[index];
      return Color.HSBtoRGB(System.currentTimeMillis() % 18000 / 18000f + index * 0.065f, 0.45f, 1);
   }

   static void toolbar(GuiStyle ui, GuiTextField search, int cx, int cy) {
      int x = cx - 72;
      if (!Gui.removeWatermark.isToggled()) {
         cut(x - 81, cy - 11, 77, 23, INK);
         icon(-1, x - 76, cy, -1);
         ui.label("§lRaven", x - 48, cy, 43, TEXT);
      }
      cut(x, cy - 11, 144, 23, search.isFocused() ? ACCENT : EDGE);
      cut(x + 1, cy - 10, 142, 21, INK);
      icon(SEARCH, x + 7, cy, search.isFocused() ? ACCENT : MUTED);
      search.xPosition = x + 24;
      search.yPosition = cy - 4;
      if (!search.isFocused() && search.getText().isEmpty()) {
         ui.label("Search", x + 24, cy, 60, MUTED);
         ui.label("Ctrl + F", x + 94, cy, 46, MUTED);
      } else search.drawTextBox();
      boolean hover = ui.over(x + 148, cy - 11, 77, 23);
      cut(x + 148, cy - 11, 77, 23, hover ? HOVER : INK);
      ui.label("Reset layout", x + 155, cy, 66, hover ? TEXT : LABEL);
   }

   static void panel(GuiStyle ui, CategoryComponent category, int x, int y, int w, int header, int h,
                     boolean open, float hover, int enabled) {
      int cy = y + header / 2;
      int accent = ui.accent;
      int tint = mix(0xFF171D2B, accent, 0.08f + 0.12f * hover);
      softBorder(x, y, w, h, 0x6B000000 | (tint & 0xFFFFFF));
      cut(x, y, w, h, 0xB0000000 | (tint & 0xFFFFFF));
      cut(x + 1, y + 1, w - 2, h - 2, 0xEC171D2B);
      cut(x + 1, y + 1, w - 2, header - 2, mix(0xFF21293B, 0xFF2D354C, hover));
      rect(x + 3, y, w - 6, 1, mix(tint, accent, 0.38f + 0.24f * hover));
      rect(x + 4, y + 1, 15, 1, accent);
      icon(category.category.ordinal(), x + 8, cy, accent);
      ui.label("§l" + category.name, x + 26, cy, w - 68, TEXT);
      String count = String.valueOf(enabled);
      ui.label(count, x + w - 27 - ui.width(count), cy, 18, enabled > 0 ? accent : MUTED);
      icon(open ? DOWN : RIGHT, x + w - 19, cy, open ? accent : MUTED);
      if (h > header) rect(x + 2, y + header - 1, w - 4, 1, EDGE);
   }

   static void module(GuiStyle ui, Module mod, int x, int y, int w, int h, boolean expanded, float hover) {
      boolean on = mod.isEnabled();
      int cy = y + h / 2;
      int color = mix(on ? ui.accent : expanded ? TEXT : LABEL, on ? mix(ui.accent, TEXT, 0.33f) : TEXT, hover);
      if (mod.script != null && mod.script.error) color = 0xFFFF7078;
      if (mod instanceof ProfileModule && on && !((ProfileModule)mod).saved) color = 0xFFFFC783;
      if (hover > 0 || expanded) rect(x + 3, y, w - 6, h, mix(expanded ? 0xFF222B3E : 0xFF171D2B, 0xFF2C364B, hover));
      if (on) {
         rect(x + 3, y + 1, w - 6, h - 2, (ui.accent & 0xFFFFFF) | 0x17000000);
         rect(x + 3, y + 2, 2, h - 4, ui.accent);
      }
      ui.label(mod.getName(), x + 11, cy, w - 35, color);
      int mark = expanded ? ui.accent : mix(0xFF68728E, ui.accent, hover);
      rect(x + w - 17, cy, 7, 1, mark);
      if (!expanded) rect(x + w - 14, cy - 3, 1, 7, mark);
   }

   static void settingBackground(GuiStyle ui, int x, int y, int w, int height) {
      rect(x + 3, y, w - 6, height, INK);
      rect(x + 3, y, 2, height, (ui.accent & 0xFFFFFF) | 0x50000000);
   }
}
