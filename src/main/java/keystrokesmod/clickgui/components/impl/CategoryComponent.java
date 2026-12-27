package keystrokesmod.clickgui.components.impl;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import keystrokesmod.Raven;
import keystrokesmod.module.Module;
import keystrokesmod.utility.profile.Profile;

public class CategoryComponent {
   public final List<ModuleComponent> modules = new CopyOnWriteArrayList<>();
   public final Module.category category;
   public final String name;
   // Raven uses the original profile keys. Dropdown has its own layout.
   public float x = 5, y;
   public boolean opened;

   public CategoryComponent(Module.category category) {
      this.category = category;
      String id = category.name();
      name = Character.toUpperCase(id.charAt(0)) + id.substring(1);
      y = 5 + category.ordinal() * 20;
      for (Module mod : Raven.getModuleManager().inCategory(category)) {
         modules.add(new ModuleComponent(mod));
      }
   }

   public void reloadModules(boolean isProfile) {
      modules.clear();
      if (isProfile) {
         modules.add(new ModuleComponent(new keystrokesmod.utility.profile.Manager()));
         if (Raven.profileManager != null) {
            for (Profile profile : Raven.profileManager.profiles) {
               modules.add(new ModuleComponent(profile.getModule()));
            }
         }
      } else {
         modules.add(new ModuleComponent(new keystrokesmod.script.Manager()));
         if (Raven.scriptManager != null) {
            Raven.scriptManager.scripts.values().stream()
               .sorted(Comparator.comparing(Module::getName, String.CASE_INSENSITIVE_ORDER))
               .forEach(mod -> modules.add(new ModuleComponent(mod)));
         }
      }
   }
}
