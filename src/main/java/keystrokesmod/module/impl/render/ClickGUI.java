package keystrokesmod.module.impl.render;

import keystrokesmod.module.Module;
import keystrokesmod.module.setting.impl.SliderSetting;

/** Appearance is independent of the Client > Gui keybind that opens the screen. */
public class ClickGUI extends Module {
   public static final int RAVEN = 0, DROPDOWN = 1, WORKSPACE = 2, MODERN = 3;
   public static final SliderSetting style = new SliderSetting("Style", WORKSPACE, new String[]{"Raven", "Dropdown", "Workspace", "Modern"});

   public static final SliderSetting dropdownBlurRadius = new SliderSetting("Blur Radius (Dropdown)", "", "Off", 6, 0, 16, 0.5);

   public ClickGUI() {
      super("ClickGUI", category.render);
      canBeEnabled = false;
      registerSetting(style);
      registerSetting(dropdownBlurRadius);
   }
}
