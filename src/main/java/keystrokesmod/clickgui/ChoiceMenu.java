package keystrokesmod.clickgui;

import keystrokesmod.clickgui.components.impl.SelectorComponent;

import static keystrokesmod.clickgui.Frost.*;
import static keystrokesmod.clickgui.GuiStyle.contains;

/** One overlay above the panels. Wheel and click input are captured until dismissal. */
final class ChoiceMenu {
   private SelectorComponent owner;
   private int x, y, w, first, rows;
   private int anchorY, direction;
   private final UiTransition entrance = new UiTransition(120, 110);
   private final UiTransition[] highlights = new UiTransition[MAX_CHOICES];

   ChoiceMenu() {
      for (int i = 0; i < highlights.length; i++) highlights[i] = new UiTransition(105, 145);
   }

   boolean open() {
      return owner != null;
   }

   void close() {
      owner = null;
   }

   void show(GuiStyle ui, SelectorComponent choice, int screenWidth, int screenHeight) {
      owner = choice;
      entrance.reset();
      entrance.update(true, ui.frameTime());
      for (UiTransition highlight : highlights) highlight.reset();
      w = choice.width;
      for (int i = 0; i < choice.count(); i++) w = Math.max(w, ui.width(choice.option(i), Type.VALUE) + 26);
      w = Math.min(w, screenWidth - 12);
      x = Math.max(6, Math.min(screenWidth - w - 6, choice.x + choice.width - w));
      int below = choice.controlY() + FIELD_HEIGHT / 2 + MENU_PAD;
      int above = choice.controlY() - FIELD_HEIGHT / 2 - MENU_PAD;
      int room = Math.max(screenHeight - below, above) - 2 * MENU_PAD - 5;
      rows = Math.min(choice.count(), Math.max(1, Math.min(MAX_CHOICES, room / MENU_ROW)));
      int h = rows * MENU_ROW + 2 * MENU_PAD;
      direction = below + h <= screenHeight - 5 ? 1 : -1;
      anchorY = direction == 1 ? below : above - h;
      y = anchorY;
      first = Math.max(0, Math.min(choice.index() - rows / 2, choice.count() - rows));
   }

   void draw(GuiStyle ui) {
      if (!open()) return;
      if (!owner.setting.visible || !owner.interactive) {
         close();
         return;
      }
      int height = 2 * MENU_PAD + rows * MENU_ROW;
      y = anchorY - direction * Math.round(3 * (1 - entrance.fraction(ui.frameTime())));
      ui.modern.paint.glass(x, y, w, height, MODULE_RADIUS, 0);
      int selectedIndex = owner.index();
      for (int i = 0; i < rows; i++) {
         int top = y + MENU_PAD + i * MENU_ROW;
         boolean selected = first + i == selectedIndex;
         boolean over = ui.over(x + MENU_PAD, top, w - 2 * MENU_PAD, MENU_ROW);
         float hover = highlights[i].update(over, ui.frameTime());
         if (selected || hover > 0) ui.surface(x + MENU_PAD, top + 1, w - MENU_PAD * 2, MENU_ROW - 2,
            CONTROL_RADIUS, selected ? ENABLED : alpha(HOVER, hover), 0);
         ui.label(owner.option(first + i), x + 9, top + MENU_ROW / 2, w - 18,
            selected ? MINT : GuiStyle.mix(BODY, PRIMARY, hover), Type.VALUE);
      }
      if (rows < owner.count()) {
         int track = rows * MENU_ROW;
         int thumb = Math.max(6, track * rows / owner.count());
         ui.surface(x + w - 3, y + MENU_PAD + first * (track - thumb) / (owner.count() - rows),
            1.25f, thumb, 0.6f, alpha(PRIMARY, 0.45f), 0);
      }
   }

   void scroll(int wheel) {
      first = Math.max(0, Math.min(owner.count() - rows, first - Integer.signum(wheel)));
   }

   void click(int mx, int my, int button) {
      if (button == 0 && contains(mx, my, x + MENU_PAD, y + MENU_PAD, w - MENU_PAD * 2, rows * MENU_ROW)) {
         owner.select(first + (my - y - MENU_PAD) / MENU_ROW);
      }
      close();
   }
}
