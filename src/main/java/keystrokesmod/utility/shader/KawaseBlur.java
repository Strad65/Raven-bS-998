package keystrokesmod.utility.shader;

import java.util.ArrayList;
import java.util.List;
import keystrokesmod.utility.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

public class KawaseBlur {
   private static final Minecraft mc = Minecraft.getMinecraft();
   public static ShaderUtils kawaseDown = new ShaderUtils("kawaseDown");
   public static ShaderUtils kawaseUp = new ShaderUtils("kawaseUp");
   public static Framebuffer framebuffer = new Framebuffer(1, 1, false);
   private static int currentIterations;
   private static final List<Framebuffer> framebufferList = new ArrayList<>();

   private static void initFrameBuffers(float iterations) {
      for (Framebuffer framebuffer : framebufferList) {
         framebuffer.deleteFramebuffer();
      }

      framebufferList.clear();
      framebufferList.add(KawaseBlur.framebuffer = RenderUtils.createFrameBuffer(null));

      for (int i = 1; i <= iterations; i++) {
         double downscale = Math.pow(3.0, i);
         int width = Math.max(1, (int)(mc.displayWidth / downscale));
         int height = Math.max(1, (int)(mc.displayHeight / downscale));
         Framebuffer currentBuffer = new Framebuffer(width, height, false);
         currentBuffer.setFramebufferFilter(9729);
         GlStateManager.bindTexture(currentBuffer.framebufferTexture);
         GL11.glTexParameteri(3553, 10242, 33648);
         GL11.glTexParameteri(3553, 10243, 33648);
         GlStateManager.bindTexture(0);
         framebufferList.add(currentBuffer);
      }
   }

   static Framebuffer blurScene(int iterations, float offset) {
      if (currentIterations != iterations || framebuffer.framebufferWidth != mc.displayWidth || framebuffer.framebufferHeight != mc.displayHeight) {
         initFrameBuffers(iterations);
         currentIterations = iterations;
      }

      renderFBO(framebufferList.get(1), mc.getFramebuffer().framebufferTexture, kawaseDown, offset);

      for (int i = 1; i < iterations; i++) {
         renderFBO(framebufferList.get(i + 1), framebufferList.get(i).framebufferTexture, kawaseDown, offset);
      }

      for (int i = iterations; i > 1; i--) {
         renderFBO(framebufferList.get(i - 1), framebufferList.get(i).framebufferTexture, kawaseUp, offset);
      }

      return framebufferList.get(1);
   }

   public static void renderBlur(int stencilFrameBufferTexture, int iterations, float offset) {
      Framebuffer blurredScene = blurScene(iterations, offset);
      Framebuffer lastBuffer = framebufferList.get(0);
      lastBuffer.framebufferClear();
      lastBuffer.bindFramebuffer(false);
      GL13.glActiveTexture(34000);
      RenderUtils.bindTexture(stencilFrameBufferTexture);
      GL13.glActiveTexture(33984);
      bindUpsamplingShader(blurredScene, lastBuffer, offset, 16);
      ShaderUtils.drawQuads();
      kawaseUp.unload();
      mc.getFramebuffer().bindFramebuffer(true);
      RenderUtils.bindTexture(framebufferList.get(0).framebufferTexture);
      RenderUtils.setAlphaLimit(0.0F);
      GlStateManager.enableBlend();
      GlStateManager.blendFunc(770, 771);
      ShaderUtils.drawQuads();
      GlStateManager.bindTexture(0);
      GlStateManager.disableBlend();
   }

   static void bindUpsamplingShader(Framebuffer source, Framebuffer target, float offset, int maskTextureUnit) {
      kawaseUp.init();
      setUniforms(kawaseUp, target, offset);
      kawaseUp.setUniformi("check", 1);
      kawaseUp.setUniformi("textureToCheck", maskTextureUnit);
      RenderUtils.bindTexture(source.framebufferTexture);
   }

   private static void renderFBO(Framebuffer framebuffer, int framebufferTexture, ShaderUtils shader, float offset) {
      framebuffer.framebufferClear();
      framebuffer.bindFramebuffer(false);
      shader.init();
      RenderUtils.bindTexture(framebufferTexture);
      setUniforms(shader, framebuffer, offset);
      shader.setUniformi("check", 0);
      shader.setUniformi("textureToCheck", 0);
      ShaderUtils.drawQuads();
      shader.unload();
   }

   private static void setUniforms(ShaderUtils shader, Framebuffer target, float offset) {
      shader.setUniformf("offset", offset, offset);
      shader.setUniformi("inTexture", 0);
      shader.setUniformf("halfpixel", 1.0F / target.framebufferWidth, 1.0F / target.framebufferHeight);
      shader.setUniformf("iResolution", target.framebufferWidth, target.framebufferHeight);
   }
}
