package keystrokesmod.clickgui.components.impl;

import keystrokesmod.clickgui.GuiStyle;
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
      return (slider.isString ? slider.getSelectedOption() : Utils.asWholeNum(value)) + suffix;
   }

   public double fraction(double input) {
      double range = slider.getMax() - slider.getMin();
      if (range <= 0 || (slider.canBeDisabled && input == -1)) return 0;
      return Math.max(0, Math.min(1, (input - slider.getMin()) / range));
   }

   @Override
   public void measure(GuiStyle ui, int availableWidth) {
      int labelWidth = availableWidth - (group == null ? 0 : 9) - 26;
      int extraLines = caption.measure(ui, slider.getName(), labelWidth, ui.isModern() || ui.pixel);
      height = BASE_HEIGHT + extraLines + (ui.isModern() ? 4 : 0);
   }

   @Override
   public void render(GuiStyle ui) {
      double input = slider.getInput();
      String value = valueText(input);
      int valueWidth = Math.min(ui.width(value), width * 3 / 5);
      int top = y + (hitHeight - height) / 2;
      caption.draw(ui, x, top + 8, width - valueWidth - 5, hovered ? TEXT : LABEL);
      ui.label(value, x + width - valueWidth, top + 8, valueWidth, ui.accent);

      int fill = (int)Math.round((width - 6) * fraction(input));
      ui.slider(x, top + height - BASE_HEIGHT, width, fill, hovered);
   }

   public void drag(int mx, boolean raven) {
      // Use the knob's travel, including both end stops, for the inverse mapping.
      int inset = raven ? 0 : 3;
      double t = Math.max(0, Math.min(1, (mx - x - inset) / (double)(width - 2 * inset)));
      double old = slider.getInput();
      if (t == 0 && slider.canBeDisabled) {
         slider.setValueRaw(-1);
      } else {
         slider.setValue(SliderSetting.roundToInterval(slider.getMin() + t * (slider.getMax() - slider.getMin()), 4));
      }
      if (old == slider.getInput()) return;
      if (ModuleManager.hud != null && ModuleManager.hud.isEnabled() && !ModuleManager.organizedModules.isEmpty()) {
         ModuleManager.sort();
      }
      changed();
   }
}
