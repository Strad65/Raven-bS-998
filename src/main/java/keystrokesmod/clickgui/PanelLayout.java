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
import keystrokesmod.module.Module;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.impl.render.ClickGUI;
import net.minecraft.client.gui.GuiTextField;

import static keystrokesmod.clickgui.GuiStyle.*;

/** The floating panel styles share scrolling, z-order and hit testing, but keep separate panel state. */
final class PanelLayout {
   private static final class Row {
      ModuleComponent module;
      Component setting;
      int top, height, visible;
      int blockHeight;
      float expansion;

      void set(ModuleComponent module, Component setting, int top, int height, int visible) {
         blockHeight = 0;
         expansion = 0;
         this.module = module;
         this.setting = setting;
         this.top = top;
         this.height = height;
         this.visible = visible;
      }
   }

   private static final class Panel {
      final CategoryComponent category;
      final Map<ModuleComponent, UiTransition> expansions = new HashMap<>();
      final List<Row> rows = new ArrayList<>();
      int usedRows;
      final WindowLayout.Scroll scroll = new WindowLayout.Scroll();
      int x, y, savedX, savedY, content, view, offset, enabled;
      boolean open, detached, shown, compactHidden, animating;
      final UiTransition scrollbar = new UiTransition(100, 260);
      final UiTransition headerHover = new UiTransition(135, 185);
      UiTransition resize;
      int previousView;
      boolean wasAnimating;
      long lastClick;
      int reveal = -1;

      Panel(CategoryComponent category) {
         this.category = category;
      }

      Row add(ModuleComponent module, Component setting, int height, int visible) {
         // Reuse the measured rows between frames. Hidden rows are released after layout.
         if (usedRows == rows.size()) rows.add(new Row());
         Row row = rows.get(usedRows++);
         row.set(module, setting, content, height, visible);
         content += visible;
         return row;
      }

      void animateView(long now) {
         previousView = view;
         resize = UiTransition.reveal();
         resize.update(true, now);
      }

      void setView(int target, long now) {
         // Row snapping can change the viewport by a few pixels on the last frame.
         if (wasAnimating && !animating && resize == null && target > 0 && target < view) {
            previousView = view;
            resize = new UiTransition(105, 105);
            resize.update(true, now);
         }
         view = target;
         if (resize == null) return;
         float fraction = resize.fraction(now);
         view = Math.round(previousView + (target - previousView) * fraction);
         if (fraction >= 1) resize = null;
      }

      boolean expanded(ModuleComponent module) {
         UiTransition expansion = expansions.get(module);
         return expansion != null && expansion.active();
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
   private ModuleComponent pressed;
   private int pressedButton;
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
      pressed = null;
      for (Panel p : panels) {
         p.resize = null;
         p.headerHover.reset();
      }
      screenW = width;
      screenH = height;
      // Reserve a title for every category even on the smallest scaled Minecraft window.
      boolean compact = height < 330;
      columns = Math.max(2, Math.min(6, (width - 8) / 152));
      gap = compact ? 4 : modern ? Frost.GAP : 8;
      panelWidth = raven ? RavenSkin.WIDTH : Math.min(modern ? Frost.PANEL_WIDTH : 154, (width - 12 - (columns - 1) * gap) / columns);
      header = raven ? 16 : compact ? 19 : modern ? Frost.HEADER : 24;
      footer = modern && !compact ? Frost.FOOTER : 2;
      rowHeight = modern ? (compact ? 19 : Frost.ROW) : raven || compact ? 16 : 18;
      padding = raven ? 4 : modern ? Frost.SETTING_X : 11;
      toolbarY = compact ? 16 : Math.max(modern ? 19 : 0, Math.min(32, height / 22));
      if (!initialized && !raven) reset();
      initialized = true;
   }

   private void reset() {
      for (int i = 0; i < panels.size(); i++) {
         Panel panel = panels.get(i);
         panel.detached = false;
         panel.open = i < columns || (panel.category.category == Module.category.client && columns == 5 && screenH >= 360);
         panel.lastClick = 0;
         panel.resize = null;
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
      panel.usedRows = 0;
      panel.enabled = panel.content = 0;
      panel.wasAnimating = panel.animating;
      panel.animating = false;
      panel.expansions.keySet().retainAll(c.modules);
      long now = ui.frameTime();
      for (ModuleComponent module : c.modules) {
         if (!query.isEmpty() && !module.mod.getName().toLowerCase(Locale.ROOT).contains(query)) continue;
         if (module.mod.isEnabled()) panel.enabled++;
         if (!isOpen(panel) && panel.resize == null) continue;
         Row title = panel.add(module, null, rowHeight, rowHeight);
         UiTransition expansion = panel.expansions.get(module);
         if (expansion == null) continue;
         float fraction = expansion.fraction(now);
         if (!expansion.active() && fraction <= 0) {
            panel.expansions.remove(module);
            continue;
         }
         panel.animating |= fraction < 1;
         addSettings(ui, panel, module, fraction);
         if (modern) {
            title.expansion = fraction;
            panel.content += Math.round(Frost.BLOCK_END * fraction);
            title.blockHeight = panel.content - title.top;
         }
      }
      if (panel.usedRows < panel.rows.size()) panel.rows.subList(panel.usedRows, panel.rows.size()).clear();
      panel.shown = query.isEmpty() || !panel.rows.isEmpty();
      if (!panel.shown) {
         panel.headerHover.reset();
         panel.view = 0;
      }
      if (panel.rows.isEmpty() && !raven) panel.content = rowHeight;
   }

   private void addSettings(GuiStyle ui, Panel panel, ModuleComponent module, float fraction) {
      List<Component> settings = module.visibleSettings(ui, panelWidth - padding - (modern ? Frost.SETTING_RIGHT : padding), raven);
      int bindHeight = raven ? 12 : !module.mod.canBeEnabled() ? 0 : modern ? Frost.KEYBIND_ROW : 21;
      int total = bindHeight;
      for (Component setting : settings) {
         total += setting.revealedHeight;
         panel.animating |= setting.revealedHeight > 0 && setting.revealedHeight < setting.fullHeight;
      }
      int remaining = Math.round(total * fraction);
      for (Component setting : settings) {
         if (remaining <= 0) return;
         if (setting.revealedHeight == 0) continue;
         panel.add(module, setting, setting.fullHeight, Math.min(setting.revealedHeight, remaining));
         remaining -= setting.revealedHeight;
      }
      if (remaining > 0) panel.add(module, module.bind, bindHeight, remaining);
   }

   private boolean isOpen(Panel panel) {
      return !panel.compactHidden && (panel.open || !query.isEmpty());
   }

   private boolean floating(Panel panel) {
      return raven || (panel.detached && query.isEmpty());
   }

   private void placeFloating(Panel panel, long now) {
      int margin = Gui.limitToScreen.isToggled() ? 0 : panelWidth - 40;
      panel.x = Math.max(2 - margin, Math.min(panel.x, screenW - panelWidth - 3 + margin));
      int minY = raven ? 1 : toolbarY + (modern ? 17 : 16);
      panel.y = Math.max(minY, Math.min(panel.y, screenH - header - (isOpen(panel) ? rowHeight * 2 + 4 : 4)));
      int limit = Math.max(0, screenH - panel.y - header - footer - 2);
      int target = raven ? Math.min(panel.content, limit) : panel.fit(limit, modern);
      panel.setView(isOpen(panel) ? target : 0, now);
   }

   private void arrange(GuiStyle ui) {
      for (Panel p : panels) {
         measure(ui, p);
         if (floating(p)) placeFloating(p, ui.frameTime());
      }
      if (raven) return;
      int count = 0;
      for (Panel p : panels) if (p.shown) count++;
      if (count == 0) return;
      int cols = Math.min(columns, count);
      int left = (screenW - cols * (panelWidth + gap) + gap) / 2;
      int top = toolbarY + (modern ? Frost.TOOLBAR_HEIGHT / 2 : 12) + gap;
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
            // Allocate the final heights first. Interpolating that whole column prevents
            // a neighbour from snapping when the available space is redistributed.
            int target = 0;
            if (isOpen(p)) {
               int limit = Math.max(0, available / open--);
               target = p.fit(limit, modern);
               available -= target;
            }
            p.setView(target, ui.frameTime());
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
         for (Panel p : panels) {
            p.scroll.reset();
            p.resize = null;
         }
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
      boolean overHeader = ui.over(p.x, p.y, panelWidth, header);
      float hover = p.headerHover.update(overHeader, ui.frameTime());
      if (raven) {
         RavenSkin.panel(p.category, p.x, p.y, header + p.view + 1, overHeader);
      } else if (modern) {
         float expansion = isOpen(p) ? 1 : 0;
         if (p.resize != null) {
            float t = p.resize.fraction(ui.frameTime());
            expansion = p.previousView == 0 ? t : isOpen(p) ? 1 : 1 - t;
         }
         ui.modern.panel(p.category, p.x, p.y, panelWidth, header, panelHeight(p), hover, expansion);
      } else {
         ui.accent = DropdownSkin.accent(p.category.category.ordinal());
         DropdownSkin.panel(ui, p.category, p.x, p.y, panelWidth, header, panelHeight(p), isOpen(p), hover, p.enabled);
      }
      if (p.view <= 0) return;
      int top = p.y + header;
      p.offset = p.scroll.update(p.content, p.view);
      if (p.reveal >= 0 && p.resize == null) {
         int target = Math.min(p.reveal, p.reveal + rowHeight * 4 - p.view);
         p.scroll.reveal(target);
         if (!p.animating) p.reveal = -1;
      }
      clip(p.x, top, panelWidth, p.view);
      if (p.rows.isEmpty()) ui.label("No modules", p.x + 11, top + rowHeight / 2, panelWidth - 22, MUTED);
      for (Row row : p.rows) {
         int y = top + row.top - p.offset;
         if (y >= top + p.view) break;
         // Use the whole animated block, including when its title has scrolled out of view.
         if (row.blockHeight > 0 && y + row.blockHeight > top) {
            ui.modern.moduleContainer(p.x, y, panelWidth, row.blockHeight, row.expansion);
         }
         if (y + row.visible <= top) continue;
         if (row.setting == null) {
            boolean over = isOpen(p) && ui.over(p.x, y, panelWidth, rowHeight) && ui.mouseY >= top && ui.mouseY < top + p.view;
            float level = row.module.hover(ui, over);
            if (raven) RavenSkin.module(row.module.mod, p.x, y, level);
            else if (modern) ui.modern.module(ui, row.module.mod, p.x, y, panelWidth, rowHeight, row.expansion, level,
               row.module.press(ui, row.module == pressed && over));
            else DropdownSkin.module(ui, row.module.mod, p.x, y, panelWidth, rowHeight, p.expanded(row.module), level);
         } else {
            Component setting = row.setting;
            // Keep the row at full size. Only its visible slice moves the following modules.
            if (row.visible < row.height) clip(p.x, top, panelWidth, Math.min(p.view, y + row.visible - top));
            setting.layout(ui, p.x + padding, y, p.x + panelWidth - (modern ? Frost.SETTING_RIGHT : padding), row.height);
            if (raven) RavenSkin.setting(ui, row.module.mod, setting);
            else {
               if (!modern) {
                  DropdownSkin.settingBackground(ui, p.x, y, panelWidth, row.height);
                  if (setting.group != null) rect(p.x + padding, y, 1, row.height, TRACK);
               }
               setting.render(ui);
            }
            if (row.visible < row.height) clip(p.x, top, panelWidth, p.view);
         }
      }
      endClip();
      if (modern && p.view >= 14) {
         boolean show = ui.over(p.x, p.y, panelWidth, panelHeight(p)) || p.scroll.moving(ui.frameTime());
         float opacity = p.scrollbar.update(show, ui.frameTime());
         p.scroll.draw(p.x + panelWidth - 3, top, p.view, Frost.alpha(Frost.PRIMARY, 0.04f + 0.35f * opacity), Frost.SCROLL_WIDTH);
      } else if (!raven && p.view >= 14) p.scroll.draw(p.x + panelWidth - 4, top, p.view);
   }

   Component click(int mx, int my, int button, GuiTextField search) {
      if (!raven && Math.abs(my - toolbarY) <= (modern ? Frost.TOOLBAR_HEIGHT / 2 : 11)) {
         int half = modern ? Frost.SEARCH_WIDTH / 2 : 72;
         int resetX = screenW / 2 + half + (modern ? 0 : 4);
         if (mx >= screenW / 2 - half && mx < screenW / 2 + half) {
            if (button == 1) search.setText("");
            else {
               search.mouseClicked(mx, my, button);
               search.setFocused(true);
            }
         } else if (button == 0 && mx >= resetX && mx < resetX + (modern ? Frost.SIDE_WIDTH : 77)) {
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
      if (!isOpen(p) || localY >= p.view) return null;
      for (Row row : p.rows) {
         int y = localY + p.offset - row.top;
         if (y < 0 || y >= row.visible) continue;
         if (row.setting != null) return p.expanded(row.module) && row.visible == row.height ? row.setting : null;
         ModuleComponent module = row.module;
         if (modern && button <= 1) {
            pressed = module;
            pressedButton = button;
         }
         boolean chevron = !raven && mx >= p.x + panelWidth - (modern ? Frost.MODULE_X + Frost.CHEVRON_WIDTH / 2 : 23);
         if (button == 1 || (button == 0 && (!module.mod.canBeEnabled() || chevron))) {
            UiTransition expansion = p.expansions.computeIfAbsent(module, key -> UiTransition.reveal());
            expansion.update(!expansion.active(), p.lastClick);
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
      p.animateView(p.lastClick);
      if (!floating(p)) {
         for (Panel other : panels) {
            if (other != p && !floating(other) && other.x == p.x) other.animateView(p.lastClick);
         }
      }
   }

   void releaseButton(int button) {
      if (pressedButton == button) pressed = null;
      if (button == 0) release(true);
   }

   void release(boolean click) {
      if (!click) pressed = null;
      if (click && !raven && drag != null && !moved) toggle(drag);
      drag = null;
   }

   void scroll(int mx, int my, int delta) {
      Panel p = at(mx, my);
      if (p != null && isOpen(p) && p.view > 0) {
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
