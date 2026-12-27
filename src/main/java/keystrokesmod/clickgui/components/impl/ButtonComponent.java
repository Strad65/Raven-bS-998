package keystrokesmod.clickgui.components.impl;

import keystrokesmod.clickgui.GuiStyle;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.Module;
import keystrokesmod.module.setting.impl.ButtonSetting;
import static keystrokesmod.clickgui.GuiStyle.*;

public class ButtonComponent extends Component {
   private final Caption caption = new Caption();
   private final Module mod;
   private final ButtonSetting button;

   public ButtonComponent(Module mod, ButtonSetting button) {
      super(button, button.group);
      this.mod = mod;
      this.button = button;
      height = button.isMethodButton ? 24 : 17;
   }

   private int labelWidth(GuiStyle ui, int width) {
      return width - (ui.pixel ? 14 : ui.isModern() ? 22 : 25);
   }

   @Override
   public void measure(GuiStyle ui, int availableWidth) {
      if (button.isMethodButton) return;
      int labelWidth = labelWidth(ui, availableWidth - (group == null ? 0 : 9));
      height = 17 + caption.measure(ui, button.getName(), labelWidth, ui.isModern());
   }

   @Override
   public void render(GuiStyle ui) {
      int cy = y + hitHeight / 2;
      if (button.isMethodButton) {
         ui.control(x, cy - 10, width, 20, 4, hovered ? TRACK : HOVER);
         ui.label(button.getName(), x + 7, cy, width - (ui.isModern() ? 14 : 27), TEXT);
         ui.detailIcon(RIGHT, x + width - 18, cy);
      } else {
         caption.draw(ui, x, cy - (height - 17) / 2, labelWidth(ui, width), hovered ? TEXT : LABEL);
         ui.toggle(x + width, cy, button.isToggled(), hovered);
      }
   }

   @Override
   public void click(int mx, int mouse) {
      if (mouse != 0) return;
      if (button.isMethodButton) {
         button.runMethod();
      } else {
         button.toggle();
         mod.guiButtonToggled(button);
         changed();
      }
   }
}
