package keystrokesmod.clickgui;

import java.util.List;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.clickgui.components.impl.ModuleComponent;
import keystrokesmod.module.Module;
import keystrokesmod.module.setting.impl.GroupSetting;
import keystrokesmod.module.setting.impl.KeySetting;

/** No OpenGL context or wall-clock sleeps required. */
public final class ClickGuiMotionCheck {
   private static final long MS = 1_000_000L;

   public static void main(String[] args) {
      UiTransition reveal = UiTransition.reveal();
      check(reveal.update(true, 0) == 0, "opening must start at zero");
      float halfway = reveal.fraction(130 * MS);
      check(halfway > 0.5f && halfway < 1, "opening must decelerate");
      check(reveal.update(false, 130 * MS) == halfway, "closing jumped");
      float closing = reveal.fraction(225 * MS);
      check(closing > 0 && closing < halfway / 2, "closing must decelerate");
      check(reveal.update(true, 225 * MS) == closing, "reopening jumped");
      check(reveal.fraction(485 * MS) == 1, "opening did not settle");
      reveal.update(false, 485 * MS);
      check(reveal.fraction(675 * MS) == 0, "closing did not settle");

      GuiStyle ui = new GuiStyle(null);
      Module mod = new Module("Motion", Module.category.render);
      GroupSetting group = new GroupSetting("Group");
      mod.registerSetting(group);
      mod.registerSetting(new KeySetting(group, "First", 0));
      mod.registerSetting(new KeySetting(group, "Second", 0));
      ModuleComponent module = new ModuleComponent(mod);

      ui.beginFrame(MS);
      check(module.hover(ui, true) == 0, "hover flashed on entry");
      ui.beginFrame(61 * MS);
      float hover = module.hover(ui, true);
      check(hover > 0 && hover < 1, "missing hover fade");
      ui.beginFrame(145 * MS);
      check(module.hover(ui, false) == 1, "hover flashed on exit");
      ui.beginFrame(206 * MS);
      float fading = module.hover(ui, false);
      check(fading > 0 && fading < 1, "missing fade-out");
      ui.beginFrame(220 * MS);
      ui.beginFrame(235 * MS);
      check(module.hover(ui, false) == 0, "filtered row retained highlight");
      check(GuiStyle.mix(0x00FFFFFF, 0x28FFFFFF, 0.5f) == 0x14FFFFFF, "hover alpha");

      List<Component> rows = module.visibleSettings(ui, 140, false);
      check(rows.get(1).revealedHeight == 0 && !rows.get(1).interactive, "closed group is clickable");
      rows.get(0).click(0, 1);
      long now = System.nanoTime();
      ui.beginFrame(now + 300 * MS);
      module.measureSettings(ui, 140);
      check(rows.get(1).interactive && rows.get(2).interactive, "opened group is not clickable");
      rows.get(0).click(0, 1);
      ui.beginFrame(System.nanoTime() + 300 * MS);
      module.measureSettings(ui, 140);
      check(!rows.get(1).interactive && !rows.get(2).interactive, "closed group retained hit boxes");
   }

   private static void check(boolean condition, String message) {
      if (!condition) throw new AssertionError(message);
   }
}
