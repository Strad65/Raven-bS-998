package keystrokesmod.clickgui.components.impl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import keystrokesmod.clickgui.GuiStyle;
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
   private final Map<GroupSetting, GroupComponent> groups = new HashMap<>();
   private final List<Component> visible = new ArrayList<>();

   public ModuleComponent(Module mod) {
      this.mod = mod;
      bind = new BindComponent(mod, null);
      for (Setting setting : mod.getSettings()) {
         if (setting == ClickGUI.style) {
            settings.add(new DescriptionComponent(new DescriptionSetting(setting.getName())));
            for (int i = 0; i < ClickGUI.style.getOptions().length; i++) settings.add(new StyleComponent(i));
            continue;
         }
         if (setting instanceof SliderSetting) settings.add(new SliderComponent(mod, (SliderSetting)setting));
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

   public void drawRow(GuiStyle ui, int x, int cy, int width, boolean selected, boolean hover) {
      if (selected || hover) box(x, cy - 10, width, 20, 5, selected ? ACTIVE : HOVER);
      int color = mod.isEnabled() ? MINT : TRACK;
      boolean error = mod.script != null && mod.script.error;
      boolean unsaved = mod instanceof ProfileModule && mod.isEnabled() && !((ProfileModule)mod).saved;
      if (error) color = 0xFFFF8897;
      if (unsaved) color = 0xFFFFC783;
      boolean compact = width < 104;
      int dot = x + (compact ? 4 : 7);
      box(dot, cy - 3, 6, 6, 3, color);
      if (!mod.isEnabled() && !error) {
         box(dot + 1, cy - 2, 4, 4, 2, selected ? ACTIVE : hover ? HOVER : 0xFF171A28);
      }
      ui.label(mod.getName(), dot + (compact ? 10 : 12), cy, width - (compact ? 16 : 36), error || unsaved ? color : selected || hover ? TEXT : LABEL);
      if (!compact && (selected || hover)) icon(RIGHT, x + width - 15, cy, selected ? ACCENT : MUTED);
   }

   public List<Component> visibleSettings(GuiStyle ui, int width) {
      visible.clear();
      for (Component row : settings) {
         GroupComponent group = groups.get(row.group);
         if (!row.setting.visible || (group != null && (!group.opened || !group.setting.visible))) continue;
         visible.add(row);
         row.measure(ui, width);
      }
      return visible;
   }

   public int measureSettings(GuiStyle ui, int width) {
      int height = 12;
      for (Component row : visibleSettings(ui, width)) height += row.height;
      return height;
   }

   public void drawSettings(GuiStyle ui, int left, int right, int top, int bottom, int offset) {
      clip(left - 6, top, right - left + 12, bottom - top);
      int y = top + 6 - offset;
      for (Component row : visible) {
         row.layout(ui, left, y, right);
         y += row.height;
         if (y <= top || row.y >= bottom) continue;
         if (row.group != null) box(left + 1, row.y, 1, row.height, 0, TRACK);
         row.render(ui);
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
