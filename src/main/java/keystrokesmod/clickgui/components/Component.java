package keystrokesmod.clickgui.components;

import java.util.Collections;
import java.util.List;
import keystrokesmod.Raven;
import keystrokesmod.clickgui.GuiStyle;
import keystrokesmod.clickgui.Frost;
import keystrokesmod.clickgui.UiTransition;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.utility.profile.ProfileModule;

/** A settings row. Rendering and hit testing share the same bounds, including group indentation. */
public abstract class Component {
   public final Setting setting;
   public final GroupSetting group;
   public int x, y, width;
   public int height = 20;
   // Measured in the active style, before and after clipping by a settings group.
   public int fullHeight, revealedHeight;
   public boolean interactive = true;
   protected boolean hovered;
   protected int hitHeight;
   protected float hover;
   private final UiTransition highlight = new UiTransition(110, 150);
   private long previousFrame;

   protected Component(Setting setting, GroupSetting group) {
      this.setting = setting;
      this.group = group;
   }

   public void measure(GuiStyle ui, int availableWidth) {}

   protected int indent(GuiStyle ui) {
      return group == null ? 0 : ui.isModern() ? Frost.GROUP_INDENT : 9;
   }

   /** Keep a stable label height while the value of a narrow control changes. */
   protected static final class Caption {
      private int measuredWidth, measuredScale = -1;
      private List<String> lines;

      public Caption() {}

      public int measure(GuiStyle ui, String text, int width, boolean wrap) {
         int limit = wrap ? width : 0;
         if (limit != measuredWidth || measuredScale != ui.fontScale()) {
            measuredWidth = limit;
            measuredScale = ui.fontScale();
            lines = wrap && ui.width(text) > width ? ui.wrap(text, width) : Collections.singletonList(text);
         }
         return (lines.size() - 1) * 12;
      }

      public void draw(GuiStyle ui, int x, int cy, int width, int color) {
         for (String line : lines) {
            ui.label(line, x, cy, width, ui.isModern() && line.startsWith("(") ? GuiStyle.MUTED : color);
            cy += 12;
         }
      }
   }

   public void layout(GuiStyle ui, int left, int top, int right) {
      layout(ui, left, top, right, height);
   }

   public void layout(GuiStyle ui, int left, int top, int right, int rowHeight) {
      hitHeight = rowHeight;
      x = left + (group != null && rowHeight <= 16 ? 4 : indent(ui));
      width = right - x;
      y = top;
      hovered = interactive && ui.over(x, y, width, hitHeight);
      if (!ui.follows(previousFrame)) highlight.reset();
      previousFrame = ui.frameTime();
      hover = ui.isModern() ? highlight.update(hovered, previousFrame) : hovered ? 1 : 0;
   }

   public boolean contains(int mx, int my) {
      return interactive && GuiStyle.contains(mx, my, x, y, width, hitHeight);
   }

   public abstract void render(GuiStyle ui);

   public void click(int mx, int button) {}

   protected static void changed() {
      if (Raven.currentProfile != null) ((ProfileModule)Raven.currentProfile.getModule()).saved = false;
   }
}
