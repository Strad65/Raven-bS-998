package keystrokesmod.clickgui;

import java.util.ArrayList;
import java.util.List;
import keystrokesmod.clickgui.Frost.Type;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.shader.RoundedUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

public final class GuiStyle {
   public static final int TEXT = 0xFFF1F2FC, LABEL = 0xFFC6CBDF, MUTED = 0xFF939BB6;
   public static final int ACCENT = 0xFFB7ADFF, PURPLE = 0xFF8976F2, MINT = 0xFF79E2C0;
   public static final int LINE = 0xFF2B3043, TRACK = 0xFF393F56, HOVER = 0xFF262B40, ACTIVE = 0xFF343053;
   public static final int SEARCH = 11, RIGHT = 12, DOWN = 13, CLOSE = 14, KEY = 15;
   private static final ResourceLocation ICONS = new ResourceLocation("keystrokesmod", "textures/clickgui.png");
   private final FontRenderer font;
   public int mouseX, mouseY;
   public boolean pixel;
   ModernSkin modern;
   public int accent = ACCENT;
   private String tooltip;
   private long previousFrame;
   private long frameTime;

   void beginFrame(long now) {
      previousFrame = frameTime;
      frameTime = now;
   }

   public long frameTime() {
      return frameTime;
   }

   public boolean follows(long lastFrame) {
      return lastFrame != 0 && previousFrame == lastFrame;
   }

   /** Interpolate straight ARGB without allocating Color objects for every row. */
   public static int mix(int from, int to, float amount) {
      if (amount <= 0) return from;
      if (amount >= 1) return to;
      int color = 0;
      for (int shift = 0; shift <= 24; shift += 8) {
         int a = (from >>> shift) & 255;
         int b = (to >>> shift) & 255;
         color |= Math.round(a + (b - a) * amount) << shift;
      }
      return color;
   }

   public GuiStyle(FontRenderer font) {
      this.font = font;
   }

   public boolean over(int x, int y, int w, int h) {
      return contains(mouseX, mouseY, x, y, w, h);
   }

   public static boolean contains(int mx, int my, int x, int y, int w, int h) {
      return mx >= x && mx < x + w && my >= y && my < y + h;
   }

   public static void rect(int x, int y, int w, int h, int color) {
      if (w > 0 && h > 0) Gui.drawRect(x, y, x + w, y + h, color);
   }

   /** Stepped corners snapped to whole GUI pixels. */
   public static void cut(int x, int y, int w, int h, int color) {
      rect(x + 2, y, w - 4, 1, color);
      rect(x + 1, y + 1, w - 2, 1, color);
      rect(x, y + 2, w, h - 4, color);
      rect(x + 1, y + h - 2, w - 2, 1, color);
      rect(x + 2, y + h - 1, w - 4, 1, color);
   }

   /** Feather the classic panels with a single eight-sided strip, without a blur pass. */
   static void softBorder(int x, int y, int width, int height, int color) {
      int right = x + width, bottom = y + height;
      GlStateManager.enableBlend();
      GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
      GlStateManager.disableTexture2D();
      GlStateManager.shadeModel(GL11.GL_SMOOTH);
      GL11.glBegin(GL11.GL_QUAD_STRIP);
      borderPair(x + 2, y, -2, -6, color);
      borderPair(right - 2, y, 2, -6, color);
      borderPair(right, y + 2, 6, -2, color);
      borderPair(right, bottom - 2, 6, 2, color);
      borderPair(right - 2, bottom, 2, 6, color);
      borderPair(x + 2, bottom, -2, 6, color);
      borderPair(x, bottom - 2, -6, 2, color);
      borderPair(x, y + 2, -6, -2, color);
      borderPair(x + 2, y, -2, -6, color);
      GL11.glEnd();
      GlStateManager.shadeModel(GL11.GL_FLAT);
      GlStateManager.color(1, 1, 1, 1);
      GlStateManager.enableTexture2D();
      GlStateManager.disableBlend();
   }

   private static void borderPair(int x, int y, int dx, int dy, int color) {
      float r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
      GlStateManager.color(r, g, b, 0);
      GL11.glVertex2i(x + dx, y + dy);
      GlStateManager.color(r, g, b, (color >>> 24) / 255f);
      GL11.glVertex2i(x, y);
   }

   public void control(int x, int y, int w, int h, int radius, int color) {
      if (pixel) cut(x, y, w, h, color);
      else box(x, y, w, h, radius, color);
   }

   public void field(int x, int cy, int w, float hover, boolean active) {
      int fill = active ? Frost.ENABLED : mix(Frost.FIELD, Frost.FIELD_HOVER, hover);
      modern.paint.surface(x, cy - Frost.FIELD_HEIGHT / 2f, w, Frost.FIELD_HEIGHT, Frost.CONTROL_RADIUS,
         fill, Frost.FIELD_STROKE + 0.07f * hover);
   }

   public void surface(float x, float y, float w, float h, float radius, int color, float stroke) {
      modern.paint.surface(x, y, w, h, radius, color, stroke);
   }

   public void chevron(int cx, int cy, int color, float degrees) {
      modern.atlas.chevron(cx, cy, color, degrees);
   }

   public static void box(float x, float y, float w, float h, float radius, int color) {
      if (w > 0 && h > 0) RoundedUtils.drawRound(x, y, w, h, Math.min(radius, Math.min(w, h) / 2), color);
   }

   public static void clip(int x, int y, int w, int h) {
      GL11.glEnable(GL11.GL_SCISSOR_TEST);
      RenderUtils.scissor(x, y, w, h);
   }

   public static void endClip() {
      GL11.glDisable(GL11.GL_SCISSOR_TEST);
   }

   public int width(String text) {
      return width(text, Type.LABEL);
   }

   public int width(String text, Type type) {
      if (modern != null && ModernAtlas.supports(text)) return modern.atlas.width(text, type);
      return font.getStringWidth(text);
   }

   public int labelColor(float hover) {
      return isModern() ? mix(Frost.BODY, Frost.PRIMARY, hover) : mix(LABEL, TEXT, hover);
   }

   public int fontScale() {
      return modern == null ? 0 : modern.atlas.scale;
   }

   public List<String> wrap(String text, int availableWidth) {
      return wrap(text, availableWidth, Type.LABEL);
   }

   public List<String> wrap(String text, int availableWidth, Type type) {
      if (modern == null || !ModernAtlas.supports(text)) return font.listFormattedStringToWidth(text, availableWidth);
      List<String> lines = new ArrayList<>();
      while (width(text, type) > availableWidth) {
         int end = Math.max(1, modern.atlas.trim(text, availableWidth, type).length());
         int space = text.lastIndexOf(' ', end);
         if (space > 0) end = space;
         lines.add(text.substring(0, end));
         text = text.substring(end).trim();
      }
      lines.add(text);
      return lines;
   }

   public boolean isModern() {
      return modern != null;
   }

   public void label(String text, int x, int centerY, int maxWidth, int color) {
      label(text, x, centerY, maxWidth, color, Type.LABEL);
   }

   public void label(String text, int x, int centerY, int maxWidth, int color, Type weight) {
      if (maxWidth <= 0) return;
      boolean smooth = modern != null && ModernAtlas.supports(text);
      if ((smooth ? modern.atlas.width(text, weight) : font.getStringWidth(text)) > maxWidth) {
         if (over(x, centerY - 6, maxWidth, 12)) tooltip = text;
         int remaining = Math.max(0, maxWidth - (smooth ? modern.atlas.width("...", weight) : font.getStringWidth("...")));
         text = (smooth ? modern.atlas.trim(text, remaining, weight) : font.trimStringToWidth(text, remaining)) + "...";
      }
      if (smooth) {
         if (color == LABEL) color = Frost.BODY;
         if (color == MUTED) color = Frost.MUTED;
         modern.atlas.text(text, x, centerY, color, weight);
      } else {
         font.drawString(text, x, centerY - 4, color, false);
      }
   }

   public void tooltip(int screenWidth, int screenHeight) {
      if (tooltip == null) return;
      int w = Math.min(width(tooltip) + 14, screenWidth - 4);
      int x = Math.max(2, Math.min(mouseX + 8, screenWidth - w - 2));
      int y = mouseY + 30 < screenHeight ? mouseY + 10 : mouseY - 26;
      if (modern != null) modern.paint.glass(x, y, w, 18, Frost.CONTROL_RADIUS, 0);
      else {
         box(x, y, w, 18, 4, 0xFF454967);
         box(x + 1, y + 1, w - 2, 16, 3, 0xFF151725);
      }
      label(tooltip, x + 7, y + 9, w - 12, TEXT);
      tooltip = null;
   }

   public void detailIcon(int id, int x, int cy) {
      if (modern == null) icon(id, x, cy, accent);
   }

   public void slider(int x, int y, int width, int fill, float level) {
      boolean hover = level > 0;
      if (modern != null) {
         modern.slider(x, y + 18, width, fill, level);
      } else if (pixel) {
         rect(x, y + 17, width, 3, TRACK);
         rect(x, y + 17, fill + 3, 3, accent);
         rect(x + fill, y + 15, 6, 7, hover ? TEXT : accent);
         rect(x + fill + 2, y + 16, 2, 5, 0xFF202334);
      } else {
         box(x, y + 16, width, 4, 2, TRACK);
         box(x, y + 16, fill + 3, 4, 2, PURPLE);
         box(x + fill - 1, y + 14, 8, 8, 4, hover ? TEXT : ACCENT);
      }
   }

   public void toggle(int right, int cy, float progress, float level) {
      boolean hover = level > 0;
      if (modern != null) {
         modern.toggle(right, cy, progress, level);
         return;
      }
      if (pixel) {
         rect(right - 10, cy - 5, 10, 10, mix(hover ? LABEL : TRACK, accent, progress));
         rect(right - 9, cy - 4, 8, 8, 0xFF101521);
         if (progress > 0) {
            int check = Frost.alpha(accent, progress);
            rect(right - 8, cy - 1, 2, 2, check);
            rect(right - 6, cy + 1, 2, 2, check);
            rect(right - 4, cy - 1, 2, 2, check);
            rect(right - 3, cy - 3, 2, 2, check);
         }
         return;
      }
      box(right - 20, cy - 5, 20, 10, 5, mix(hover ? 0xFF535B77 : TRACK, hover ? ACCENT : PURPLE, progress));
      box(right - 18 + 10 * progress, cy - 3, 6, 6, 3, mix(LABEL, TEXT, progress));
   }

   public static void icon(int id, int x, int cy, int color) {
      // The first eleven atlas cells follow Module.category. The raven occupies the second row.
      boolean raven = id == -1;
      int size = raven ? 24 : 12;
      Minecraft.getMinecraft().getTextureManager().bindTexture(ICONS);
      GlStateManager.enableBlend();
      GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
      GlStateManager.color((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
      Gui.drawModalRectWithCustomSizedTexture(x, cy - size / 2, raven ? 0 : id * 12, raven ? 12 : 0, size, size, 192, 36);
      GlStateManager.color(1, 1, 1, 1);
      GlStateManager.disableBlend();
   }
}
