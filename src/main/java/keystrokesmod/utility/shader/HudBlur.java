package keystrokesmod.utility.shader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import keystrokesmod.utility.Utils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import org.apache.commons.io.IOUtils;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

public final class HudBlur {
   private static final String SHADER_PATH = "/assets/keystrokesmod/shaders/hud_blur";
   private static final int DRAW_STATE = GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT;

   private int program;
   private int sourceLocation;
   private int pixelToUvLocation;
   private int sampleStepLocation;
   private int opacityLocation;
   private int compositeLocation;
   private int framebuffer;
   private int texture;
   private int blurWidth;
   private int blurHeight;
   private int sceneWidth;
   private int sceneHeight;
   private boolean unavailable;

   public boolean prepare(Minecraft mc) {
      if (this.unavailable || !OpenGlHelper.isFramebufferEnabled()) {
         return false;
      }

      ContextCapabilities capabilities = GLContext.getCapabilities();
      if (!capabilities.OpenGL20) {
         return false;
      }

      Framebuffer scene = mc.getFramebuffer();
      int previousFramebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
      if (scene == null || scene.framebufferTexture <= 0 || scene.framebufferObject != previousFramebuffer
         || scene.framebufferWidth <= 0 || scene.framebufferHeight <= 0) {
         return false;
      }

      boolean separateReadFramebuffer = capabilities.OpenGL30 || capabilities.GL_ARB_framebuffer_object;
      int previousReadFramebuffer = separateReadFramebuffer ? GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) : previousFramebuffer;
      int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
      // Keep temporary OpenGL changes out of GlStateManager's state cache.
      GL11.glPushAttrib(DRAW_STATE | GL11.GL_VIEWPORT_BIT);
      try {
         if (this.program == 0) {
            this.loadProgram();
         }

         this.sceneWidth = scene.framebufferWidth;
         this.sceneHeight = scene.framebufferHeight;
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         this.resize(Math.max(1, this.sceneWidth / 2), Math.max(1, this.sceneHeight / 2));

         OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, this.framebuffer);
         GL11.glViewport(0, 0, this.blurWidth, this.blurHeight);
         GL11.glDisable(GL11.GL_ALPHA_TEST);
         GL11.glDisable(GL11.GL_BLEND);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL11.glDisable(GL11.GL_SCISSOR_TEST);
         GL11.glDisable(GL11.GL_STENCIL_TEST);
         GL11.glColorMask(true, true, true, true);

         GL20.glUseProgram(this.program);
         GL20.glUniform1i(this.sourceLocation, 0);
         GL20.glUniform1i(this.compositeLocation, 0);
         GL20.glUniform1f(this.opacityLocation, 1.0F);
         GL20.glUniform2f(
            this.pixelToUvLocation,
            this.sceneWidth / (float)this.blurWidth / scene.framebufferTextureWidth,
            this.sceneHeight / (float)this.blurHeight / scene.framebufferTextureHeight
         );
         GL20.glUniform2f(this.sampleStepLocation, 2.0F / scene.framebufferTextureWidth, 0.0F);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, scene.framebufferTexture);
         int minFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER);
         int magFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER);
         try {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            drawQuad(-1.0, 1.0, 1.0, -1.0);
         } finally {
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, minFilter);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, magFilter);
         }

         return true;
      } catch (IOException | RuntimeException e) {
         this.unavailable = true;
         this.deleteBuffer();
         if (this.program != 0) {
            GL20.glDeleteProgram(this.program);
            this.program = 0;
         }

         Utils.log.warn("Could not initialize HUD Gaussian blur", e);
         return false;
      } finally {
         GL20.glUseProgram(previousProgram);
         OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previousFramebuffer);
         if (previousReadFramebuffer != previousFramebuffer) {
            OpenGlHelper.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previousReadFramebuffer);
         }

         GL11.glPopAttrib();
      }
   }

   public void draw(double left, double top, double right, double bottom, float opacity) {
      if (this.program == 0 || opacity <= 0.0F) {
         return;
      }

      int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
      GL11.glPushAttrib(DRAW_STATE | GL11.GL_DEPTH_BUFFER_BIT);
      try {
         GL11.glDisable(GL11.GL_ALPHA_TEST);
         GL11.glDisable(GL11.GL_CULL_FACE);
         GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL11.glDepthMask(false);
         GL11.glEnable(GL11.GL_BLEND);
         OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);

         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.texture);
         GL20.glUseProgram(this.program);
         GL20.glUniform1i(this.compositeLocation, 1);
         GL20.glUniform1f(this.opacityLocation, opacity);
         GL20.glUniform2f(this.pixelToUvLocation, 1.0F / this.sceneWidth, 1.0F / this.sceneHeight);
         GL20.glUniform2f(this.sampleStepLocation, 0.0F, 2.0F / this.sceneHeight);
         drawQuad(left, top, right, bottom);
      } finally {
         GL20.glUseProgram(previousProgram);
         GL11.glPopAttrib();
      }
   }

   private void resize(int width, int height) {
      if (this.framebuffer != 0 && this.blurWidth == width && this.blurHeight == height) {
         return;
      }

      this.deleteBuffer();
      this.texture = GL11.glGenTextures();
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.texture);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
      GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
      GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer)null);

      this.framebuffer = OpenGlHelper.glGenFramebuffers();
      OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, this.framebuffer);
      OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, this.texture, 0);
      int status = OpenGlHelper.glCheckFramebufferStatus(OpenGlHelper.GL_FRAMEBUFFER);
      if (status != OpenGlHelper.GL_FRAMEBUFFER_COMPLETE) {
         throw new IllegalStateException("HUD blur framebuffer is incomplete (" + status + ")");
      }

      this.blurWidth = width;
      this.blurHeight = height;
   }

   private void deleteBuffer() {
      if (this.framebuffer != 0) {
         OpenGlHelper.glDeleteFramebuffers(this.framebuffer);
         this.framebuffer = 0;
      }

      if (this.texture != 0) {
         GL11.glDeleteTextures(this.texture);
         this.texture = 0;
      }
   }

   private void loadProgram() throws IOException {
      int vertex = loadShader(GL20.GL_VERTEX_SHADER, SHADER_PATH + ".vsh");
      int fragment = 0;
      try {
         fragment = loadShader(GL20.GL_FRAGMENT_SHADER, SHADER_PATH + ".fsh");
         this.program = GL20.glCreateProgram();
         GL20.glAttachShader(this.program, vertex);
         GL20.glAttachShader(this.program, fragment);
         GL20.glLinkProgram(this.program);
         if (GL20.glGetProgrami(this.program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            throw new IOException(GL20.glGetProgramInfoLog(this.program, 4096));
         }

         GL20.glDetachShader(this.program, vertex);
         GL20.glDetachShader(this.program, fragment);
         this.sourceLocation = GL20.glGetUniformLocation(this.program, "source");
         this.pixelToUvLocation = GL20.glGetUniformLocation(this.program, "pixelToUv");
         this.sampleStepLocation = GL20.glGetUniformLocation(this.program, "sampleStep");
         this.opacityLocation = GL20.glGetUniformLocation(this.program, "opacity");
         this.compositeLocation = GL20.glGetUniformLocation(this.program, "composite");
      } finally {
         GL20.glDeleteShader(vertex);
         if (fragment != 0) {
            GL20.glDeleteShader(fragment);
         }
      }
   }

   private static int loadShader(int type, String resource) throws IOException {
      String source;
      try (InputStream stream = HudBlur.class.getResourceAsStream(resource)) {
         if (stream == null) {
            throw new IOException("Missing shader resource " + resource);
         }

         source = IOUtils.toString(stream, StandardCharsets.UTF_8);
      }

      int shader = GL20.glCreateShader(type);
      GL20.glShaderSource(shader, source);
      GL20.glCompileShader(shader);
      if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
         String log = GL20.glGetShaderInfoLog(shader, 4096);
         GL20.glDeleteShader(shader);
         throw new IOException(resource + " compilation failed: " + log);
      }

      return shader;
   }

   private static void drawQuad(double left, double top, double right, double bottom) {
      GL11.glBegin(GL11.GL_QUADS);
      GL11.glVertex2d(left, top);
      GL11.glVertex2d(left, bottom);
      GL11.glVertex2d(right, bottom);
      GL11.glVertex2d(right, top);
      GL11.glEnd();
   }
}
