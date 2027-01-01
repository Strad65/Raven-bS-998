package keystrokesmod.clickgui.components.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import keystrokesmod.clickgui.Frost;
import keystrokesmod.clickgui.GuiStyle;
import keystrokesmod.clickgui.UiTransition;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.render.ClickGUI;
import keystrokesmod.module.setting.Setting;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.KeySetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.profile.ProfileModule;
import static keystrokesmod.clickgui.GuiStyle.*;

public class ModuleComponent {
   public final Module mod;
   public final BindComponent bind;
   private final List<Component> settings = new ArrayList<>();
   private final List<Component> classicStyles = new ArrayList<>();
   private final Map<GroupSetting, GroupComponent> groups = new HashMap<>();
   private final List<Component> visible = new ArrayList<>();
   private final UiTransition highlight = new UiTransition(135, 185);
   private final UiTransition pressed = new UiTransition(60, 120);
   private long lastFrame;

   public ModuleComponent(Module mod) {
      this.mod = mod;
      bind = new BindComponent(mod, null);
      for (Setting setting : mod.getSettings()) {
         if (setting == ClickGUI.style) {
            classicStyles.add(new DescriptionComponent(new DescriptionSetting(setting.getName())));
            for (int i = 0; i < ClickGUI.style.getOptions().length; i++) classicStyles.add(new StyleComponent(i));
         }
         if (setting instanceof SliderSetting) {
            SliderSetting slider = (SliderSetting)setting;
            settings.add(slider.isString ? new SelectorComponent(slider) : new SliderComponent(mod, slider));
         }
         if (setting instanceof ButtonSetting) settings.add(new ButtonComponent(mod, (ButtonSetting)setting));
         if (setting instanceof DescriptionSetting) settings.add(new DescriptionComponent((DescriptionSetting)setting));
         if (setting instanceof KeySetting) settings.add(new BindComponent(mod, (KeySetting)setting));
         if (setting instanceof GroupSetting) {
            GroupComponent group = new GroupComponent((GroupSetting)setting);
            settings.add(group);
            groups.put((GroupSetting)setting, group);
         }
      }
   }

   public float hover(GuiStyle ui, boolean over) {
      // Hidden or filtered rows must not flash a stale highlight when they reappear.
      if (!ui.follows(lastFrame)) {
         highlight.reset();
         pressed.reset();
      }
      lastFrame = ui.frameTime();
      return highlight.update(over, lastFrame);
   }

   public float press(GuiStyle ui, boolean down) {
      return pressed.update(down, ui.frameTime());
   }

   public void drawRow(GuiStyle ui, int x, int cy, int width, boolean selected, boolean over) {
      float hover = hover(ui, over);
      int background = selected ? mix(ACTIVE, 0xFF423E62, hover) : mix(0xFF171A28, HOVER, hover);
      if (selected || hover > 0) box(x, cy - 10, width, 20, 5, background);
      int color = mod.isEnabled() ? MINT : TRACK;
      boolean error = mod.script != null && mod.script.error;
      boolean unsaved = mod instanceof ProfileModule && mod.isEnabled() && !((ProfileModule)mod).saved;
      if (error) color = 0xFFFF8897;
      if (unsaved) color = 0xFFFFC783;
      boolean compact = width < 104;
      int dot = x + (compact ? 4 : 7);
      box(dot, cy - 3, 6, 6, 3, color);
      if (!mod.isEnabled() && !error) {
         box(dot + 1, cy - 2, 4, 4, 2, background);
      }
      ui.label(mod.getName(), dot + (compact ? 10 : 12), cy, width - (compact ? 16 : 36), error || unsaved ? color : selected ? TEXT : mix(LABEL, TEXT, hover));
      if (!compact && (selected || hover > 0)) icon(RIGHT, x + width - 15, cy, selected ? ACCENT : mix(MUTED & 0xFFFFFF, MUTED, hover));
   }

   public List<Component> visibleSettings(GuiStyle ui, int width, boolean raven) {
      visible.clear();
      for (GroupComponent group : groups.values()) group.childHeight = 0;
      for (Component row : settings) {
         if (row.setting == ClickGUI.style && !ui.isModern()) {
            for (Component item : classicStyles) {
               item.measure(ui, width);
               item.fullHeight = raven ? (item instanceof StyleComponent ? 16 : 12) : item.height;
               visible.add(item);
            }
            continue;
         }
         GroupComponent group = groups.get(row.group);
         if (!row.setting.visible || (group != null && !group.setting.visible)) continue;
         row.measure(ui, width);
         row.fullHeight = row.height + (ui.isModern() ? Frost.SETTING_GAP : 0);
         if (raven) row.fullHeight = row instanceof SliderComponent || row instanceof SelectorComponent ? 16 : 12;
         if (group != null) group.childHeight += row.fullHeight;
         visible.add(row);
      }

      // Reveal a group as a single block, even when its children have different heights.
      for (GroupComponent group : groups.values()) {
         group.remaining = Math.round(group.childHeight * group.reveal.fraction(ui.frameTime()));
      }
      for (Component row : visible) {
         GroupComponent group = groups.get(row.group);
         row.revealedHeight = row.fullHeight;
         if (group != null) {
            row.revealedHeight = Math.min(group.remaining, row.fullHeight);
            group.remaining -= row.revealedHeight;
         }
         row.interactive = group == null || (group.isOpened() && row.revealedHeight == row.fullHeight);
      }
      return visible;
   }

   public int measureSettings(GuiStyle ui, int width) {
      int height = 12;
      for (Component row : visibleSettings(ui, width, false)) height += row.revealedHeight;
      return height;
   }

   public void drawSettings(GuiStyle ui, int left, int right, int top, int bottom, int offset) {
      int clipWidth = right - left + 12;
      clip(left - 6, top, clipWidth, bottom - top);
      int y = top + 6 - offset;
      for (Component row : visible) {
         row.layout(ui, left, y, right);
         y += row.revealedHeight;
         if (row.revealedHeight == 0 || y <= top || row.y >= bottom) continue;
         boolean partial = row.revealedHeight < row.fullHeight;
         if (partial) clip(left - 6, top, clipWidth, Math.min(bottom, y) - top);
         if (row.group != null) box(left + 1, row.y, 1, row.revealedHeight, 0, TRACK);
         row.render(ui);
         if (partial) clip(left - 6, top, clipWidth, bottom - top);
      }
      if (visible.isEmpty()) ui.label("No settings", left, top + 20, right - left, MUTED);
      endClip();
   }

   public Component hit(int mx, int my) {
      for (Component row : visible) {
         if (row.contains(mx, my)) return row;
      }
      return null;
   }
}
