package keystrokesmod.clickgui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.opengl.GL11;

/** Java 8 uses static instances of Inter at the current GUI pixel density. */
final class ModernAtlas {
   static final int SEMIBOLD = 0, BOLD = 1, EXTRABOLD = 2;
   private static final Font[] FONTS = {load(600), load(700), load(800)};
   private static final int CELL = 16, COLUMNS = 16, ROWS = 18, LETTERS = 95;
   private final int[] advances = new int[LETTERS * FONTS.length];
   final int scale;
   private final DynamicTexture texture;

   private static Font load(int weight) {
      String path = "/assets/keystrokesmod/fonts/Inter-" + weight + ".ttf";
      try (InputStream stream = ModernAtlas.class.getResourceAsStream(path)) {
         if (stream != null) return Font.createFont(Font.TRUETYPE_FONT, stream);
      } catch (IOException | FontFormatException e) {
         keystrokesmod.utility.Utils.log.warn("Could not load " + path, e);
      }
      return new Font(Font.SANS_SERIF, weight >= 700 ? Font.BOLD : Font.PLAIN, 10);
   }

   ModernAtlas(int scale) {
      this.scale = scale;
      int cell = CELL * scale;
      BufferedImage image = new BufferedImage(cell * COLUMNS, cell * ROWS, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = image.createGraphics();
      g.setColor(Color.WHITE);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      for (int weight = 0; weight < FONTS.length; weight++) {
         g.setFont(FONTS[weight].deriveFont(10f * scale));
         FontMetrics metrics = g.getFontMetrics();
         int baseline = (cell + metrics.getAscent() - metrics.getDescent()) / 2;
         for (int i = 0; i < LETTERS; i++) {
            int slot = weight * LETTERS + i;
            char letter = (char)(32 + i);
            advances[slot] = metrics.charWidth(letter);
            g.drawString(String.valueOf(letter), slot % COLUMNS * cell + scale, slot / COLUMNS * cell + baseline);
         }
      }
      g.dispose();
      texture = new DynamicTexture(image);
   }

   void dispose() {
      texture.deleteGlTexture();
   }

   static boolean supports(String text) {
      for (int i = 0; i < text.length(); i++) {
         char c = text.charAt(i);
         if (c < 32 || c > 126) return false;
      }
      return true;
   }

   int width(String text, int weight) {
      int pixels = 0;
      int base = weight * LETTERS - 32;
      for (int i = 0; i < text.length(); i++) pixels += advances[base + text.charAt(i)];
      return (pixels + scale - 1) / scale;
   }

   String trim(String text, int width, int weight) {
      int pixels = 0;
      int base = weight * LETTERS - 32;
      int i = 0;
      while (i < text.length() && (pixels += advances[base + text.charAt(i)]) <= width * scale) i++;
      return text.substring(0, i);
   }

   void text(String text, int x, int cy, int color, int weight) {
      GlStateManager.bindTexture(texture.getGlTextureId());
      GlStateManager.enableBlend();
      GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
      GlStateManager.color((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
      GL11.glBegin(GL11.GL_QUADS);
      int cursor = (x - 1) * scale;
      for (int i = 0; i < text.length(); i++) {
         int slot = text.charAt(i) - 32 + weight * LETTERS;
         quad(slot, cursor / (float)scale, cy - CELL / 2);
         cursor += advances[slot];
      }
      GL11.glEnd();
      GlStateManager.color(1, 1, 1, 1);
      GlStateManager.disableBlend();
   }

   private static void quad(int slot, float x, float y) {
      float u = (slot % COLUMNS) / (float)COLUMNS, v = (slot / COLUMNS) / (float)ROWS;
      float right = u + 1f / COLUMNS, bottom = v + 1f / ROWS;
      GL11.glTexCoord2f(u, v);
      GL11.glVertex2f(x, y);
      GL11.glTexCoord2f(u, bottom);
      GL11.glVertex2f(x, y + CELL);
      GL11.glTexCoord2f(right, bottom);
      GL11.glVertex2f(x + CELL, y + CELL);
      GL11.glTexCoord2f(right, v);
      GL11.glVertex2f(x + CELL, y);
   }
}
