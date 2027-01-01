package keystrokesmod.clickgui.components.impl;

import keystrokesmod.clickgui.GuiStyle;
import keystrokesmod.clickgui.Frost;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.setting.impl.KeySetting;
import org.lwjgl.input.Keyboard;
import static keystrokesmod.clickgui.GuiStyle.*;

public class BindComponent extends Component {
   private final Module mod;
   private final KeySetting key;
   public boolean binding;

   public BindComponent(Module mod, KeySetting key) {
      super(key, key == null ? null : key.group);
      this.mod = mod;
      this.key = key;
   }

   @Override
   public void render(GuiStyle ui) {
      int cy = y + hitHeight / 2;
      if (key == null && !mod.canBeEnabled()) {
         ui.label("No keybind", x, cy, width, MUTED);
         return;
      }
      String value = binding ? "Press a key" : currentKey();
      int valueWidth = ui.width(value, Frost.Type.VALUE);
      int w = Math.min(width * 2 / 3, Math.max(30, valueWidth + 12));
      int right = x + width;
      boolean showIcon = key == null && width > 145 && !ui.isModern();
      if (showIcon) icon(KEY, x, cy, MUTED);
      int left = x + (showIcon ? 18 : 0);
      String name = key != null ? key.getName() : mod.isHidden() ? "Keybind (hidden)" : "Keybind";
      ui.label(name, left, cy, right - w - left - 4, key == null && mod.isHidden() ? Frost.UNSAVED : ui.labelColor(hover));
      if (ui.isModern()) ui.field(right - w, cy, w, hover, binding);
      else ui.control(right - w, cy - 8, w, 16, 4, binding ? PURPLE : hovered ? TRACK : LINE);
      ui.label(value, right - w + Math.max(6, (w - valueWidth) / 2), cy, w - 10, binding ? TEXT : ui.accent, Frost.Type.VALUE);
   }

   public String currentKey() {
      return keyName(key == null ? mod.getKeycode() : key.getKey());
   }

   private String keyName(int code) {
      if (code == 0) return "None";
      if (code == 1069) return "Scroll up";
      if (code == 1070) return "Scroll down";
      if (code >= 1000) return "M" + (code - 1000);
      return code > 0 && code < Keyboard.KEYBOARD_SIZE && Keyboard.getKeyName(code) != null ? Keyboard.getKeyName(code) : "?";
   }

   @Override
   public void click(int mx, int button) {
      if (key == null && !mod.canBeEnabled()) return;
      if (button == 0) {
         binding = !binding;
      } else if (button == 1 && key == null && mod.moduleCategory() != Module.category.profiles) {
         mod.setHidden(!mod.isHidden());
         changed();
      }
   }

   public void bind(int code) {
      if (code == Keyboard.KEY_ESCAPE || code == Keyboard.KEY_0) {
         code = key == null && mod instanceof Gui ? Keyboard.KEY_RSHIFT : 0;
      }
      if (key == null) mod.setBind(code);
      else key.setKey(code);
      binding = false;
      changed();
   }
}
