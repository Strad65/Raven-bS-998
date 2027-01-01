package keystrokesmod.clickgui;

/** All dimensions and pointer coordinates are in Minecraft's scaled GUI units. */
final class WindowLayout {
   static final int ROW = 21;
   int x, y, width, height, listX, panelX, right, top, bottom, listTop, categoryStep;
   int offsetX, offsetY;

   void place(int screenWidth, int screenHeight, int categoryCount, boolean limit) {
      width = Math.max(280, Math.min(546, screenWidth - 12));
      height = Math.max(218, Math.min(374, screenHeight - 12));
      int centerX = (screenWidth - width) / 2;
      int centerY = (screenHeight - height) / 2;
      int margin = limit ? 0 : Math.max(0, width - 65);
      x = Math.max(-margin, Math.min(centerX + offsetX, screenWidth - width + margin));
      y = Math.max(0, Math.min(centerY + offsetY, screenHeight - (limit ? height : 32)));
      offsetX = x - centerX;
      offsetY = y - centerY;
      listX = x + Math.max(82, width / 5);
      panelX = listX + Math.max(94, width * 3 / 10);
      right = x + width;
      top = y + (height < 275 ? 28 : 36);
      bottom = y + height - (height < 275 ? 24 : 30);
      listTop = top + 32;
      categoryStep = Math.max(1, Math.min(26, (bottom - top - 8) / categoryCount));
   }

   static final class Scroll {
      private int offset, maximum, target, start;
      private long started;

      void reset() {
         target = offset = maximum = start = 0;
      }

      void scroll(int amount) {
         start = offset;
         target = Math.max(0, Math.min(maximum, target + amount));
         started = System.nanoTime();
      }

      void reveal(int minimum) {
         int next = Math.min(maximum, minimum);
         if (next <= target) return;
         if (offset == target) {
            start = offset;
            started = System.nanoTime();
         }
         target = next;
      }

      int update(int content, int visible) {
         maximum = Math.max(0, content - visible);
         target = Math.min(target, maximum);
         float remaining = Math.max(0, 1 - (System.nanoTime() - started) / 145_000_000f);
         offset = Math.min(maximum, target + Math.round((start - target) * remaining * remaining * remaining));
         return offset;
      }

      void draw(int x, int y, int height) {
         draw(x, y, height, 0xFF565D7B, 2);
      }

      boolean moving(long now) {
         return offset != target || (started != 0 && now - started < 440_000_000L);
      }

      void draw(int x, int y, int height, int color, int width) {
         if (maximum <= 0) return;
         int thumb = Math.max(14, height * height / (height + maximum));
         GuiStyle.box(x, y + (height - thumb) * offset / maximum, width, thumb, 1, color);
      }
   }
}
