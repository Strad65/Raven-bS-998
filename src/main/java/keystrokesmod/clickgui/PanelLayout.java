package keystrokesmod.clickgui;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.clickgui.components.impl.CategoryComponent;
import keystrokesmod.clickgui.components.impl.ModuleComponent;
import keystrokesmod.clickgui.components.impl.SliderComponent;
import keystrokesmod.clickgui.components.impl.StyleComponent;
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.impl.render.ClickGUI;
import net.minecraft.client.gui.GuiTextField;

import static keystrokesmod.clickgui.GuiStyle.*;

/** The floating panel styles share scrolling, z-order and hit testing, but keep separate panel state. */
final class PanelLayout {
   private static final class Row {
      final ModuleComponent module;
      final Component setting;
      final int top, height, visible;

      Row(ModuleComponent module, Component setting, int top, int height, int visible) {
         this.module = module;
         this.setting = setting;
         this.top = top;
         this.height = height;
         this.visible = visible;
      }
   }

   private static final class Panel {
      final CategoryComponent category;
      final Map<ModuleComponent, ModuleExpansion> expansions = new HashMap<>();
      final List<Row> rows = new ArrayList<>();
      final WindowLayout.Scroll scroll = new WindowLayout.Scroll();
      int x, y, savedX, savedY, content, view, offset, enabled;
      boolean open, detached, shown, compactHidden, animating;
      long openedAt, lastClick;
      int reveal = -1;

      Panel(CategoryComponent category) {
         this.category = category;
      }

      void add(ModuleComponent module, Component setting, int height, int visible) {
         rows.add(new Row(module, setting, content, height, visible));
         content += visible;
      }

      boolean expanded(ModuleComponent module) {
         ModuleExpansion expansion = expansions.get(module);
         return expansion != null && expansion.isOpening();
      }

      int fit(int limit, boolean modern) {
         if (content <= limit || animating || limit < (modern ? 40 : 80)) return Math.min(content, limit);
         // At rest, finish the viewport on a row boundary even for mixed control heights.
         for (Row row : rows) {
            if (row.top + row.height > limit) return row.top;
         }
         return limit;
      }
   }

   private final boolean raven, modern;
   private final List<Panel> panels = new ArrayList<>();
   private final List<Panel> zOrder = new ArrayList<>();
   private int screenW, screenH, columns, gap, panelWidth, header, rowHeight, padding, toolbarY, footer;
   private boolean initialized, moved;
   private Panel drag;
   private int grabX, grabY, pressX, pressY;
   private String query = "";

   PanelLayout(int style, List<CategoryComponent> categories) {
      raven = style == ClickGUI.RAVEN;
      modern = style == ClickGUI.MODERN;
      for (CategoryComponent c : categories) panels.add(new Panel(c));
      zOrder.addAll(panels);
   }

   void resize(int width, int height) {
      drag = null;
      screenW = width;
      screenH = height;
      // Reserve a title for every category even on the smallest scaled Minecraft window.
      boolean compact = height < 330;
      columns = Math.max(2, Math.min(6, (width - 8) / 152));
      gap = compact ? 4 : modern ? 12 : 8;
      panelWidth = raven ? RavenSkin.WIDTH : Math.min(modern ? 136 : 154, (width - 12 - (columns - 1) * gap) / columns);
      header = raven ? 16 : compact ? 19 : modern ? 30 : 24;
      footer = modern && !compact ? 5 : 2;
      rowHeight = modern ? (compact ? 20 : 24) : raven || compact ? 16 : 18;
      padding = raven ? 4 : 11;
      toolbarY = compact ? 16 : Math.min(32, height / 22);
      if (!initialized && !raven) reset();
      initialized = true;
   }

   private void reset() {
      for (int i = 0; i < panels.size(); i++) {
         Panel panel = panels.get(i);
         panel.detached = false;
         panel.open = i < columns || (panel.category.category == Module.category.client && columns == 5 && screenH >= 360);
         panel.lastClick = panel.openedAt = 0;
         panel.reveal = -1;
         panel.expansions.clear();
         panel.scroll.reset();
      }
      zOrder.clear();
      zOrder.addAll(panels);
   }

   private void measure(GuiStyle ui, Panel panel) {
      CategoryComponent c = panel.category;
      if (raven) {
         panel.open = c.opened;
         panel.x = Math.round(c.x);
         panel.y = Math.round(c.y);
      } else if (panel.detached) {
         // Search temporarily reflows panels. It must never replace a dragged position.
         panel.x = panel.savedX;
         panel.y = panel.savedY;
      }
      panel.compactHidden = false;
      panel.rows.clear();
      panel.enabled = panel.content = panel.view = 0;
      panel.animating = false;
      panel.expansions.keySet().retainAll(c.modules);
      long now = System.nanoTime();
      for (ModuleComponent module : c.modules) {
         if (!query.isEmpty() && !module.mod.getName().toLowerCase(Locale.ROOT).contains(query)) continue;
         if (module.mod.isEnabled()) panel.enabled++;
         if (!isOpen(panel)) continue;
         panel.add(module, null, rowHeight, rowHeight);
         ModuleExpansion expansion = panel.expansions.get(module);
         if (expansion == null) continue;
         float fraction = expansion.fraction(now);
         if (!expansion.isOpening() && fraction <= 0) {
            panel.expansions.remove(module);
            continue;
         }
         panel.animating |= fraction < 1;
         addSettings(ui, panel, module, fraction);
      }
      panel.shown = query.isEmpty() || !panel.rows.isEmpty();
      if (panel.rows.isEmpty() && !raven) panel.content = rowHeight;
   }

   private int settingHeight(Component setting) {
      if (raven) return setting instanceof SliderComponent || setting instanceof StyleComponent ? 16 : 12;
      return setting.height + (modern ? 6 : 0);
   }

   private void addSettings(GuiStyle ui, Panel panel, ModuleComponent module, float fraction) {
      List<Component> settings = module.visibleSettings(ui, panelWidth - 2 * padding);
      int bindHeight = raven ? 12 : !module.mod.canBeEnabled() ? 0 : modern ? 27 : 21;
      int total = bindHeight;
      for (Component setting : settings) total += settingHeight(setting);
      int remaining = Math.round(total * fraction);
      for (Component setting : settings) {
         if (remaining <= 0) return;
         int height = settingHeight(setting);
         panel.add(module, setting, height, Math.min(height, remaining));
         remaining -= height;
      }
      if (remaining > 0) panel.add(module, module.bind, bindHeight, remaining);
   }

   private boolean isOpen(Panel panel) {
      return !panel.compactHidden && (panel.open || !query.isEmpty());
   }

   private boolean floating(Panel panel) {
      return raven || (panel.detached && query.isEmpty());
   }

   private void placeFloating(Panel panel) {
      int margin = Gui.limitToScreen.isToggled() ? 0 : panelWidth - 40;
      panel.x = Math.max(2 - margin, Math.min(panel.x, screenW - panelWidth - 3 + margin));
      int minY = raven ? 1 : toolbarY + 16;
      panel.y = Math.max(minY, Math.min(panel.y, screenH - header - (isOpen(panel) ? rowHeight * 2 + 4 : 4)));
      if (isOpen(panel)) {
         int limit = Math.max(0, screenH - panel.y - header - footer - 2);
         panel.view = revealHeight(panel, raven ? Math.min(panel.content, limit) : panel.fit(limit, modern));
      }
   }

   private int revealHeight(Panel p, int height) {
      if (p.openedAt == 0) return height;
      float t = 1 - (System.nanoTime() - p.openedAt) / 150_000_000f;
      if (t <= 0) {
         p.openedAt = 0;
         return height;
      }
      return Math.round(height * (1 - t * t * t));
   }

   private void arrange(GuiStyle ui) {
      for (Panel p : panels) {
         measure(ui, p);
         if (floating(p)) placeFloating(p);
      }
      if (raven) return;
      int count = 0;
      for (Panel p : panels) if (p.shown) count++;
      if (count == 0) return;
      int cols = Math.min(columns, count);
      int left = (screenW - cols * (panelWidth + gap) + gap) / 2;
      int top = toolbarY + 12 + gap;
      for (int col = 0; col < cols; col++) {
         int i = 0, available = screenH - top - 5 + gap, open = 0;
         Panel front = null;
         for (Panel p : panels) {
            if (!p.shown) continue;
            if (i++ % cols != col || floating(p)) continue;
            available -= header + gap + footer;
            if (isOpen(p)) {
               open++;
               if (front == null || p.lastClick > front.lastClick) front = p;
            }
         }
         // On short windows show one usable body instead of several clipped rows.
         boolean accordion = open > 1 && available / open < rowHeight * 3;
         if (accordion) open = 1;
         int y = top;
         i = 0;
         for (Panel p : panels) {
            if (!p.shown) continue;
            if (i++ % cols != col || floating(p)) continue;
            p.x = left + col * (panelWidth + gap);
            p.y = y;
            p.compactHidden = accordion && p != front;
            if (isOpen(p)) {
               int limit = Math.max(0, available / open--);
               p.view = revealHeight(p, p.fit(limit, modern));
               available -= p.view;
            }
            y += header + p.view + gap + footer;
         }
      }
   }

   private int panelHeight(Panel p) {
      return header + p.view + (modern && p.view == 0 ? 0 : footer);
   }

   private Panel at(int mx, int my) {
      for (int i = zOrder.size() - 1; i >= 0; i--) {
         Panel p = zOrder.get(i);
         if (p.shown && contains(mx, my, p.x, p.y, panelWidth, panelHeight(p))) return p;
      }
      return null;
   }

   void draw(GuiStyle ui, GuiTextField search, long elapsed, int mouseX, int mouseY) {
      String next = raven ? "" : search.getText().toLowerCase(Locale.ROOT).trim();
      if (!query.equals(next)) {
         query = next;
         for (Panel p : panels) p.scroll.reset();
      }
      if (drag != null && (moved || Math.abs(mouseX - pressX) + Math.abs(mouseY - pressY) > 2)) {
         drag.detached = moved = true;
         drag.savedX = mouseX - grabX;
         drag.savedY = mouseY - grabY;
         if (raven) {
            drag.category.x = drag.savedX;
            drag.category.y = drag.savedY;
         }
      }
      arrange(ui);
      if (drag != null && moved) {
         if (raven) {
            drag.category.x = drag.x;
            drag.category.y = drag.y;
         } else {
            drag.savedX = drag.x;
            drag.savedY = drag.y;
         }
      }
      if (raven) {
         if (!Gui.removeWatermark.isToggled()) RavenSkin.logo(screenW, screenH, elapsed);
      } else if (modern) {
         // Blur the scene once, after layout and before any panel text or controls.
         ui.modern.begin(ui, search, screenW / 2, toolbarY);
      } else {
         DropdownSkin.toolbar(ui, search, screenW / 2, toolbarY);
      }
      Panel hovered = at(ui.mouseX, ui.mouseY);
      int mx = ui.mouseX;
      boolean any = false;
      for (Panel p : zOrder) {
         if (!p.shown) continue;
         any = true;
         ui.mouseX = p == hovered ? mx : -10000;
         drawPanel(ui, p);
      }
      ui.mouseX = mx;
      if (!any) ui.label("No matches", screenW / 2 - 27, toolbarY + 34, 80, LABEL);
   }

   private void drawPanel(GuiStyle ui, Panel p) {
      boolean hover = ui.over(p.x, p.y, panelWidth, header);
      if (raven) {
         RavenSkin.panel(p.category, p.x, p.y, header + p.view + 1, hover);
      } else if (modern) {
         ui.modern.panel(p.category, p.x, p.y, panelWidth, header, panelHeight(p), hover);
      } else {
         ui.accent = DropdownSkin.accent(p.category.category.ordinal());
         DropdownSkin.panel(ui, p.category, p.x, p.y, panelWidth, header, panelHeight(p), isOpen(p), hover, p.enabled);
      }
      if (p.view <= 0) return;
      int top = p.y + header;
      p.offset = p.scroll.update(p.content, p.view);
      if (p.reveal >= 0 && p.openedAt == 0) {
         int target = Math.min(p.reveal, p.reveal + rowHeight * 4 - p.view);
         p.scroll.reveal(target);
         if (!p.animating) p.reveal = -1;
      }
      clip(p.x, top, panelWidth, p.view);
      if (p.rows.isEmpty()) ui.label("No modules", p.x + 11, top + rowHeight / 2, panelWidth - 22, MUTED);
      for (Row row : p.rows) {
         int y = top + row.top - p.offset;
         if (y + row.visible <= top || y >= top + p.view) continue;
         if (row.setting == null) {
            boolean over = ui.over(p.x, y, panelWidth, rowHeight) && ui.mouseY >= top;
            if (raven) RavenSkin.module(row.module.mod, p.x, y, over);
            else if (modern) ui.modern.module(ui, row.module.mod, p.x, y, panelWidth, rowHeight, p.expanded(row.module), over);
            else DropdownSkin.module(ui, row.module.mod, p.x, y, panelWidth, rowHeight, p.expanded(row.module), over);
         } else {
            Component setting = row.setting;
            // Keep the row at full size. Only its visible slice moves the following modules.
            if (row.visible < row.height) clip(p.x, top, panelWidth, Math.min(p.view, y + row.visible - top));
            setting.layout(ui, p.x + padding, y, p.x + panelWidth - padding, row.height);
            if (raven) RavenSkin.setting(ui, row.module.mod, setting);
            else {
               if (modern) rect(p.x + 5, y, panelWidth - 10, row.height, 0x10070E11);
               else DropdownSkin.settingBackground(ui, p.x, y, panelWidth, row.height);
               if (setting.group != null) rect(p.x + padding, y, 1, row.height, TRACK);
               setting.render(ui);
            }
            if (row.visible < row.height) clip(p.x, top, panelWidth, p.view);
         }
      }
      endClip();
      if (!raven && p.view >= 14) p.scroll.draw(p.x + panelWidth - 4, top, p.view, modern ? 0x50FFFFFF : 0xFF565D7B);
   }

   Component click(int mx, int my, int button, GuiTextField search) {
      if (!raven && Math.abs(my - toolbarY) <= 11) {
         if (mx >= screenW / 2 - 72 && mx < screenW / 2 + 72) {
            if (button == 1) search.setText("");
            else {
               search.mouseClicked(mx, my, button);
               search.setFocused(true);
            }
         } else if (button == 0 && mx >= screenW / 2 + 76 && mx < screenW / 2 + 153) {
            search.setText("");
            reset();
         }
         return null;
      }
      Panel p = at(mx, my);
      if (p == null) return null;
      zOrder.remove(p);
      zOrder.add(p);
      if (my < p.y + header) {
         if (!query.isEmpty()) {
            p.lastClick = System.nanoTime();
            return null;
         }
         if (button == 1) toggle(p);
         if (button == 0) {
            drag = p;
            moved = false;
            pressX = mx;
            pressY = my;
            grabX = mx - p.x;
            grabY = my - p.y;
         }
         return null;
      }
      p.lastClick = System.nanoTime();
      int localY = my - p.y - header;
      if (localY >= p.view) return null;
      for (Row row : p.rows) {
         int y = localY + p.offset - row.top;
         if (y < 0 || y >= row.visible) continue;
         if (row.setting != null) return p.expanded(row.module) && row.visible == row.height ? row.setting : null;
         ModuleComponent module = row.module;
         if (button == 1 || (button == 0 && (!module.mod.canBeEnabled() || (!raven && !modern && mx >= p.x + panelWidth - 23)))) {
            ModuleExpansion expansion = p.expansions.get(module);
            if (expansion == null) p.expansions.put(module, new ModuleExpansion(p.lastClick));
            else expansion.reverse(p.lastClick);
            p.reveal = p.expanded(module) ? row.top : -1;
         } else if (button == 0) module.mod.toggle();
         break;
      }
      return null;
   }

   private void toggle(Panel p) {
      p.lastClick = System.nanoTime();
      p.open = !isOpen(p);
      if (raven) p.category.opened = p.open;
      p.openedAt = p.open ? System.nanoTime() : 0;
   }

   void release(boolean click) {
      if (click && !raven && drag != null && !moved) toggle(drag);
      drag = null;
   }

   void scroll(int mx, int my, int delta) {
      Panel p = at(mx, my);
      if (p != null && p.view > 0) {
         p.reveal = -1;
         p.scroll.scroll(delta);
      }
   }

   JsonObject save() {
      JsonObject layout = new JsonObject();
      if (!initialized) return layout;
      for (Panel p : panels) {
         JsonObject state = new JsonObject();
         state.addProperty("open", p.open);
         if (p.detached) {
            state.addProperty("x", p.savedX);
            state.addProperty("y", p.savedY);
         }
         layout.add(p.category.category.name(), state);
      }
      return layout;
   }

   void restore(JsonObject layout) {
      if (layout.entrySet().isEmpty()) return;
      reset();
      initialized = true;
      for (Panel p : panels) {
         String id = p.category.category.name();
         if (!layout.has(id) || !layout.get(id).isJsonObject()) continue;
         JsonObject state = layout.getAsJsonObject(id);
         if (state.has("open")) p.open = state.get("open").getAsBoolean();
         if (state.has("x") && state.has("y")) {
            p.detached = true;
            p.savedX = state.get("x").getAsInt();
            p.savedY = state.get("y").getAsInt();
            zOrder.remove(p);
            zOrder.add(p);
         }
      }
   }
}
