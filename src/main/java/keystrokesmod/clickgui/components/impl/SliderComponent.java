package keystrokesmod.clickgui.components.impl;

import keystrokesmod.clickgui.GuiStyle;
import keystrokesmod.clickgui.Frost;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.Utils;
import static keystrokesmod.clickgui.GuiStyle.*;

public class SliderComponent extends Component {
   private static final int BASE_HEIGHT = 25;
   private final Caption caption = new Caption();
   private final SliderSetting slider;
   private final boolean script;
   private int inset = 3;
   private int measuredWidth, measuredScale = -1;
   private boolean measuredPixel;
   private String measuredSuffix, measuredMinimum;

   public SliderComponent(Module mod, SliderSetting slider) {
      super(slider, slider.groupSetting);
      this.slider = slider;
      script = mod.moduleCategory() == Module.category.scripts;
      height = BASE_HEIGHT;
   }

   public String valueText(double value) {
      if (slider.canBeDisabled && value == -1) {
         return slider.getMinString() != null ? slider.getMinString() : "Disabled";
      }
      if (value == slider.getMin() && slider.getMinString() != null) return slider.getMinString();
      String suffix = slider.getSuffix();
      if (!script && value != 1 && (" second".equals(suffix) || " block".equals(suffix) || " tick".equals(suffix))) {
         suffix += "s";
      }
      return Utils.asWholeNum(value) + suffix;
   }

   public double fraction(double input) {
      double range = slider.getMax() - slider.getMin();
      if (range <= 0 || (slider.canBeDisabled && input == -1)) return 0;
      return Math.max(0, Math.min(1, (input - slider.getMin()) / range));
   }

   @Override
   public void measure(GuiStyle ui, int availableWidth) {
      int w = availableWidth - indent(ui);
      if (w == measuredWidth && measuredScale == ui.fontScale() && measuredPixel == ui.pixel && measuredSuffix == slider.getSuffix()
         && measuredMinimum == slider.getMinString()) return;
      measuredWidth = w;
      measuredPixel = ui.pixel;
      measuredScale = ui.fontScale();
      measuredSuffix = slider.getSuffix();
      measuredMinimum = slider.getMinString();
      int reserve = 26;
      if (ui.isModern()) {
         int min = ui.width(valueText(slider.getMin()), Frost.Type.VALUE);
         int max = ui.width(valueText(slider.getMax()), Frost.Type.VALUE);
         int disabled = slider.canBeDisabled ? ui.width(valueText(-1), Frost.Type.VALUE) : 0;
         reserve = Math.min(w / 2, Math.max(26, Math.max(disabled, Math.max(min, max)) + 8));
      }
      int extraLines = caption.measure(ui, slider.getName(), w - reserve, ui.isModern() || ui.pixel);
      height = (ui.isModern() ? Frost.SLIDER_HEIGHT : BASE_HEIGHT) + extraLines;
   }

   @Override
   public void render(GuiStyle ui) {
      double input = slider.getInput();
      String value = valueText(input);
      int valueWidth = Math.min(ui.width(value, Frost.Type.VALUE), width * 3 / 5);
      int top = y + (hitHeight - height) / 2;
      caption.draw(ui, x, top + 8, width - valueWidth - 5, ui.labelColor(hover));
      ui.label(value, x + width - valueWidth, top + 8, valueWidth, ui.accent, Frost.Type.VALUE);

      inset = ui.isModern() ? Frost.SLIDER_INSET : 3;
      int fill = (int)Math.round((width - inset * 2) * fraction(input));
      ui.slider(x, top + height - BASE_HEIGHT, width, fill, hover);
   }

   public void drag(int mx, boolean raven) {
      // Use the knob's travel, including both end stops, for the inverse mapping.
      int inset = raven ? 0 : this.inset;
      double t = Math.max(0, Math.min(1, (mx - x - inset) / (double)(width - 2 * inset)));
      double old = slider.getInput();
      if (t == 0 && slider.canBeDisabled) {
         slider.setValueRaw(-1);
      } else {
         slider.setValue(SliderSetting.roundToInterval(slider.getMin() + t * (slider.getMax() - slider.getMin()), 4));
      }
      if (old != slider.getInput()) valueChanged();
   }

   static void valueChanged() {
      if (ModuleManager.hud != null && ModuleManager.hud.isEnabled() && !ModuleManager.organizedModules.isEmpty()) {
         ModuleManager.sort();
      }
      changed();
   }
}
