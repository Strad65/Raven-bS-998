package keystrokesmod.clickgui;

import com.google.gson.JsonObject;
import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import keystrokesmod.Raven;
import keystrokesmod.clickgui.components.Component;
import keystrokesmod.clickgui.components.impl.BindComponent;
import keystrokesmod.clickgui.components.impl.CategoryComponent;
import keystrokesmod.clickgui.components.impl.ModuleComponent;
import keystrokesmod.clickgui.components.impl.SelectorComponent;
import keystrokesmod.clickgui.components.impl.SliderComponent;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.impl.client.CommandLine;
import keystrokesmod.module.impl.client.Gui;
import keystrokesmod.module.impl.render.ClickGUI;
import keystrokesmod.utility.Commands;
import keystrokesmod.utility.Timer;
import keystrokesmod.utility.shader.BlurUtils;
import keystrokesmod.utility.shader.RoundedUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import static keystrokesmod.clickgui.GuiStyle.*;
import static keystrokesmod.clickgui.WindowLayout.ROW;

public class ClickGui extends GuiScreen {
   public static final List<CategoryComponent> categories = new ArrayList<>();
   private final WindowLayout window = new WindowLayout();
   private final WindowLayout.Scroll modulesScroll = new WindowLayout.Scroll();
   private final WindowLayout.Scroll settingsScroll = new WindowLayout.Scroll();
   private final List<ModuleComponent> results = new ArrayList<>();
   private final PanelLayout ravenPanels, dropdownPanels, modernPanels;
   private final ModernSkin modernSkin = new ModernSkin();
   private final ChoiceMenu menu = new ChoiceMenu();
   private PanelLayout activePanels;
   private final Timer opening = new Timer(240);
   private CategoryComponent category;
   private ModuleComponent selected;
   private UiTransition workspaceReveal;
   private final UiTransition workspaceSwitch = new UiTransition(155, 155);
   private int settingsBottom;
   private SliderComponent slider;
   private BindComponent binding;
   private GuiStyle ui;
   private GuiTextField search, commandLineInput;
   private GuiButtonExt commandLineSend;
   private int originalScale = -1, scale, commandWidth, listOffset;
   private int dragX, dragY;
   private boolean dragging;

   public ClickGui() {
      categories.clear();
      for (Module.category id : Module.category.values()) categories.add(new CategoryComponent(id));
      category = categories.get(0);
      ravenPanels = new PanelLayout(ClickGUI.RAVEN, categories);
      dropdownPanels = new PanelLayout(ClickGUI.DROPDOWN, categories);
      modernPanels = new PanelLayout(ClickGUI.MODERN, categories);
   }

   public void initMain() {
      opening.start();
   }

   @Override
   public void setWorldAndResolution(Minecraft mc, int w, int h) {
      if (originalScale < 0) originalScale = mc.gameSettings.guiScale;
      mc.gameSettings.guiScale = (int)Gui.guiScale.getInput() + 1;
      ScaledResolution sr = new ScaledResolution(mc);
      scale = sr.getScaleFactor();
      super.setWorldAndResolution(mc, sr.getScaledWidth(), sr.getScaledHeight());
   }

   @Override
   public void initGui() {
      window.place(width, height, categories.size(), true);
      ui = new GuiStyle(fontRendererObj);
      ravenPanels.resize(width, height);
      dropdownPanels.resize(width, height);
      modernPanels.resize(width, height);
      updateStyle(true);
      commandLineSend = new GuiButtonExt(2, 22, height - 70, 150, 20, "Send") {
         @Override
         public void drawButton(Minecraft client, int mx, int my) {
            if (ui.isModern()) {
               if (visible) modernSkin.commandButton(ui, xPosition, yPosition, width, height, mx, my);
            } else {
               super.drawButton(client, mx, my);
            }
         }
      };
      commandLineSend.visible = CommandLine.opened;
      buttonList.add(commandLineSend);
   }

   private void updateStyle(boolean resize) {
      int style = ClickGUI.style.getInputAsInt();
      PanelLayout next;
      switch (style) {
         case ClickGUI.RAVEN: next = ravenPanels; break;
         case ClickGUI.DROPDOWN: next = dropdownPanels; break;
         case ClickGUI.MODERN: next = modernPanels; break;
         default: next = null;
      }
      if (next == activePanels && !resize) return;
      String query = search != null && next == activePanels ? search.getText() : "";
      if (activePanels != null) activePanels.release(false);
      cancelBind();
      slider = null;
      dragging = false;
      workspaceReveal = null;
      menu.close();
      ui.beginFrame(0);
      activePanels = next;
      ui.pixel = next == dropdownPanels;
      ui.modern = next == modernPanels ? modernSkin : null;
      if (ui.modern != null) modernSkin.prepare(scale);
      ui.accent = ui.modern != null ? Frost.MINT : ACCENT;
      int searchWidth = next != null ? DropdownSkin.SEARCH_WIDTH : window.panelX - window.listX - 55;
      search = ui.modern != null ? ui.modern.newTextField(fontRendererObj, 0, Frost.SEARCH_WIDTH - 18)
         : new GuiTextField(0, fontRendererObj, 0, 0, searchWidth, 10);
      search.setEnableBackgroundDrawing(false);
      search.setMaxStringLength(64);
      search.setTextColor(TEXT);
      search.setText(query);

      String command = commandLineInput == null ? "" : commandLineInput.getText();
      commandLineInput = ui.isModern() ? modernSkin.newTextField(fontRendererObj, 1, 134)
         : new GuiTextField(1, fontRendererObj, 22, height - 100, 150, 20);
      commandLineInput.setEnableBackgroundDrawing(!ui.isModern());
      commandLineInput.setMaxStringLength(256);
      commandLineInput.setText(command);
   }

   public JsonObject saveDropdown() {
      return dropdownPanels.save();
   }

   public void restoreDropdown(JsonObject layout) {
      dropdownPanels.restore(layout);
   }

   public JsonObject saveModern() {
      return modernPanels.save();
   }

   public void restoreModern(JsonObject layout) {
      modernPanels.restore(layout);
   }

   public int getOffsetX() {
      return window.offsetX;
   }

   public int getOffsetY() {
      return window.offsetY;
   }

   public void restorePosition(int offsetX, int offsetY) {
      window.offsetX = offsetX;
      window.offsetY = offsetY;
      if (originalScale >= 0) window.place(width, height, categories.size(), true);
   }

   @Override
   public void updateScreen() {
      search.updateCursorCounter();
      commandLineInput.updateCursorCounter();
   }

   private void drawBackdrop(int mx, int my) {
      float progress = opening.getValueFloat(0, 1, 2);
      double blur = Gui.backgroundBlur.getInput();
      if (activePanels != modernPanels && blur > 0) {
         BlurUtils.prepareBlur();
         RoundedUtils.drawRound(0, 0, width, height, 0, true, Color.BLACK);
         BlurUtils.blurEnd(2, progress * (float)(3 * (blur + 35) / 100));
      }
      if (Gui.darkBackground.isToggled()) {
         if (activePanels == modernPanels) drawRect(0, 0, width, height, Frost.alpha(Frost.DIM, progress));
         else if (activePanels == ravenPanels) drawRect(0, 0, width, height, (int)(178 * progress) << 24);
         else drawGradientRect(0, 0, width, height, ((int)(136 * progress) << 24) | 0x080A19, ((int)(185 * progress) << 24) | 0x080916);
      }
      if (!Gui.removePlayerModel.isToggled() && mc.thePlayer != null) {
         int px = width - 25 + Math.round(40 * (1 - progress));
         GuiInventory.drawEntityOnScreen(px, height - 10, activePanels == ravenPanels ? 40 : 36, px - mx, height - 50 - my, mc.thePlayer);
      }
   }

   private void refreshResults() {
      results.clear();
      String query = search.getText().trim().toLowerCase(Locale.ROOT);
      if (query.isEmpty()) {
         results.addAll(category.modules);
      } else {
         for (CategoryComponent c : categories) {
            for (ModuleComponent module : c.modules) {
               if (module.mod.getName().toLowerCase(Locale.ROOT).contains(query)) results.add(module);
            }
         }
      }
      if (selected == null || !results.contains(selected)) select(results.isEmpty() ? null : results.get(0));
   }

   private void select(ModuleComponent module) {
      if (selected == module) return;
      cancelBind();
      slider = null;
      settingsScroll.reset();
      workspaceReveal = null;
      selected = module;
      workspaceSwitch.snap(selected != null && selected.mod.isEnabled());
   }

   private void showCategory(CategoryComponent next) {
      category = next;
      search.setText("");
      modulesScroll.reset();
      select(null);
      refreshResults();
   }

   @Override
   public void drawScreen(int mx, int my, float ticks) {
      updateStyle(false);
      ui.beginFrame(System.nanoTime());
      drawBackdrop(mx, my);
      if (dragging) {
         window.offsetX = mx - dragX;
         window.offsetY = my - dragY;
         window.place(width, height, categories.size(), Gui.limitToScreen.isToggled());
      }
      ui.mouseX = mx < commandWidth || menu.open() ? -10000 : mx;
      ui.mouseY = my;
      if (slider != null && slider.setting.visible) slider.drag(mx, activePanels == ravenPanels);
      // The player preview writes depth even where the window overlaps it.
      GlStateManager.disableDepth();
      GlStateManager.alphaFunc(GL11.GL_GREATER, 0);
      if (activePanels != null) {
         activePanels.draw(ui, search, System.currentTimeMillis() - opening.last, mx, my);
      } else {
         refreshResults();
         drawFrame();
         drawCategories();
         drawModules();
         drawPanel();
      }
      if (menu.open()) {
         ui.mouseX = mx < commandWidth ? -10000 : mx;
         menu.draw(ui);
      }
      ui.tooltip(width, height);
      drawCommandLine(mx, my, ticks);
      GlStateManager.enableDepth();
      GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
      GlStateManager.color(1, 1, 1, 1);
   }

   private void drawFrame() {
      int x = window.x, y = window.y, w = window.width, h = window.height;
      box(x - 4, y, w + 8, h + 9, 13, 0x3000000A);
      box(x - 2, y, w + 4, h + 5, 11, 0x4A00000A);
      int left = 0xFF665F91, right = 0xFF373E5B;
      if (Gui.rainBowOutlines.isToggled()) {
         float hue = System.currentTimeMillis() % 24000 / 24000f;
         left = Color.HSBtoRGB(hue, 0.45f, 0.72f);
         right = Color.HSBtoRGB(hue + 0.21f, 0.44f, 0.54f);
      }
      RoundedUtils.drawGradientRound(x - 1, y - 1, w + 2, h + 2, 10, right, left, left, right);
      box(x, y, w, h, 9, 0xFF1B1E2E);
      box(x, y, window.listX - x + 10, h, 9, 0xFF121523);
      drawRect(window.listX, y, window.panelX, y + h, 0xFF171A28);
      drawRect(window.listX, y, window.listX + 1, y + h, LINE);
      drawRect(window.panelX, y, window.panelX + 1, y + h, LINE);
      drawRect(x, window.top - 1, x + w, window.top, LINE);
      drawRect(x, window.bottom, x + w, window.bottom + 1, LINE);
   }

   private void drawCategories() {
      int x = window.x, w = window.listX - x, cy = (window.y + window.top) / 2;
      if (Gui.removeWatermark.isToggled()) {
         ui.label("Categories", x + 11, cy, w - 14, TEXT);
      } else {
         icon(-1, x + 10, cy, -1);
         ui.label(w > 92 ? "§lRaven §rbS" : "§lRaven", x + 40, cy, w - 43, TEXT);
      }
      int step = window.categoryStep;
      int first = categoryTop();
      for (int i = 0; i < categories.size(); i++) {
         CategoryComponent c = categories.get(i);
         int y = first + i * step;
         boolean active = c == category && search.getText().trim().isEmpty();
         boolean hover = ui.over(x + 5, y, w - 10, step);
         if (active || hover) box(x + 5, y + 1, w - 10, step - 2, 5, active ? ACTIVE : HOVER);
         if (active) box(x + 5, y + step / 2 - 5, 2, 10, 1, ACCENT);
         icon(c.category.ordinal(), x + 12, y + step / 2, active ? ACCENT : hover ? TEXT : MUTED);
         ui.label(c.name, x + 30, y + step / 2, w - 34, active ? ACCENT : hover ? TEXT : LABEL);
      }
      int footer = (window.bottom + window.y + window.height) / 2;
      box(x + 14, footer - 3, 6, 6, 3, Raven.currentProfile == null ? MUTED : MINT);
      ui.label(Raven.currentProfile == null ? "No profile" : Raven.currentProfile.getName(), x + 27, footer, w - 35,
         ui.over(x, window.bottom, w, window.y + window.height - window.bottom) ? TEXT : MUTED);
   }

   private int categoryTop() {
      return (window.top + window.bottom - window.categoryStep * categories.size()) / 2;
   }

   private void drawModules() {
      int x = window.listX, w = window.panelX - x, cy = (window.y + window.top) / 2;
      String title = search.getText().trim().isEmpty() ? category.name : "Results";
      String count = String.valueOf(results.size());
      int badge = ui.width(count) + 12;
      boolean showCount = ui.width("§l" + title) <= w - badge - 24;
      ui.label("§l" + title, x + 12, cy, w - (showCount ? badge + 24 : 16), TEXT);
      if (showCount) {
         box(window.panelX - badge - 10, cy - 8, badge, 16, 5, HOVER);
         ui.label(count, window.panelX - badge - 4, cy, badge, MUTED);
      }

      int sy = window.top + 6;
      box(x + 8, sy, w - 16, 21, 5, search.isFocused() ? PURPLE : LINE);
      box(x + 9, sy + 1, w - 18, 19, 4, 0xFF101320);
      icon(SEARCH, x + 14, sy + 10, search.isFocused() ? ACCENT : MUTED);
      search.xPosition = x + 31;
      search.yPosition = sy + 6;
      if (search.getText().isEmpty() && !search.isFocused()) {
         ui.label(w > 130 ? "Search modules" : "Search", x + 31, sy + 10, w - 42, MUTED);
      } else {
         search.drawTextBox();
         if (!search.getText().isEmpty()) icon(CLOSE, window.panelX - 24, sy + 10, MUTED);
      }

      int top = window.listTop, h = window.bottom - top;
      listOffset = modulesScroll.update(results.size() * ROW + 4, h);
      clip(x, top, w, h);
      for (int i = 0; i < results.size(); i++) {
         int y = top + i * ROW - listOffset;
         if (y + ROW <= top || y >= window.bottom) continue;
         ModuleComponent module = results.get(i);
         boolean over = ui.mouseY >= top && ui.mouseY < window.bottom && ui.over(x + 6, y, w - 13, ROW);
         module.drawRow(ui, x + 6, y + 10, w - 13, selected == module, over);
      }
      if (results.isEmpty()) ui.label("No matches", x + 13, top + 14, w - 20, MUTED);
      endClip();
      modulesScroll.draw(window.panelX - 4, top, h - 4);
      String hint = w >= 140 ? "LMB Toggle   RMB Edit" : "RMB Edit";
      ui.label(hint, x + (w - ui.width(hint)) / 2, (window.bottom + window.y + window.height) / 2, w - 8, MUTED);
   }

   private void drawPanel() {
      int x = window.panelX, right = window.right, cy = (window.y + window.top) / 2;
      int pad = right - x > 180 ? 15 : 10;
      boolean closeHover = ui.over(right - 25, cy - 10, 20, 20);
      if (closeHover) box(right - 25, cy - 10, 20, 20, 5, HOVER);
      icon(CLOSE, right - 21, cy, closeHover ? TEXT : MUTED);
      if (selected == null) {
         ui.label("Settings", x + pad, cy, right - x - 42, LABEL);
         ui.label("Select a module", x + pad, window.top + 20, right - x - 2 * pad, MUTED);
         return;
      }
      Module mod = selected.mod;
      int titleWidth = right - x - pad - (mod.canBeEnabled() ? 56 : 30);
      String title = "§l" + mod.getName();
      ui.label(ui.width(title) <= titleWidth ? title : mod.getName(), x + pad, cy, titleWidth, TEXT);
      if (mod.canBeEnabled()) {
         float progress = workspaceSwitch.update(mod.isEnabled(), ui.frameTime());
         ui.toggle(right - 32, cy, progress, ui.over(right - 55, cy - 10, 26, 20) ? 1 : 0);
      }
      int top = window.top + 3, bottom = window.bottom - 3;
      int h = bottom - top;
      int content = selected.measureSettings(ui, right - x - 2 * pad);
      int offset = settingsScroll.update(content, h);
      settingsBottom = bottom;
      if (workspaceReveal != null) {
         float fraction = workspaceReveal.fraction(ui.frameTime());
         if (fraction >= 1) workspaceReveal = null;
         else settingsBottom = top + Math.round(fraction * Math.min(h, Math.max(32, content)));
      }
      selected.drawSettings(ui, x + pad, right - pad, top, settingsBottom, offset);
      if (workspaceReveal == null) settingsScroll.draw(right - 5, top, h);
      selected.bind.layout(ui, x + pad, window.bottom, right - pad, window.y + window.height - window.bottom);
      selected.bind.render(ui);
   }

   @Override
   public void mouseClicked(int mx, int my, int button) throws IOException {
      if (menu.open()) {
         if (mx < commandWidth) menu.close();
         else menu.click(mx, my, button);
         return;
      }
      if (binding != null && button > 1) {
         binding.bind(button + 1000);
         binding = null;
         return;
      }
      boolean cancelOnly = binding != null && binding.contains(mx, my) && button == 0;
      cancelBind();
      if (cancelOnly) return;
      search.setFocused(false);
      commandLineInput.setFocused(false);
      if (CommandLine.opened && mx < commandWidth) {
         if (button == 0 && contains(mx, my, commandWidth - 24, 4, 20, 20)) {
            ModuleManager.commandLine.disable();
            return;
         }
         commandLineInput.mouseClicked(mx, my, button);
         if (ui.isModern() && contains(mx, my, commandWidth - 178, height - 100, 150, 20)) {
            commandLineInput.setFocused(true);
         }
         super.mouseClicked(mx, my, button);
         return;
      }
      if (activePanels != null) {
         clickSetting(activePanels.click(mx, my, button, search), mx, my, button);
         return;
      }
      if (mx < window.x || mx >= window.right || my < window.y || my >= window.y + window.height) return;
      if (my < window.top) {
         if (button != 0) return;
         int cy = (window.y + window.top) / 2;
         if (contains(mx, my, window.right - 25, cy - 10, 20, 20)) {
            mc.displayGuiScreen(null);
         } else if (contains(mx, my, window.right - 55, cy - 10, 26, 20) && selected != null && selected.mod.canBeEnabled()) {
            selected.mod.toggle();
         } else {
            dragging = true;
            dragX = mx - window.offsetX;
            dragY = my - window.offsetY;
         }
      } else if (mx < window.listX) {
         if (my >= window.bottom) {
            showCategory(categories.get(Module.category.profiles.ordinal()));
         } else if (my >= categoryTop()) {
            int i = (my - categoryTop()) / window.categoryStep;
            if (i < categories.size()) showCategory(categories.get(i));
         }
      } else if (mx < window.panelX) {
         if (my < window.listTop) {
            if (!contains(mx, my, window.listX + 8, window.top + 6, window.panelX - window.listX - 16, 21)) return;
            if (button == 1 || (!search.getText().isEmpty() && mx >= window.panelX - 25)) {
               search.setText("");
               modulesScroll.reset();
            } else {
               search.mouseClicked(mx, my, button);
               search.setFocused(true);
            }
         } else if (my < window.bottom && button <= 1 && mx >= window.listX + 6 && mx < window.panelX - 7) {
            int i = (my - window.listTop + listOffset) / ROW;
            if (i >= results.size()) return;
            select(results.get(i));
            if (button == 1 && workspaceReveal == null) {
               workspaceReveal = UiTransition.reveal();
               workspaceReveal.update(true, System.nanoTime());
            }
            if (button == 0 && selected.mod.canBeEnabled()) selected.mod.toggle();
         }
      } else if (selected != null) {
         if (my < window.top + 3 || (my >= settingsBottom && my < window.bottom)) return;
         Component row = my < window.bottom ? selected.hit(mx, my) : selected.bind;
         clickSetting(row, mx, my, button);
      }
   }

   private void clickSetting(Component row, int mx, int my, int button) {
      if (row == null || !row.contains(mx, my)) return;
      if (ui.isModern() && row instanceof SelectorComponent) {
         SelectorComponent choice = (SelectorComponent)row;
         if (choice.activate(mx, my, button)) menu.show(ui, choice, width, height);
      } else if (row instanceof SliderComponent && button == 0) {
         slider = (SliderComponent)row;
         slider.drag(mx, activePanels == ravenPanels);
      } else {
         row.click(mx, button);
         if (row instanceof BindComponent && ((BindComponent)row).binding) binding = (BindComponent)row;
      }
   }

   @Override
   public void mouseReleased(int mx, int my, int button) {
      if (activePanels != null) activePanels.releaseButton(button);
      if (button == 0) {
         dragging = false;
         slider = null;
      }
      super.mouseReleased(mx, my, button);
   }

   @Override
   public void handleMouseInput() throws IOException {
      super.handleMouseInput();
      int wheel = Mouse.getEventDWheel();
      if (wheel == 0) return;
      if (menu.open()) {
         menu.scroll(wheel);
         return;
      }
      if (binding != null) {
         binding.bind(wheel > 0 ? 1069 : 1070);
         binding = null;
         return;
      }
      int mx = Mouse.getEventX() * width / mc.displayWidth;
      int my = height - Mouse.getEventY() * height / mc.displayHeight - 1;
      if (mx < commandWidth || slider != null) return;
      int delta = -Integer.signum(wheel) * (int)Gui.scrollSpeed.getInput();
      if (activePanels != null) {
         activePanels.scroll(mx, my, delta);
         return;
      }
      if (my < window.top || my >= window.bottom) return;
      if (mx >= window.panelX && mx < window.right) settingsScroll.scroll(delta);
      else if (mx >= window.listX && mx < window.panelX) modulesScroll.scroll(delta);
   }

   private void cancelBind() {
      if (binding != null) binding.binding = false;
      binding = null;
   }

   @Override
   public void keyTyped(char ch, int key) {
      if (menu.open()) {
         if (key == Keyboard.KEY_ESCAPE) menu.close();
         return;
      }
      if (binding != null) {
         binding.bind(key);
         binding = null;
      } else if (key == Keyboard.KEY_ESCAPE) {
         if (search.isFocused() || !search.getText().isEmpty()) {
            search.setText("");
            search.setFocused(false);
            modulesScroll.reset();
         } else {
            mc.displayGuiScreen(null);
         }
      } else if (CommandLine.opened && commandLineInput.isFocused()) {
         if (key == Keyboard.KEY_RETURN) sendCommand();
         else commandLineInput.textboxKeyTyped(ch, key);
      } else if (activePanels != ravenPanels && key == Keyboard.KEY_F && isCtrlKeyDown()) {
         search.setFocused(true);
         search.setCursorPositionEnd();
         search.setSelectionPos(0);
      } else if (search.isFocused()) {
         if (key == Keyboard.KEY_RETURN) search.setFocused(false);
         else if (search.textboxKeyTyped(ch, key)) modulesScroll.reset();
      }
   }

   private void drawCommandLine(int mx, int my, float ticks) {
      commandWidth = 0;
      if (!CommandLine.opened) {
         CommandLine.closed = false;
         return;
      }
      int progress = CommandLine.animate.isToggled() ? CommandLine.animation.getValueInt(0, 200, 2) : 200;
      commandWidth = CommandLine.closed ? 200 - progress : progress;
      if (CommandLine.closed && commandWidth == 0) {
         CommandLine.closed = CommandLine.opened = commandLineSend.visible = false;
         return;
      }
      commandLineSend.visible = true;
      commandLineSend.xPosition = commandWidth - 178;
      if (ui.isModern()) {
         modernSkin.commandPanel(commandWidth, height, commandLineInput, mx, my);
      } else {
         drawRect(0, 0, commandWidth, height, 0xFB121523);
         drawRect(commandWidth - 1, 0, commandWidth, height, TRACK);
         commandLineInput.xPosition = commandLineSend.xPosition;
      }
      Commands.rc(fontRendererObj, height, commandWidth, scale);
      if (!ui.isModern()) {
         box(commandWidth - 24, 4, 20, 20, 4, HOVER);
         icon(CLOSE, commandWidth - 20, 14, TEXT);
      }
      commandLineInput.drawTextBox();
      super.drawScreen(mx, my, ticks);
   }

   private void sendCommand() {
      if (!commandLineInput.getText().isEmpty()) {
         Commands.rCMD(commandLineInput.getText());
         commandLineInput.setText("");
      }
   }

   @Override
   public void actionPerformed(GuiButton button) {
      if (button == commandLineSend) sendCommand();
   }

   @Override
   public void onGuiClosed() {
      menu.close();
      if (activePanels != null) activePanels.release(false);
      cancelBind();
      dragging = false;
      slider = null;
      if (!search.getText().isEmpty()) modulesScroll.reset();
      search.setText("");
      search.setFocused(false);
      mc.gameSettings.guiScale = originalScale;
      originalScale = -1;
   }

   @Override
   public boolean doesGuiPauseGame() {
      return false;
   }
}
