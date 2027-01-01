package keystrokesmod.clickgui;

import keystrokesmod.clickgui.components.impl.CategoryComponent;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.utility.profile.ProfileModule;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiTextField;

import static keystrokesmod.clickgui.Frost.*;
import static keystrokesmod.clickgui.GuiStyle.clip;
import static keystrokesmod.clickgui.GuiStyle.endClip;
import static keystrokesmod.clickgui.GuiStyle.mix;
import static keystrokesmod.clickgui.GuiStyle.rect;

final class ModernSkin {
   final FrostRenderer paint = new FrostRenderer();
   private final UiTransition focus = new UiTransition(120, 170);
   private final UiTransition commandHover = new UiTransition(120, 165);
   private final UiTransition resetHover = new UiTransition(120, 165);
   ModernAtlas atlas;

   void prepare(int scale) {
      if (atlas != null && atlas.scale == scale) return;
      if (atlas != null) atlas.dispose();
      atlas = new ModernAtlas(scale);
   }

   void begin(GuiStyle ui, GuiTextField search, int cx, int cy) {
      paint.begin(atlas.scale);
      boolean brand = !Gui.removeWatermark.isToggled();
      int left = cx - SEARCH_WIDTH / 2, right = left + SEARCH_WIDTH;
      int x = left - (brand ? SIDE_WIDTH : 5);
      int top = cy - TOOLBAR_HEIGHT / 2;
      float active = focus.update(search.isFocused(), ui.frameTime());
      paint.glass(x, top, right + SIDE_WIDTH - x, TOOLBAR_HEIGHT, PANEL_RADIUS, active);
      if (brand) {
         String name = "Raven";
         atlas.text(name, x + (SIDE_WIDTH - atlas.width(name, Type.TITLE)) / 2, cy, PRIMARY, Type.TITLE);
      }
      paint.surface(left, top + 4, SEARCH_WIDTH, TOOLBAR_HEIGHT - 8, CONTROL_RADIUS,
         mix(FIELD, Frost.FIELD_HOVER, active), INNER_STROKE + 0.13f * active);
      search.xPosition = left + 9;
      search.yPosition = cy - 4;
      if (!search.isFocused() && search.getText().isEmpty()) {
         atlas.text("Search modules", left + 9, cy, BODY, Type.LABEL);
         atlas.text("Ctrl F", right - 9 - atlas.width("Ctrl F", Type.DESCRIPTION), cy, MUTED, Type.DESCRIPTION);
      } else {
         search.drawTextBox();
      }
      float hovered = resetHover.update(ui.over(right, top, SIDE_WIDTH, TOOLBAR_HEIGHT), ui.frameTime());
      if (hovered > 0) paint.surface(right + 5, top + 4, SIDE_WIDTH - 10, TOOLBAR_HEIGHT - 8, CONTROL_RADIUS, alpha(HOVER, hovered), 0);
      String reset = "Reset layout";
      atlas.text(reset, right + (SIDE_WIDTH - atlas.width(reset, Type.LABEL)) / 2, cy, mix(BODY, PRIMARY, hovered), Type.LABEL);
   }

   void commandPanel(int right, int height, GuiTextField input, int mx, int my) {
      paint.glass(right - 200, 0, 200, height, PANEL_RADIUS, 0);
      paint.surface(right - 178, height - 100, 150, 20, CONTROL_RADIUS, FIELD, input.isFocused() ? 0.25f : FIELD_STROKE);
      input.xPosition = right - 170;
      input.yPosition = height - 94;
      int color = GuiStyle.contains(mx, my, right - 24, 4, 20, 20) ? PRIMARY : MUTED;
      atlas.text("x", right - 16, 14, color, Type.MODULE);
   }

   void commandButton(GuiStyle ui, int x, int y, int width, int height, int mx, int my) {
      float hover = commandHover.update(GuiStyle.contains(mx, my, x, y, width, height), ui.frameTime());
      paint.surface(x, y, width, height, CONTROL_RADIUS, mix(ENABLED, alpha(MINT, 0.24f), hover), FIELD_STROKE);
      atlas.text("Send", x + (width - atlas.width("Send", Type.VALUE)) / 2, y + height / 2, MINT, Type.VALUE);
   }

   GuiTextField newTextField(FontRenderer font, int id, int fieldWidth) {
      return new GuiTextField(id, font, 0, 0, fieldWidth, 10) {
         private int scroll;

         @Override
         public void drawTextBox() {
            String text = getText();
            if (!ModernAtlas.supports(text)) {
               super.drawTextBox();
               return;
            }
            int cursor = atlas.width(text.substring(0, getCursorPosition()), Type.LABEL);
            int end = atlas.width(text.substring(0, getSelectionEnd()), Type.LABEL);
            scroll = Math.max(0, Math.min(scroll, atlas.width(text, Type.LABEL) - width + 1));
            scroll = Math.max(end - width + 1, Math.min(scroll, end));
            int x = xPosition - scroll;
            clip(xPosition, yPosition - 3, width, 15);
            if (cursor != end && isFocused()) {
               rect(x + Math.min(cursor, end), yPosition - 2, Math.abs(cursor - end), 12, alpha(MINT, 0.32f));
            }
            atlas.text(text, x, yPosition + 4, PRIMARY, Type.LABEL);
            if (isFocused() && System.currentTimeMillis() % 1000 < 570) {
               rect(x + end, yPosition - 1, 1, 11, MINT);
            }
            endClip();
         }

         @Override
         public void mouseClicked(int mx, int my, int button) {
            if (!ModernAtlas.supports(getText())) super.mouseClicked(mx, my, button);
            else if (button == 0) setCursorPosition(atlas.trim(getText(), mx - xPosition + scroll + 2, Type.LABEL).length());
         }
      };
   }

   void panel(CategoryComponent category, int x, int y, int w, int header, int h, float hover, float expansion) {
      paint.glass(x, y, w, h, PANEL_RADIUS, hover);
      int cy = y + header / 2;
      atlas.text(category.name, x + MODULE_X, cy, PRIMARY, Type.TITLE);
      atlas.chevron(x + w - MODULE_X - 2, cy, mix(MUTED, PRIMARY, hover), expansion * 90);
   }

   void moduleContainer(int x, int y, int w, int h, float expansion) {
      paint.surface(x + INSET, y + 1, w - 2 * INSET, h - 3, MODULE_RADIUS, alpha(EXPANDED, expansion), INNER_STROKE * expansion);
   }

   void module(GuiStyle ui, Module mod, int x, int y, int w, int h, float expansion, float hover, float press) {
      boolean on = mod.isEnabled();
      int color = on ? MINT : mix(BODY, PRIMARY, Math.max(hover, expansion));
      if (mod.script != null && mod.script.error) color = ERROR;
      if (mod instanceof ProfileModule && on && !((ProfileModule)mod).saved) color = UNSAVED;
      int left = x + INSET + 1, width = w - 2 * (INSET + 1);
      if (on) paint.surface(left, y + 2, width, h - 4, MODULE_RADIUS - 1, ENABLED, 0);
      if (hover > 0 || press > 0) {
         int tint = mix(alpha(HOVER, hover), PRESSED, press);
         paint.surface(left, y + 2, width, h - 4, MODULE_RADIUS - 1, tint, 0);
      }
      boolean expandable = mod.canBeEnabled() || !mod.getSettings().isEmpty();
      ui.label(mod.getName(), x + MODULE_X, y + h / 2, w - 2 * MODULE_X - (expandable ? CHEVRON_WIDTH : 0), color, Type.MODULE);
      if (expandable) atlas.chevron(x + w - MODULE_X - 2, y + h / 2, mix(MUTED, PRIMARY, hover), 90 * expansion);
   }

   void slider(int x, int cy, int width, int fill, float hover) {
      float thumb = 6.5f + 0.8f * hover;
      float cx = x + SLIDER_INSET + fill;
      paint.surface(x, cy - 1.25f, width, 2.5f, 1.25f, TRACK, 0);
      if (fill > 0) {
         float length = fill == width - 2 * SLIDER_INSET ? width : cx - x;
         paint.surface(x, cy - 1.25f, length, 2.5f, 1.25f, MINT, 0);
      }
      paint.surface(cx - thumb / 2, cy + 0.75f - thumb / 2, thumb, thumb, thumb / 2, 0x30000000, 0);
      paint.surface(cx - thumb / 2, cy - thumb / 2, thumb, thumb, thumb / 2, mix(THUMB, MINT, hover), FIELD_STROKE);
   }

   void toggle(int right, int cy, float progress, float hover) {
      float r = SWITCH_HEIGHT * 0.5f;
      int track = mix(mix(SWITCH_OFF, SWITCH_HOVER, hover), MINT, progress);
      paint.surface(right - SWITCH_WIDTH, cy - r, SWITCH_WIDTH, SWITCH_HEIGHT, r, track, FIELD_STROKE);
      float diameter = SWITCH_HEIGHT - 3;
      float x = right - SWITCH_WIDTH + 1.5f + progress * (SWITCH_WIDTH - SWITCH_HEIGHT);
      float y = cy - diameter / 2;
      paint.surface(x - 0.4f, y + 0.35f, diameter + 0.8f, diameter + 0.8f, r, SHADOW, 0);
      paint.surface(x, y, diameter, diameter, r, mix(THUMB, SWITCH_THUMB_ON, progress), INNER_STROKE);
   }
}
