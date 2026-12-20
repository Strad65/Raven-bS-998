package keystrokesmod.utility.shader;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.List;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ARBFramebufferObject;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

public final class HudGlass {
   private static final String SHADERS = "keystrokesmod:shaders/hud_glass";
   private static final int DOWNSAMPLE = 4;
   private static final float EDGE_SPREAD_IN_ROWS = 1.5F;
   private static final float GAUSSIAN_EDGE_SPREAD = 2.563F;
   private static final int SHADOW_MARGIN = 4;
   private static final int TARGET_ALIGNMENT = 64;

   private final Target mask = new Target();
   private final Target sceneCopy = new Target();
   private final Target blurA = new Target();
   private final Target blurB = new Target();
   private final IntBuffer viewport = BufferUtils.createIntBuffer(16);
   private ShaderUtils filter;
   private ShaderUtils material;
   private Region backdrop;
   private boolean unavailable;

   public void capture(Minecraft mc, List<? extends Strip> rows, int scale, float rowHeight, float strength) {
      this.backdrop = null;
      if (rows.isEmpty() || strength <= 0.0F || !this.isSupported()) {
         return;
      }

      // A Gaussian's 10%-90% step response spans 2.563 standard deviations.
      float sigma = rowHeight * scale * EDGE_SPREAD_IN_ROWS / GAUSSIAN_EDGE_SPREAD * (float)Math.pow(strength, 0.32);
      int margin = (int)Math.ceil(3.0F * sigma) + DOWNSAMPLE;
      Region region = Region.around(rows, scale, mc.displayHeight).pad(margin)
         .clip(0, 0, mc.displayWidth, mc.displayHeight).align(DOWNSAMPLE);
      if (region.isEmpty()) {
         return;
      }

      try (DrawState state = new DrawState()) {
         this.prepareShaders();
         Region source = this.copyScene(state, region, mc.displayWidth, mc.displayHeight);
         if (source == null) {
            return;
         }
         int width = region.width() / DOWNSAMPLE;
         int height = region.height() / DOWNSAMPLE;
         this.blurA.ensure(width, height);
         this.blurB.ensure(width, height);

         this.filter.init();
         this.filter.setUniformi("source", 0);
         this.filter.setUniformi("pass", 0);
         this.filter.setUniformf("sourceSize", this.sceneCopy.width, this.sceneCopy.height);
         this.filter.setUniformf("sourceOrigin", region.x - source.x, region.y - source.y);
         this.filter.setUniformf("sourceExtent", source.width(), source.height());
         this.blurA.bind(width, height);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.sceneCopy.texture);
         drawFullTarget();

         this.filter.setUniformi("pass", 1);
         this.filter.setUniformf("sourceExtent", width, height);
         float step = sigma / (4.0F * DOWNSAMPLE);
         this.blurPass(this.blurA, this.blurB, width, height, step, 0.0F);
         this.blurPass(this.blurB, this.blurA, width, height, 0.0F, step);
         this.backdrop = region;
      } catch (RuntimeException | LinkageError e) {
         this.markUnavailable(e);
      }
   }

   public boolean render(Minecraft mc, List<? extends Strip> rows, int scale, float opacity, float materialOpacity,
                         float tint, int outlineMode, boolean rightAligned) {
      if (this.backdrop == null && materialOpacity <= 0.0F) {
         return true;
      }
      if (!this.isSupported()) {
         return false;
      }

      Region bounds = Region.around(rows, scale, mc.displayHeight);
      if (bounds.clip(0, 0, mc.displayWidth, mc.displayHeight).isEmpty()) {
         return true;
      }

      int margin = SHADOW_MARGIN * scale;
      Region region = bounds.pad(margin).clip(-margin, -margin, mc.displayWidth + margin, mc.displayHeight + margin);
      try (DrawState state = new DrawState()) {
         this.prepareShaders();
         int width = region.width();
         int height = region.height();
         this.mask.ensure(width, height);
         this.mask.bind(width, height);

         GL11.glEnable(GL11.GL_SCISSOR_TEST);
         GL11.glScissor(0, 0, width, height);
         GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
         GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
         GL11.glDisable(GL11.GL_SCISSOR_TEST);

         this.filter.init();
         this.filter.setUniformi("pass", 2);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
         GL11.glBegin(GL11.GL_QUADS);
         // Adjacent strips share their exact y coordinate, even while opening and closing.
         for (Strip row : rows) {
            float x = (row.left * scale - region.x) / width * 2.0F - 1.0F;
            float y = (mc.displayHeight - row.bottom * scale - region.y) / height * 2.0F - 1.0F;
            float right = (row.right * scale - region.x) / width * 2.0F - 1.0F;
            float top = (mc.displayHeight - row.top * scale - region.y) / height * 2.0F - 1.0F;
            GL11.glVertex2f(x, y);
            GL11.glVertex2f(x, top);
            GL11.glVertex2f(right, top);
            GL11.glVertex2f(right, y);
         }
         GL11.glEnd();

         state.bindOutput();
         GL11.glViewport(0, 0, mc.displayWidth, mc.displayHeight);
         GL11.glEnable(GL11.GL_BLEND);
         GL14.glBlendEquation(GL14.GL_FUNC_ADD);
         GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);

         this.material.init();
         this.material.setUniformi("silhouette", 0);
         this.material.setUniformi("backdrop", 1);
         this.material.setUniformi("useBlur", this.backdrop != null ? 1 : 0);
         this.material.setUniformf("maskOrigin", region.x, region.y);
         this.material.setUniformf("maskSize", this.mask.width, this.mask.height);
         this.material.setUniformf("maskExtent", width, height);
         this.material.setUniformf("lightBounds", bounds.x, bounds.y, bounds.width(), bounds.height());
         this.material.setUniformf("unit", scale);
         this.material.setUniformf("opacity", opacity);
         this.material.setUniformf("materialOpacity", materialOpacity);
         this.material.setUniformf("tint", tint);
         this.material.setUniformi("outlineMode", outlineMode);
         this.material.setUniformi("alignRight", rightAligned ? 1 : 0);
         if (this.backdrop != null) {
            this.material.setUniformf("blurOrigin", this.backdrop.x, this.backdrop.y);
            this.material.setUniformf("blurSize", this.blurA.width * DOWNSAMPLE, this.blurA.height * DOWNSAMPLE);
            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.blurA.texture);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
         }

         GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.mask.texture);
         Region visible = region.clip(0, 0, mc.displayWidth, mc.displayHeight);
         ShaderUtils.drawQuads(visible.x * 2.0F / mc.displayWidth - 1.0F, visible.y * 2.0F / mc.displayHeight - 1.0F,
            visible.width() * 2.0F / mc.displayWidth, visible.height() * 2.0F / mc.displayHeight);
         return true;
      } catch (RuntimeException | LinkageError e) {
         this.markUnavailable(e);
         return false;
      }
   }

   private boolean isSupported() {
      return !this.unavailable && OpenGlHelper.framebufferSupported && GLContext.getCapabilities().OpenGL21;
   }

   private Region copyScene(DrawState state, Region region, int displayWidth, int displayHeight) {
      GL11.glGetInteger(GL11.GL_VIEWPORT, this.viewport);
      int x = this.viewport.get(0);
      int y = this.viewport.get(1);
      Region source = region.clip(0, 0, displayWidth, displayHeight)
         .clip(x, y, x + this.viewport.get(2), y + this.viewport.get(3));
      ContextCapabilities capabilities = GLContext.getCapabilities();
      boolean multisampled = GL11.glGetInteger(GL13.GL_SAMPLE_BUFFERS) > 0;
      if (source.isEmpty() || multisampled && !capabilities.OpenGL30 && !capabilities.GL_ARB_framebuffer_object) {
         return null;
      }

      int drawBuffer = GL11.glGetInteger(GL11.GL_DRAW_BUFFER);
      this.sceneCopy.ensure(source.width(), source.height());
      // Forge or another renderer may draw the scene into its own framebuffer or the window back buffer.
      OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, state.drawFramebuffer);
      int readBuffer = GL11.glGetInteger(GL11.GL_READ_BUFFER);
      try {
         if (drawBuffer != GL11.GL_NONE && drawBuffer != GL11.GL_FRONT_AND_BACK) {
            GL11.glReadBuffer(drawBuffer);
         }
         if (multisampled) {
            OpenGlHelper.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.sceneCopy.framebuffer);
            if (capabilities.OpenGL30) {
               GL30.glBlitFramebuffer(source.x, source.y, source.right, source.top, 0, 0, source.width(), source.height(),
                  GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            } else {
               ARBFramebufferObject.glBlitFramebuffer(source.x, source.y, source.right, source.top, 0, 0, source.width(), source.height(),
                  GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            }
         } else {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.sceneCopy.texture);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, source.x, source.y, source.width(), source.height());
         }
      } finally {
         GL11.glReadBuffer(readBuffer);
      }
      return source;
   }

   private void prepareShaders() {
      if (this.filter == null) {
         this.filter = new ShaderUtils(SHADERS + "_filter.fsh", SHADERS + ".vsh");
         this.material = new ShaderUtils(SHADERS + "_material.fsh", SHADERS + ".vsh");
      }
   }

   private void blurPass(Target source, Target target, int width, int height, float stepX, float stepY) {
      target.bind(width, height);
      this.filter.setUniformf("sourceSize", source.width, source.height);
      this.filter.setUniformf("sampleStep", stepX, stepY);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, source.texture);
      drawFullTarget();
   }

   private static void drawFullTarget() {
      ShaderUtils.drawQuads(-1.0F, -1.0F, 2.0F, 2.0F);
   }

   private void markUnavailable(Throwable cause) {
      this.unavailable = true;
      this.mask.delete();
      this.sceneCopy.delete();
      this.blurA.delete();
      this.blurB.delete();
      Utils.log.warn("Could not render HUD glass", cause);
   }

   public static class Strip {
      public final float left;
      public final float top;
      public final float right;
      public final float bottom;

      protected Strip(float left, float top, float right, float bottom) {
         this.left = left;
         this.top = top;
         this.right = right;
         this.bottom = bottom;
      }
   }

   private static final class Region {
      private final int x;
      private final int y;
      private final int right;
      private final int top;

      private Region(int x, int y, int right, int top) {
         this.x = x;
         this.y = y;
         this.right = right;
         this.top = top;
      }

      private static Region around(List<? extends Strip> rows, int scale, int displayHeight) {
         float left = Float.POSITIVE_INFINITY;
         float right = Float.NEGATIVE_INFINITY;
         for (Strip row : rows) {
            left = Math.min(left, row.left);
            right = Math.max(right, row.right);
         }
         return new Region((int)Math.floor(left * scale), displayHeight - (int)Math.ceil(rows.get(rows.size() - 1).bottom * scale),
            (int)Math.ceil(right * scale), displayHeight - (int)Math.floor(rows.get(0).top * scale));
      }

      private Region pad(int margin) {
         return new Region(this.x - margin, this.y - margin, this.right + margin, this.top + margin);
      }

      private Region clip(int x, int y, int right, int top) {
         return new Region(Math.max(this.x, x), Math.max(this.y, y), Math.min(this.right, right), Math.min(this.top, top));
      }

      private Region align(int size) {
         if (this.isEmpty()) {
            return this;
         }
         return new Region(this.x / size * size, this.y / size * size, roundUp(this.right, size), roundUp(this.top, size));
      }

      private boolean isEmpty() {
         return this.width() <= 0 || this.height() <= 0;
      }

      private int width() {
         return this.right - this.x;
      }

      private int height() {
         return this.top - this.y;
      }
   }

   private static int roundUp(int value, int multiple) {
      return (value + multiple - 1) / multiple * multiple;
   }

   private static final class Target {
      private int framebuffer;
      private int texture;
      private int width;
      private int height;

      private void ensure(int width, int height) {
         if (width <= this.width && height <= this.height) {
            return;
         }
         this.width = Math.max(this.width, roundUp(width, TARGET_ALIGNMENT));
         this.height = Math.max(this.height, roundUp(height, TARGET_ALIGNMENT));
         if (this.texture == 0) {
            this.texture = GL11.glGenTextures();
            this.framebuffer = OpenGlHelper.glGenFramebuffers();
         }
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.texture);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
         GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, this.width, this.height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE,
            (ByteBuffer)null);
         this.bind(width, height);
         OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, this.texture, 0);
         int status = OpenGlHelper.glCheckFramebufferStatus(OpenGlHelper.GL_FRAMEBUFFER);
         if (status != OpenGlHelper.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("HUD framebuffer status " + status);
         }
      }

      private void bind(int width, int height) {
         OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, this.framebuffer);
         GL11.glViewport(0, 0, width, height);
      }

      private void delete() {
         if (this.framebuffer != 0) {
            OpenGlHelper.glDeleteFramebuffers(this.framebuffer);
            GL11.glDeleteTextures(this.texture);
         }
      }
   }

   private static final class DrawState implements AutoCloseable {
      private static final int ATTRIBUTES = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT
         | GL11.GL_CURRENT_BIT | GL11.GL_SCISSOR_BIT | GL11.GL_VIEWPORT_BIT;

      private final int drawFramebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
      private final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
      private final int readFramebuffer;

      private DrawState() {
         ContextCapabilities caps = GLContext.getCapabilities();
         this.readFramebuffer = caps.OpenGL30 || caps.GL_ARB_framebuffer_object
            ? GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) : this.drawFramebuffer;

         // Keep state changes native so Minecraft's GlStateManager cache is untouched.
         GL11.glPushAttrib(ATTRIBUTES);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         GL11.glDisable(GL11.GL_ALPHA_TEST);
         GL11.glDisable(GL11.GL_BLEND);
         GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glDisable(GL11.GL_SCISSOR_TEST);
         GL11.glDisable(GL11.GL_STENCIL_TEST);
         GL11.glDisable(GL11.GL_DITHER);
         GL11.glColorMask(true, true, true, true);
      }

      private void bindOutput() {
         OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, this.drawFramebuffer);
         if (this.readFramebuffer != this.drawFramebuffer) {
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, this.readFramebuffer);
         }
      }

      @Override
      public void close() {
         GL20.glUseProgram(this.program);
         this.bindOutput();
         GL11.glPopAttrib();
      }
   }
}
