package keystrokesmod.clickgui;

/** Modern metrics use scaled GUI units. The font sizes are physical pixels at 3x. */
public final class Frost {
   private Frost() {}

   public static final int PRIMARY = 0xFFF3F5FA, BODY = 0xFFD9DEE7, MUTED = 0xFFB1BAC8;
   public static final int MINT = 0xFFA7E8D2, ENABLED = 0x1FA7E8D2, HOVER = 0x12FFFFFF;
   public static final int PRESSED = 0x22000000, EXPANDED = 0x3D080D14, FIELD = 0x280A101A;
   public static final int GLASS = 0x7A171B22, TRACK = 0x38E5EEF5, THUMB = 0xFFE3ECEF;
   public static final int ERROR = 0xFFFFBAB6, UNSAVED = 0xFFEED2A8;
   public static final float PANEL_RADIUS = 8f, MODULE_RADIUS = 5.5f, CONTROL_RADIUS = 4.5f;
   public static final float INNER_STROKE = 0.06f, FIELD_STROKE = 0.11f;
   public static final int PANEL_WIDTH = 136, GAP = 14, HEADER = 28, FOOTER = 6, ROW = 22;
   public static final int INSET = 5, MODULE_X = 11, SETTING_X = 15, SETTING_RIGHT = 12;
   public static final int GROUP_INDENT = 6, BLOCK_END = 6, SETTING_GAP = 5;
   public static final int FIELD_HEIGHT = 17, SWITCH_WIDTH = 20, SWITCH_HEIGHT = 11;
   public static final int LINE_HEIGHT = 11, MENU_ROW = 19, SCROLL_WIDTH = 1;
   public static final int TOOLBAR_HEIGHT = 26, SEARCH_WIDTH = 144, SIDE_WIDTH = 75;
   public static final int SHADOW_MARGIN = 10;
   public static final int CHEVRON_WIDTH = 16;
   public static final int SLIDER_INSET = 4, SLIDER_HEIGHT = 27;
   public static final int SWITCH_ROW = 17, MENU_PAD = 4, MAX_CHOICES = 8;
   public static final int KEYBIND_ROW = 25, FIELD_HOVER = 0x38060B10;
   public static final int SWITCH_OFF = 0x46D9DEE7, SWITCH_HOVER = 0x65D9DEE7, SWITCH_THUMB_ON = 0xFF21463F;
   public static final int SHADOW = 0x32000000;
   public static final int DIM = 0x45090D10;

   public enum Type {
      TITLE(650, 21), MODULE(550, 19), LABEL(450, 17), VALUE(500, 17), DESCRIPTION(400, 15);

      final int weight;
      final int size;

      Type(int weight, int size) {
         this.weight = weight;
         this.size = size;
      }

      float pixels(int scale) {
         // Maintain a readable minimum when Minecraft reduces the scale on small windows.
         return Math.max(8f, size * (scale == 1 ? 0.53f : scale == 2 ? 0.90f : scale / 3f));
      }
   }

   public static int alpha(int color, float amount) {
      return (color & 0xFFFFFF) | (Math.round((color >>> 24) * amount) << 24);
   }
}
