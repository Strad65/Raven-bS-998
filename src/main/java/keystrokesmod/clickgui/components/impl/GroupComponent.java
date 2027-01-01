package keystrokesmod.clickgui.components.impl;

import keystrokesmod.clickgui.GuiStyle;
import keystrokesmod.clickgui.Frost;
import keystrokesmod.clickgui.UiTransition;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.setting.impl.GroupSetting;
import static keystrokesmod.clickgui.GuiStyle.*;

public class GroupComponent extends Component {
   final UiTransition reveal = UiTransition.reveal();
   int childHeight;
   int remaining;

   public boolean isOpened() {
      return reveal.active();
   }

   public GroupComponent(GroupSetting group) {
      super(group, null);
      height = 24;
   }

   @Override
   public void render(GuiStyle ui) {
      int cy = y + hitHeight / 2;
      if (ui.isModern()) {
         ui.label(setting.getName(), x, cy, width - Frost.CHEVRON_WIDTH, mix(Frost.BODY, Frost.PRIMARY, hover), Frost.Type.VALUE);
         ui.chevron(x + width - 5, cy, Frost.MUTED, reveal.fraction(ui.frameTime()) * 90);
         return;
      }
      ui.control(x - 4, cy - 10, width + 8, 20, 4, hovered ? ACTIVE : HOVER);
      ui.label(setting.getName(), x + 3, cy, width - 20, ui.accent);
      ui.detailIcon(isOpened() ? DOWN : RIGHT, x + width - 13, cy);
   }

   @Override
   public void click(int mx, int button) {
      if (button == 0 || button == 1) reveal.update(!isOpened(), System.nanoTime());
   }
}
