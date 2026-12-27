package keystrokesmod.clickgui.components.impl;

import keystrokesmod.clickgui.GuiStyle;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.impl.render.ClickGUI;
import static keystrokesmod.clickgui.GuiStyle.*;

/** A discrete selector avoids switching layouts halfway through a slider drag. */
public final class StyleComponent extends Component {
   private final int index;

   public StyleComponent(int index) {
      super(ClickGUI.style, null);
      this.index = index;
   }

   @Override
   public void measure(GuiStyle ui, int availableWidth) {
      height = availableWidth < 100 ? 16 : availableWidth < 160 ? 23 : 38;
   }

   @Override
   public void render(GuiStyle ui) {
      boolean selected = ClickGUI.style.getInputAsInt() == index;
      int color = selected ? ui.accent : hovered ? TEXT : LABEL;
      int cy = y + hitHeight / 2;
      if (ui.drawOption(ClickGUI.style.getOptions()[index], x, cy, width, selected, hovered)) return;
      int left = x + 5;
      if (height == 16) {
         ui.label((selected ? "> " : "  ") + ClickGUI.style.getOptions()[index], x, cy, width, selected ? 0xFF189AFF : color);
         return;
      }
      ui.control(x, y + 2, width, height - 4, 5, selected ? ACTIVE : hovered ? TRACK : HOVER);
      if (height > 23) {
         // Miniature silhouettes of the layouts.
         int sx = x + 9;
         if (index == ClickGUI.MODERN) {
            for (int i = 0; i < 3; i++) box(sx + i * 8, cy - 6, 6, i == 1 ? 13 : 10, 2, color);
         } else if (index == ClickGUI.WORKSPACE) {
            rect(sx, cy - 7, 22, 14, TRACK);
            rect(sx + 1, cy - 6, 5, 12, color);
            rect(sx + 8, cy - 6, 5, 12, MUTED);
            rect(sx + 15, cy - 6, 6, 12, LABEL);
         } else {
            for (int i = 0; i < 3; i++) {
               int top = cy - 7 + (index == ClickGUI.RAVEN ? i * 3 : 0);
               rect(sx + i * 8, top, 6, i == 1 ? 12 : 8, MUTED);
               rect(sx + i * 8, top, 6, 3, color);
            }
         }
         left = sx + 32;
      }
      ui.label(ClickGUI.style.getOptions()[index], left, cy, x + width - left - 15, color);
      if (selected) rect(x + width - 11, cy - 2, 5, 5, color);
   }

   @Override
   public void click(int mx, int button) {
      if (button == 0 && ClickGUI.style.getInputAsInt() != index) {
         ClickGUI.style.setValue(index);
         changed();
      }
   }
}
