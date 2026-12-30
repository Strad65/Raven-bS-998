package keystrokesmod.clickgui;

import keystrokesmod.clickgui.components.impl.CategoryComponent;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.impl.render.ClickGUI;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.profile.ProfileModule;
import keystrokesmod.utility.shader.HudBlur;
import keystrokesmod.utility.shader.ShaderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import static keystrokesmod.clickgui.GuiStyle.*;
import static keystrokesmod.clickgui.ModernAtlas.*;

/** Graphite glass, with a single muted tint reserved for active controls. */
final class ModernSkin {
   static final int BRIGHT = 0xFFF3F5F5, BODY = 0xFFE2E6E8, QUIET = 0xFFC6CDD1;
   static final int SAGE = 0xFFB3D3C9;
   // Covers the Gaussian tail without shading the rest of the screen.
   private static final int BLOOM_MARGIN = 10;
   private final HudBlur blur = new HudBlur();
   private ShaderUtils material;
   private int boundsLocation, effectsLocation;
   private boolean unavailable;
   private int backdrop;
   ModernAtlas atlas;

   void prepare(int scale) {
      if (atlas != null && atlas.scale == scale) return;
      if (atlas != null) atlas.dispose();
      atlas = new ModernAtlas(scale);
   }

   private void glass(int x, int y, int w, int h, float hover, boolean panel) {
      if (material == null) {
         if (panel) softBorder(x, y, w, h, 0x56414A4F);
         box(x, y, w, h, 8, 0xF03C4247);
         return;
      }
      GlStateManager.enableBlend();
      // Premultiplied glass and additive rim light share a single draw.
      GlStateManager.blendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
      GlStateManager.bindTexture(backdrop);
      material.init();
      GL20.glUniform4f(boundsLocation, x, y, w, h);
      GL20.glUniform2f(effectsLocation, hover, panel ? 1f : 0f);
      int margin = panel ? BLOOM_MARGIN : 6;
      ShaderUtils.drawQuads(x - margin, y - margin, w + 2 * margin, h + 2 * margin);
      material.unload();
      GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
      GlStateManager.disableBlend();
   }

   void begin(GuiStyle ui, GuiTextField search, int cx, int cy) {
      // Capture before drawing any text. Overlapping panels sample the same clean scene.
      // A radius of 6 preserves the original two-pass Kawase offset of 0.6 GUI units.
      float blurOffset = (float)ClickGUI.dropdownBlurRadius.getInput() * 0.1f * atlas.scale;
      if (!unavailable && material == null) {
         try {
            material = new ShaderUtils("keystrokesmod:shaders/clickgui_glass.fsh");
            boundsLocation = GL20.glGetUniformLocation(material.programID, "bounds");
            effectsLocation = GL20.glGetUniformLocation(material.programID, "effects");
         } catch (RuntimeException | LinkageError e) {
            material = null;
            unavailable = true;
            Utils.log.warn("Could not initialize ClickGUI glass", e);
         }
      }
      if (material != null) {
         // Only geometry and hover state vary between panels.
         Minecraft mc = Minecraft.getMinecraft();
         backdrop = blurOffset > 0 ? blur.capture(mc, blurOffset) : 0;
         material.init();
         material.setUniformi("backdrop", 0);
         material.setUniformf("screenSize", mc.displayWidth, mc.displayHeight);
         material.setUniformf("unit", atlas.scale);
         material.setUniformf("blurOffset", backdrop == 0 ? 0f : blurOffset);
         material.unload();
      }
      boolean brand = !Gui.removeWatermark.isToggled();
      glass(cx - (brand ? 153 : 76), cy - 11, brand ? 306 : 229, 23, search.isFocused() ? 1 : 0, false);
      if (brand) {
         atlas.text("Raven", cx - 131, cy, BRIGHT, EXTRABOLD);
         box(cx - 77, cy - 6, 0.7f, 12, 0, 0x31FFFFFF);
      }
      search.xPosition = cx - 61;
      search.yPosition = cy - 4;
      if (!search.isFocused() && search.getText().isEmpty()) {
         atlas.text("Search", cx - 61, cy, BODY, SEMIBOLD);
         atlas.text("Ctrl F", cx + 36, cy, QUIET, SEMIBOLD);
      } else {
         search.drawTextBox();
      }
      box(cx + 76, cy - 6, 0.7f, 12, 0, 0x31FFFFFF);
      int tint = ui.over(cx + 76, cy - 11, 77, 23) ? BRIGHT : BODY;
      atlas.text("Reset", cx + 101, cy, tint, BOLD);
   }

   // Leave editing, clipboard handling and Unicode input to Minecraft's text field.
   GuiTextField newSearch(FontRenderer font, int width) {
      return new GuiTextField(0, font, 0, 0, width, 10) {
         private int scroll;

         @Override
         public void drawTextBox() {
            String text = getText();
            if (!ModernAtlas.supports(text)) {
               super.drawTextBox();
               return;
            }
            int cursor = atlas.width(text.substring(0, getCursorPosition()), SEMIBOLD);
            int end = atlas.width(text.substring(0, getSelectionEnd()), SEMIBOLD);
            scroll = Math.max(0, Math.min(scroll, atlas.width(text, SEMIBOLD) - width + 1));
            scroll = Math.max(end - width + 1, Math.min(scroll, end));
            int x = xPosition - scroll;
            clip(xPosition, yPosition - 3, width, 15);
            if (cursor != end && isFocused()) {
               rect(x + Math.min(cursor, end), yPosition - 2, Math.abs(cursor - end), 12, 0x60B3D3C9);
            }
            atlas.text(text, x, yPosition + 4, BRIGHT, SEMIBOLD);
            if (isFocused() && System.currentTimeMillis() % 1000 < 570) {
               rect(x + end, yPosition - 1, 1, 11, SAGE);
            }
            endClip();
         }

         @Override
         public void mouseClicked(int mx, int my, int button) {
            if (!ModernAtlas.supports(getText())) {
               super.mouseClicked(mx, my, button);
            } else if (button == 0) {
               setCursorPosition(atlas.trim(getText(), mx - xPosition + scroll + 2, SEMIBOLD).length());
            }
         }
      };
   }

   void panel(CategoryComponent category, int x, int y, int w, int header, int h, float hover) {
      glass(x, y, w, h, hover, true);
      atlas.text(category.name, x + 11, y + header / 2, BRIGHT, EXTRABOLD);
      if (h > header + 2) box(x + 11, y + header - 1, w - 22, 0.5f, 0, 0x24FFFFFF);
   }

   void module(GuiStyle ui, Module mod, int x, int y, int w, int h, boolean expanded, float hover) {
      boolean on = mod.isEnabled();
      int color = mix(on ? 0xFFD1F2E7 : expanded ? BRIGHT : BODY, 0xFFFFFFFF, hover);
      if (mod.script != null && mod.script.error) color = 0xFFFFC2BD;
      if (mod instanceof ProfileModule && on && !((ProfileModule)mod).saved) color = 0xFFF2D6AD;
      int base = expanded ? 0x1DFFFFFF : on ? 0x1AC0EBDF : 0x00FFFFFF;
      int tint = mix(base, 0x29FFFFFF, hover);
      if ((tint >>> 24) > 0) box(x + 5, y + 2, w - 10, h - 4, 5, tint);
      ui.label(mod.getName(), x + 11, y + h / 2, w - 22, color, on || expanded ? BOLD : SEMIBOLD);
   }

   void option(GuiStyle ui, String name, int x, int cy, int w, boolean selected, boolean hovered) {
      if (selected || hovered) box(x - 4, cy - 10, w + 8, 20, 5, selected ? 0x25C9E7E0 : 0x13FFFFFF);
      ui.label(name, x + 3, cy, w - 6, selected ? 0xFFD1F2E7 : hovered ? BRIGHT : BODY, selected ? EXTRABOLD : SEMIBOLD);
   }

   static void slider(int x, int cy, int width, int fill, boolean hover) {
      box(x, cy - 1, width, 2, 1, 0x35FFFFFF);
      box(x, cy - 1, fill + 3, 2, 1, SAGE);
      box(x + fill - 1, cy - 3, 8, 8, 4, 0x31000000);
      box(x + fill - 0.5f, cy - 3.5f, 7, 7, 3.5f, hover ? -1 : BRIGHT);
   }

   static void toggle(int right, int cy, boolean on, boolean hover) {
      box(right - 18, cy - 5, 18, 10, 5, on ? SAGE : hover ? 0x66FFFFFF : 0x3DFFFFFF);
      box(right - (on ? 8 : 16), cy - 3, 6, 6, 3, on ? 0xFF30433F : BRIGHT);
   }
}
