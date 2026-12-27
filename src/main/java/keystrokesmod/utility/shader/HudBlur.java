package keystrokesmod.utility.shader;

import java.nio.FloatBuffer;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

public final class HudBlur {
   private static final int DRAW_STATE = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT
      | GL11.GL_CURRENT_BIT | GL11.GL_VIEWPORT_BIT;
   private static final int PASSES = 2;
   private static final int MASK_TEXTURE_UNIT = 1;

   private final FloatBuffer clearColor = BufferUtils.createFloatBuffer(16);
   private Framebuffer mask;
   private boolean unavailable;

   public boolean render(Minecraft mc, float radius, Runnable drawMask) {
      return capture(mc, radius, drawMask) != 0;
   }

   /** The texture is shared. Sample it before the next Kawase pass and never write into it. */
   public int capture(Minecraft mc, float radius) {
      return capture(mc, radius, null);
   }

   private int capture(Minecraft mc, float radius, Runnable drawMask) {
      if (this.unavailable || radius <= 0.0F || !OpenGlHelper.isFramebufferEnabled()) {
         return 0;
      }

      ContextCapabilities capabilities = GLContext.getCapabilities();
      if (!capabilities.OpenGL20) {
         return 0;
      }

      Framebuffer scene = mc.getFramebuffer();
      int drawFramebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
      if (scene == null || scene.framebufferTexture <= 0 || scene.framebufferObject != drawFramebuffer
         || scene.framebufferWidth <= 0 || scene.framebufferHeight <= 0) {
         return 0;
      }

      boolean separateReadFramebuffer = capabilities.OpenGL30 || capabilities.GL_ARB_framebuffer_object;
      int readFramebuffer = separateReadFramebuffer ? GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) : drawFramebuffer;
      int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
      int previousTextureUnit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
      boolean depthEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
      GL11.glGetFloat(GL11.GL_COLOR_CLEAR_VALUE, this.clearColor);

      GL11.glPushAttrib(DRAW_STATE);
      GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
      int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
      try {
         GL11.glDisable(GL11.GL_ALPHA_TEST);
         GL11.glDisable(GL11.GL_BLEND);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glDisable(GL11.GL_SCISSOR_TEST);
         GL11.glDisable(GL11.GL_STENCIL_TEST);
         GL11.glDisable(GL11.GL_LIGHTING);
         GL11.glDisable(GL11.GL_FOG);
         GL11.glColorMask(true, true, true, true);

         if (drawMask != null) {
            this.mask = RenderUtils.createFrameBuffer(this.mask);
            this.mask.framebufferClear();
            this.mask.bindFramebuffer(false);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL20.glUseProgram(0);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + MASK_TEXTURE_UNIT);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            drawMask.run();
         }

         Framebuffer blurredScene = KawaseBlur.blurScene(PASSES, radius);
         if (drawMask == null) return blurredScene.framebufferTexture;
         scene.bindFramebuffer(true);
         GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL11.glEnable(GL11.GL_BLEND);
         GL14.glBlendEquation(GL14.GL_FUNC_ADD);
         GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
         GL13.glActiveTexture(GL13.GL_TEXTURE0 + MASK_TEXTURE_UNIT);
         RenderUtils.bindTexture(this.mask.framebufferTexture);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         KawaseBlur.bindUpsamplingShader(blurredScene, scene, radius, MASK_TEXTURE_UNIT);
         ShaderUtils.drawQuads();
         return blurredScene.framebufferTexture;
      } catch (RuntimeException | LinkageError e) {
         this.unavailable = true;
         Utils.log.warn("Could not initialize HUD Kawase blur", e);
         return 0;
      } finally {
         // Framebuffer creation and clearing also update GlStateManager's cache.
         GlStateManager.bindTexture(previousTexture);
         GlStateManager.setActiveTexture(previousTextureUnit);
         GlStateManager.clearColor(this.clearColor.get(0), this.clearColor.get(1), this.clearColor.get(2), this.clearColor.get(3));
         if (depthEnabled) {
            GlStateManager.enableDepth();
         } else {
            GlStateManager.disableDepth();
         }

         GL20.glUseProgram(previousProgram);
         OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, drawFramebuffer);
         if (readFramebuffer != drawFramebuffer) {
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
         }

         GL11.glPopAttrib();
      }
   }
}
