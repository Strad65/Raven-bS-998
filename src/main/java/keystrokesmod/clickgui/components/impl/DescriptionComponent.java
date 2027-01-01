package keystrokesmod.clickgui.components.impl;

import java.util.List;
import keystrokesmod.clickgui.GuiStyle;
import keystrokesmod.clickgui.Frost;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.setting.impl.DescriptionSetting;

public class DescriptionComponent extends Component {
   private List<String> lines;
   private int measuredWidth;
   private int measuredScale = -1;

   public DescriptionComponent(DescriptionSetting description) {
      super(description, null);
   }

   @Override
   public void measure(GuiStyle ui, int availableWidth) {
      if (measuredScale != ui.fontScale() || measuredWidth != availableWidth) {
         measuredScale = ui.fontScale();
         measuredWidth = availableWidth;
         lines = ui.wrap(((DescriptionSetting)setting).getDesc(), availableWidth, Frost.Type.DESCRIPTION);
         height = 8 + lines.size() * Frost.LINE_HEIGHT;
      }
   }

   @Override
   public void render(GuiStyle ui) {
      int cy = y + 9 + (hitHeight - height) / 2;
      for (String line : lines) {
         ui.label(line, x, cy, width, GuiStyle.MUTED, Frost.Type.DESCRIPTION);
         cy += Frost.LINE_HEIGHT;
      }
   }
}
