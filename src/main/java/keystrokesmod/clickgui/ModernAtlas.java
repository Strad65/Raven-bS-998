package keystrokesmod.clickgui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import keystrokesmod.clickgui.Frost.Type;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.opengl.GL11;

/** Static Inter instances keep the same glyphs on Java 8 and across platforms. */
final class ModernAtlas {
   private static final int CELL = 16, COLUMNS = 16, LETTERS = 95;
   private static final Type[] TYPES = Type.values();
   private static final int CHEVRON = LETTERS * TYPES.length;
   private static final int ROWS = CHEVRON / COLUMNS + 1;
   private static final Font[] FONTS = new Font[TYPES.length];
   private final int[] advances = new int[CHEVRON];
   final int scale;
   private final DynamicTexture texture;

   private static Font face(Type type) {
      int id = type.ordinal();
      if (FONTS[id] == null) {
         String path = "/assets/keystrokesmod/fonts/Inter-" + type.weight + ".ttf";
         try (InputStream stream = ModernAtlas.class.getResourceAsStream(path)) {
            if (stream == null) throw new IOException(path);
            FONTS[id] = Font.createFont(Font.TRUETYPE_FONT, stream);
         } catch (IOException | FontFormatException e) {
            keystrokesmod.utility.Utils.log.warn("Could not load " + path, e);
            FONTS[id] = new Font(Font.SANS_SERIF, type == Type.TITLE ? Font.BOLD : Font.PLAIN, 10);
         }
      }
      return FONTS[id];
   }

   ModernAtlas(int scale) {
      this.scale = scale;
      int cell = CELL * scale;
      BufferedImage image = new BufferedImage(cell * COLUMNS, cell * ROWS, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = image.createGraphics();
      g.setColor(Color.WHITE);
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      for (Type type : TYPES) {
         g.setFont(face(type).deriveFont(type.pixels(scale)));
         FontMetrics metrics = g.getFontMetrics();
         int baseline = (cell + metrics.getAscent() - metrics.getDescent()) / 2;
         for (int i = 0; i < LETTERS; i++) {
            int slot = type.ordinal() * LETTERS + i;
            char letter = (char)(32 + i);
            advances[slot] = metrics.charWidth(letter);
            g.drawString(String.valueOf(letter), slot % COLUMNS * cell + scale, slot / COLUMNS * cell + baseline);
         }
      }
      g.translate(CHEVRON % COLUMNS * cell, CHEVRON / COLUMNS * cell);
      g.scale(scale, scale);
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      Path2D arrow = new Path2D.Float();
      arrow.moveTo(7, 5.5);
      arrow.lineTo(9.5, 8);
      arrow.lineTo(7, 10.5);
      g.draw(arrow);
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

   int width(String text, Type type) {
      int pixels = 0;
      int base = type.ordinal() * LETTERS - 32;
      for (int i = 0; i < text.length(); i++) pixels += advances[base + text.charAt(i)];
      return (pixels + scale - 1) / scale;
   }

   String trim(String text, int width, Type type) {
      int pixels = 0;
      int base = type.ordinal() * LETTERS - 32;
      int i = 0;
      while (i < text.length() && (pixels += advances[base + text.charAt(i)]) <= width * scale) i++;
      return text.substring(0, i);
   }

   void text(String text, int x, int cy, int color, Type type) {
      begin(color);
      int cursor = (x - 1) * scale;
      for (int i = 0; i < text.length(); i++) {
         int slot = text.charAt(i) - 32 + type.ordinal() * LETTERS;
         quad(slot, cursor / (float)scale, cy - CELL / 2);
         cursor += advances[slot];
      }
      end();
   }

   void chevron(int cx, int cy, int color, float degrees) {
      GlStateManager.pushMatrix();
      GlStateManager.translate(cx, cy, 0);
      GlStateManager.rotate(degrees, 0, 0, 1);
      begin(color);
      quad(CHEVRON, -CELL / 2, -CELL / 2);
      end();
      GlStateManager.popMatrix();
   }

   private void begin(int color) {
      GlStateManager.bindTexture(texture.getGlTextureId());
      GlStateManager.enableBlend();
      GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
      GlStateManager.color((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
      GL11.glBegin(GL11.GL_QUADS);
   }

   private static void end() {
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
