package keystrokesmod.clickgui.components.impl;

import keystrokesmod.clickgui.GuiStyle;
import keystrokesmod.clickgui.UiTransition;
import keystrokesmod.clickgui.Frost;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.Module;
import keystrokesmod.module.setting.impl.ButtonSetting;
import static keystrokesmod.clickgui.GuiStyle.*;

public class ButtonComponent extends Component {
   private final Caption caption = new Caption();
   private final Module mod;
   private final ButtonSetting button;
   private final UiTransition thumb = new UiTransition(165, 155);
   private long lastDraw;

   public ButtonComponent(Module mod, ButtonSetting button) {
      super(button, button.group);
      this.mod = mod;
      this.button = button;
      height = button.isMethodButton ? 24 : Frost.SWITCH_ROW;
   }

   private int labelWidth(GuiStyle ui, int width) {
      return width - (ui.pixel ? 14 : ui.isModern() ? Frost.SWITCH_WIDTH + 5 : 25);
   }

   @Override
   public void measure(GuiStyle ui, int availableWidth) {
      if (button.isMethodButton) return;
      int labelWidth = labelWidth(ui, availableWidth - indent(ui));
      height = Frost.SWITCH_ROW + caption.measure(ui, button.getName(), labelWidth, ui.isModern());
   }

   @Override
   public void render(GuiStyle ui) {
      int cy = y + hitHeight / 2;
      if (button.isMethodButton) {
         if (ui.isModern()) ui.field(x, cy, width, hover, false);
         else ui.control(x, cy - 10, width, 20, 4, hovered ? TRACK : HOVER);
         ui.label(button.getName(), x + 7, cy, width - (ui.isModern() ? 14 : 27), TEXT, Frost.Type.VALUE);
         ui.detailIcon(RIGHT, x + width - 18, cy);
      } else {
         caption.draw(ui, x, cy - (height - Frost.SWITCH_ROW) / 2, labelWidth(ui, width), ui.labelColor(hover));
         ui.toggle(x + width, cy, switchProgress(ui), hover);
      }
   }

   public float switchProgress(GuiStyle ui) {
      // A control revealed by scrolling should start at the actual saved state.
      if (!ui.follows(lastDraw)) thumb.snap(button.isToggled());
      lastDraw = ui.frameTime();
      return thumb.update(button.isToggled(), lastDraw);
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
