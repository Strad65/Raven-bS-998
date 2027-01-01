package keystrokesmod.clickgui.components.impl;

import keystrokesmod.clickgui.Frost;
import keystrokesmod.clickgui.Frost.Type;
import keystrokesmod.clickgui.GuiStyle;
import keystrokesmod.clickgui.UiTransition;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.setting.impl.SliderSetting;

/** A choice is still stored as the original numeric option index in profiles. */
public final class SelectorComponent extends Component {
   private final SliderSetting choice;
   private final Caption caption = new Caption();
   private boolean segmented, compact;
   private int controlY, controlX;
   private final UiTransition[] segments = {
      new UiTransition(120, 135), new UiTransition(120, 135), new UiTransition(120, 135)
   };
   private long lastDraw;
   private int measuredWidth, measuredScale = -1;
   private String measuredSuffix, measuredMinimum;

   public SelectorComponent(SliderSetting choice) {
      super(choice, choice.groupSetting);
      this.choice = choice;
   }

   public int count() {
      return choice.getOptions().length + (choice.canBeDisabled ? 1 : 0);
   }

   public int index() {
      return Math.max(0, Math.min(count() - 1, choice.getInputAsInt() + (choice.canBeDisabled ? 1 : 0)));
   }

   public String option(int index) {
      if (choice.canBeDisabled) {
         if (index == 0) return choice.getMinString() == null ? "Disabled" : choice.getMinString();
         index--;
      }
      if (index == 0 && choice.getMinString() != null) return choice.getMinString();
      String name = choice.getOptions()[index];
      return choice.getSuffix().isEmpty() ? name : name + choice.getSuffix();
   }

   public void select(int index) {
      if (index < 0 || index >= count() || index == index()) return;
      int value = index - (choice.canBeDisabled ? 1 : 0);
      if (value < 0) choice.setValueRaw(-1);
      else choice.setValue(value);
      SliderComponent.valueChanged();
   }

   @Override
   public void measure(GuiStyle ui, int availableWidth) {
      int w = availableWidth - indent(ui);
      if (measuredWidth == w && measuredScale == ui.fontScale() && measuredSuffix == choice.getSuffix()
         && measuredMinimum == choice.getMinString()) return;
      measuredWidth = w;
      measuredScale = ui.fontScale();
      measuredSuffix = choice.getSuffix();
      measuredMinimum = choice.getMinString();
      if (!ui.isModern()) {
         height = 32;
         return;
      }
      int longest = 0;
      for (int i = 0; i < count(); i++) longest = Math.max(longest, ui.width(option(i), Type.VALUE));
      segmented = count() >= 2 && count() <= 3 && longest + 8 <= w / count();
      compact = !segmented && ui.width(choice.getName()) + 6 + Math.max(55, longest + 20) <= w;
      height = compact ? 18 : 31 + caption.measure(ui, choice.getName(), w, true);
   }

   @Override
   public void render(GuiStyle ui) {
      if (count() == 0) {
         ui.label(choice.getName(), x, y + hitHeight / 2, width, GuiStyle.MUTED);
         return;
      }
      if (!ui.isModern()) {
         ui.label(choice.getName(), x, y + 6, width, GuiStyle.LABEL);
         ui.control(x, y + 12, width, 17, 4, hovered ? GuiStyle.TRACK : GuiStyle.HOVER);
         ui.label("<", x + 5, y + 20, 9, ui.accent);
         ui.label(">", x + width - 10, y + 20, 9, ui.accent);
         centered(ui, option(index()), x + 14, y + 20, width - 28, GuiStyle.TEXT);
         return;
      }
      controlY = y + hitHeight - Frost.FIELD_HEIGHT / 2 - 3;
      int left = x;
      if (compact) {
         ui.label(choice.getName(), x, controlY, width - 61, Frost.BODY);
         left += ui.width(choice.getName()) + 6;
      } else {
         caption.draw(ui, x, y + 8, width, Frost.BODY);
      }
      controlX = left;
      int w = x + width - left;
      ui.field(left, controlY, w, hover, false);
      int selectedIndex = index();
      if (segmented) {
         for (int i = 0; i < count(); i++) {
            int a = x + width * i / count(), b = x + width * (i + 1) / count();
            boolean selected = i == selectedIndex;
            if (!ui.follows(lastDraw)) segments[i].snap(selected);
            float progress = segments[i].update(selected, ui.frameTime());
            boolean over = ui.over(a, controlY - 8, b - a, Frost.FIELD_HEIGHT);
            if (progress > 0 || over) {
               ui.surface(a + 1, controlY - 7, b - a - 2, 14, Frost.CONTROL_RADIUS - 1,
                  GuiStyle.mix(over ? Frost.HOVER : Frost.ENABLED & 0xFFFFFF, Frost.ENABLED, progress),
                  Frost.INNER_STROKE * progress);
            }
            centered(ui, option(i), a, controlY, b - a, GuiStyle.mix(Frost.BODY, Frost.MINT, progress));
         }
         lastDraw = ui.frameTime();
      } else {
         ui.label(option(selectedIndex), left + 6, controlY, w - 20, Frost.PRIMARY, Type.VALUE);
         ui.chevron(x + width - 8, controlY, Frost.MUTED, 90);
      }
   }

   private void centered(GuiStyle ui, String text, int x, int cy, int width, int color) {
      int inset = Math.max(2, (width - ui.width(text, Type.VALUE)) / 2);
      ui.label(text, x + inset, cy, width - inset - 2, color, Type.VALUE);
   }

   public int controlY() {
      return controlY;
   }

   public boolean activate(int mx, int my, int button) {
      if (button != 0 || count() < 2 || mx < controlX || mx >= x + width || Math.abs(my - controlY) > Frost.FIELD_HEIGHT / 2) return false;
      if (!segmented) return true;
      select(((mx - x + 1) * count() - 1) / width);
      return false;
   }

   @Override
   public void click(int mx, int button) {
      if (count() > 1 && button <= 1) {
         int direction = button == 1 || mx < x + width / 2 ? -1 : 1;
         select((index() + direction + count()) % count());
      }
   }
}
