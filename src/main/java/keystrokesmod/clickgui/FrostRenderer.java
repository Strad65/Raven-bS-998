package keystrokesmod.clickgui;

import keystrokesmod.module.impl.render.ClickGUI;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.shader.HudBlur;
import keystrokesmod.utility.shader.ShaderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** All glass surfaces in one frame sample the same, unadorned scene. */
final class FrostRenderer {
   private final HudBlur blur = new HudBlur();
   private ShaderUtils shader;
   private boolean unavailable;
   private int bounds, shape, fill, backdrop;

   void begin(int scale) {
      if (unavailable) return;
      if (shader == null) {
         try {
            shader = new ShaderUtils("keystrokesmod:shaders/clickgui_glass.fsh");
            bounds = GL20.glGetUniformLocation(shader.programID, "bounds");
            shape = GL20.glGetUniformLocation(shader.programID, "shape");
            fill = GL20.glGetUniformLocation(shader.programID, "fill");
         } catch (RuntimeException | LinkageError e) {
            shader = null;
            unavailable = true;
            Utils.log.warn("Could not initialize ClickGUI glass", e);
            return;
         }
      }
      Minecraft mc = Minecraft.getMinecraft();
      // Kawase works in downsampled pixels. Keep two passes and vary only their offset.
      float radius = (float)ClickGUI.dropdownBlurRadius.getInput();
      float offset = 0.32f * (float)Math.sqrt(radius) * scale;
      backdrop = radius > 0 ? blur.capture(mc, offset) : 0;
      shader.init();
      shader.setUniformi("backdrop", 0);
      shader.setUniformf("screenSize", mc.displayWidth, mc.displayHeight);
      shader.setUniformf("unit", scale);
      shader.setUniformf("blurOffset", backdrop == 0 ? 0f : offset);
      shader.unload();
   }

   void glass(float x, float y, float w, float h, float radius, float hover) {
      draw(x, y, w, h, radius, Frost.GLASS, 0, true, hover);
   }

   void surface(float x, float y, float w, float h, float radius, int color, float stroke) {
      draw(x, y, w, h, radius, color, stroke, false, 0);
   }

   private void draw(float x, float y, float w, float h, float radius, int color, float stroke, boolean glass, float hover) {
      if (w <= 0 || h <= 0) return;
      radius = Math.min(radius, Math.min(w, h) * 0.5f);
      if (shader == null) {
         GuiStyle.box(x, y, w, h, radius, glass ? 0xE32C323D : color);
         return;
      }
      GlStateManager.enableBlend();
      GlStateManager.blendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
      if (glass) GlStateManager.bindTexture(backdrop);
      shader.init();
      GL20.glUniform4f(bounds, x, y, w, h);
      GL20.glUniform4f(shape, radius, stroke, glass ? 1 : 0, hover);
      GL20.glUniform4f(fill, (color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
      int margin = glass ? Frost.SHADOW_MARGIN : 1;
      ShaderUtils.drawQuads(x - margin, y - margin, w + 2 * margin, h + 2 * margin);
      shader.unload();
      GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
      GlStateManager.disableBlend();
   }
}
