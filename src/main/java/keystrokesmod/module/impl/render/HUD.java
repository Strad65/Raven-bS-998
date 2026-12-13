package keystrokesmod.module.impl.render;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.shader.HudBlur;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.common.gameevent.TickEvent.RenderTickEvent;
import org.lwjgl.opengl.GL11;

public class HUD extends Module {
   private static final float TRANSITION_NANOS = 220_000_000.0F;
   private static final float SLIDE_DISTANCE = 16.0F;
   private static final double BACKGROUND_HORIZONTAL_PADDING = 2.0;
   private static final double BACKGROUND_BORDER_PIXELS = 3.0;
   private static final int BACKGROUND_BORDER_ALPHA = 32;
   public static SliderSetting theme;
   private static SliderSetting outline;
   public static ButtonSetting alphabeticalSort;
   private static SliderSetting backgroundAlpha;
   private static SliderSetting gap;
   private static ButtonSetting alignRight;
   private static ButtonSetting lowercase;
   private static ButtonSetting removeCloset;
   private static ButtonSetting removeRender;
   private static ButtonSetting removeScripts;
   public static ButtonSetting showInfo;
   public static int posX = 5;
   public static int posY = 70;
   private boolean isAlphabeticalSort;
   private boolean canShowInfo;
   private String[] outlineModes = new String[]{"None", "Full", "Side"};
   private final ButtonSetting transitionAnimation;
   private final ButtonSetting backgroundBlur;
   private final SliderSetting blurRadius;
   private final HudBlur blur = new HudBlur();
   private final Map<Module, HudRow> rowsByModule = new IdentityHashMap<>();
   private List<HudRow> rows = new ArrayList<>();
   private long lastRenderNanos;
   private float hudProgress;

   public HUD() {
      super("HUD", Module.category.render);
      // Keep receiving render ticks while the HUD finishes fading out.
      this.alwaysOn = true;
      this.registerSetting(new DescriptionSetting("Right click bind to hide modules."));
      this.registerSetting(theme = new SliderSetting("Theme", 0, Theme.themes));
      this.registerSetting(outline = new SliderSetting("Outline", 0, this.outlineModes));
      this.registerSetting(new ButtonSetting("Edit position", () -> mc.displayGuiScreen(new HUD.EditScreen(this))));
      this.registerSetting(alignRight = new ButtonSetting("Align right", false));
      this.registerSetting(alphabeticalSort = new ButtonSetting("Alphabetical sort", false));
      this.registerSetting(this.transitionAnimation = new ButtonSetting("Transition animation", true));
      this.registerSetting(backgroundAlpha = new SliderSetting("Background alpha", 50.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.backgroundBlur = new ButtonSetting("Blur", false) {
         @Override
         public void loadProfile(JsonObject data) {
            if (!data.has(this.getName()) && data.has("Gaussian blur") && data.get("Gaussian blur").isJsonPrimitive()) {
               this.setEnabled(data.getAsJsonPrimitive("Gaussian blur").getAsBoolean());
            } else {
               super.loadProfile(data);
            }
         }
      });
      this.registerSetting(this.blurRadius = new SliderSetting("Blur radius", 1.0, 0.5, 4.0, 0.1));
      this.registerSetting(gap = new SliderSetting("Gap", 2.0, 0.0, 10.0, 0.5));
      this.registerSetting(lowercase = new ButtonSetting("Lowercase", false));
      this.registerSetting(removeCloset = new ButtonSetting("Remove closet modules", false));
      this.registerSetting(removeRender = new ButtonSetting("Remove render modules", false));
      this.registerSetting(removeScripts = new ButtonSetting("Remove scripts", false));
      this.registerSetting(showInfo = new ButtonSetting("Show module info", true));
   }

   @Override
   public void onEnable() {
      ModuleManager.sort();
   }

   @Override
   public void guiButtonToggled(ButtonSetting b) {
      if (b == alphabeticalSort || b == showInfo) {
         ModuleManager.sort();
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent ev) {
      if (ev.phase != Phase.END) {
         return;
      }

      if (!Utils.nullCheck()) {
         this.hudProgress = 0.0F;
         this.lastRenderNanos = 0L;
         this.rows.clear();
         this.rowsByModule.clear();
         return;
      }

      if (mc.currentScreen != null || mc.gameSettings.showDebugInfo) {
         // Resume from the last visible frame when returning to the game.
         this.lastRenderNanos = 0L;
         return;
      }

      long now = System.nanoTime();
      boolean animate = this.transitionAnimation.isToggled();
      float step = this.lastRenderNanos == 0L ? 0.0F : (now - this.lastRenderNanos) / TRANSITION_NANOS;
      if (!animate) {
         step = 1.0F;
      }
      this.lastRenderNanos = now;
      boolean enabled = this.isEnabled();
      boolean starting = this.hudProgress == 0.0F;
      this.hudProgress = advance(this.hudProgress, enabled, step);
      if (!enabled && this.hudProgress == 0.0F) {
         this.rows.clear();
         this.rowsByModule.clear();
         return;
      }

      try {
         if (enabled) {
            this.updateModuleOrder();
            this.updateRows(step, starting || !animate);
         }

         float opacity = ease(this.hudProgress);
         List<RowLayout> layout = this.layoutRows(this.rows, posX, posY, opacity);
         this.drawRows(layout, opacity, false);
      } catch (Exception e) {
         Utils.sendMessage("&cAn error occurred rendering HUD. check your logs");
         e.printStackTrace();
      }
   }

   private void updateModuleOrder() {
      for (Module module : ModuleManager.organizedModules) {
         module.getInfoUpdate();
         if (Module.sort) {
            break;
         }
      }

      if (Module.sort || this.isAlphabeticalSort != alphabeticalSort.isToggled() || this.canShowInfo != showInfo.isToggled()) {
         ModuleManager.sort();
         Module.sort = false;
         this.isAlphabeticalSort = alphabeticalSort.isToggled();
         this.canShowInfo = showInfo.isToggled();
      }
   }

   private boolean canDisplay(Module module) {
      return module != this
         && !module.isHidden()
         && module != ModuleManager.commandLine
         && (!removeRender.isToggled() || module.moduleCategory() != Module.category.render)
         && (!removeScripts.isToggled() || module.moduleCategory() != Module.category.scripts)
         && (!removeCloset.isToggled() || !module.closetModule);
   }

   private void updateRows(float step, boolean showNewRowsImmediately) {
      List<HudRow> nextRows = new ArrayList<>(this.rows.size());
      for (Module module : ModuleManager.organizedModules) {
         if (!module.isEnabled() || !this.canDisplay(module)) {
            continue;
         }

         HudRow row = this.rowsByModule.get(module);
         if (row == null) {
            row = new HudRow(module, showNewRowsImmediately ? 1.0F : 0.0F);
            this.rowsByModule.put(module, row);
         } else {
            row.progress = advance(row.progress, true, step);
         }

         row.label = getLabel(module);
         nextRows.add(row);
      }

      int removedRows = 0;
      for (int index = 0; index < this.rows.size(); index++) {
         HudRow row = this.rows.get(index);
         if (this.canDisplay(row.module)) {
            if (row.module.isEnabled()) {
               continue;
            }

            row.progress = advance(row.progress, false, step);
            if (row.progress > 0.0F) {
               // The module has left organizedModules. Keep its previous slot while it fades.
               nextRows.add(Math.min(index - removedRows, nextRows.size()), row);
               continue;
            }
         }

         this.rowsByModule.remove(row.module);
         removedRows++;
      }

      this.rows = nextRows;
   }

   private static String getLabel(Module module) {
      String label = module.getNameInHud();
      if (showInfo.isToggled()) {
         String info = module.getInfo();
         if (!info.isEmpty()) {
            label += " §7" + info;
         }
      }

      return lowercase.isToggled() ? label.toLowerCase() : label;
   }

   private List<RowLayout> layoutRows(List<HudRow> rows, int anchorX, int anchorY, float opacity) {
      FontRenderer font = mc.fontRendererObj;
      boolean rightAligned = alignRight.isToggled();
      float rowHeight = font.FONT_HEIGHT + (float)gap.getInput();
      float y = anchorY;
      double top = y - 1.0;
      List<RowLayout> layout = new ArrayList<>(rows.size());
      for (HudRow row : rows) {
         float scale = ease(row.progress);
         float visibility = opacity * scale;
         int textAlpha = Math.round(255.0F * visibility);
         // FontRenderer treats alpha values below 4 as fully opaque.
         if (textAlpha < 4) {
            continue;
         }

         int width = font.getStringWidth(row.label);
         float slide = (1.0F - visibility) * SLIDE_DISTANCE;
         float x = rightAligned ? anchorX - width + slide : anchorX - slide;
         // Keep the aligned edge covered even when a short label slides out.
         double left = Math.min(x - 1.0, anchorX - 1.0) - BACKGROUND_HORIZONTAL_PADDING;
         double right = Math.max(x + width + 0.5, anchorX + 0.5) + BACKGROUND_HORIZONTAL_PADDING;
         float nextY = y + rowHeight * scale;
         double bottom = nextY - 1.0;
         layout.add(new RowLayout(row.label, x, y, scale, textAlpha, left, top, right, bottom));
         y = nextY;
         top = bottom;
      }

      if (!layout.isEmpty()) {
         RowLayout last = layout.get(layout.size() - 1);
         last.bottom = Math.max(last.bottom, last.textY + (font.FONT_HEIGHT + 1) * last.scale);
      }

      return layout;
   }

   private void drawRows(List<RowLayout> rows, float opacity, boolean example) {
      if (rows.isEmpty()) {
         return;
      }

      int outlineMode = (int)outline.getInput();
      boolean rightAligned = alignRight.isToggled();
      this.drawBackground(rows, opacity, outlineMode, rightAligned);
      int themeIndex = (int)theme.getInput();
      FontRenderer font = mc.fontRendererObj;
      for (int i = 0; i < rows.size(); i++) {
         RowLayout row = rows.get(i);
         double gradientOffset = -i * (themeIndex == 0 ? 120.0 : 12.0);
         int color = withAlpha(example ? 0xFFFFFF : Theme.getGradient(themeIndex, gradientOffset), row.textAlpha);

         if (outlineMode == 1 || outlineMode == 2 && !rightAligned) {
            RenderUtils.drawRect(row.left - 1, row.top, row.left, row.bottom, color);
         }

         if (outlineMode == 1 || outlineMode == 2 && rightAligned) {
            RenderUtils.drawRect(row.right, row.top, row.right + 1, row.bottom, color);
         }

         if (outlineMode == 1) {
            RowLayout above = i > 0 ? rows.get(i - 1) : null;
            RowLayout below = i + 1 < rows.size() ? rows.get(i + 1) : null;
            drawExposedEdge(row.left - 1, row.top - 1, row.right + 1, row.top, above, 1.0, color);
            drawExposedEdge(row.left - 1, row.bottom, row.right + 1, row.bottom + 1, below, 1.0, color);
         }

         GlStateManager.pushMatrix();
         boolean enableBlend = row.textAlpha < 255 && !GL11.glIsEnabled(GL11.GL_BLEND);
         try {
            GlStateManager.translate(0.0F, row.textY, 0.0F);
            GlStateManager.scale(1.0F, row.scale, 1.0F);
            if (enableBlend) {
               GlStateManager.enableBlend();
               GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            }
            font.drawString(row.label, row.textX, 0.0F, color, true);
         } finally {
            if (enableBlend) {
               GlStateManager.disableBlend();
            }
            GlStateManager.popMatrix();
         }
      }
   }

   private void drawBackground(List<RowLayout> rows, float opacity, int outlineMode, boolean rightAligned) {
      int tintAlpha = (int)(backgroundAlpha.getInput() * 2.55);
      boolean blurred = this.backgroundBlur.isToggled()
         && this.blur.render(mc, (float)this.blurRadius.getInput(), () -> drawBackgroundMask(rows, opacity));
      if (tintAlpha == 0 && !blurred) {
         return;
      }

      int tintColor = Math.round(tintAlpha * opacity) << 24;
      if (tintColor != 0) {
         for (RowLayout row : rows) {
            RenderUtils.drawRect(row.left, row.top, row.right, row.bottom, tintColor);
         }
      }

      if (outlineMode == 1) {
         return;
      }

      boolean drawLeft = outlineMode != 2 || rightAligned;
      boolean drawRight = outlineMode != 2 || !rightAligned;
      int borderColor = Math.round(BACKGROUND_BORDER_ALPHA * opacity) << 24;
      double thickness = BACKGROUND_BORDER_PIXELS / new ScaledResolution(mc).getScaleFactor();
      for (int i = 0; i < rows.size(); i++) {
         RowLayout row = rows.get(i);
         double side = Math.min(thickness, (row.right - row.left) / 2.0);
         double edge = Math.min(thickness, (row.bottom - row.top) / 2.0);
         double innerLeft = row.left;
         double innerRight = row.right;
         if (drawLeft) {
            innerLeft += side;
            RenderUtils.drawRect(row.left, row.top, innerLeft, row.bottom, borderColor);
         }
         if (drawRight) {
            innerRight -= side;
            RenderUtils.drawRect(innerRight, row.top, row.right, row.bottom, borderColor);
         }

         RowLayout above = i > 0 ? rows.get(i - 1) : null;
         RowLayout below = i + 1 < rows.size() ? rows.get(i + 1) : null;
         drawExposedEdge(innerLeft, row.top, innerRight, row.top + edge, above, 0.0, borderColor);
         drawExposedEdge(innerLeft, row.bottom - edge, innerRight, row.bottom, below, 0.0, borderColor);
      }
   }

   private static void drawBackgroundMask(List<RowLayout> rows, float opacity) {
      GL11.glColor4f(1.0F, 1.0F, 1.0F, opacity);
      GL11.glBegin(GL11.GL_QUADS);
      for (RowLayout row : rows) {
         GL11.glVertex2d(row.left, row.top);
         GL11.glVertex2d(row.left, row.bottom);
         GL11.glVertex2d(row.right, row.bottom);
         GL11.glVertex2d(row.right, row.top);
      }
      GL11.glEnd();
   }

   private static void drawExposedEdge(double left, double top, double right, double bottom, RowLayout neighbor, double padding, int color) {
      if (neighbor == null) {
         if (left < right) {
            RenderUtils.drawRect(left, top, right, bottom, color);
         }
         return;
      }

      double leftEnd = Math.min(right, neighbor.left - padding);
      double rightStart = Math.max(left, neighbor.right + padding);
      if (left < leftEnd) {
         RenderUtils.drawRect(left, top, leftEnd, bottom, color);
      }
      if (rightStart < right) {
         RenderUtils.drawRect(rightStart, top, right, bottom, color);
      }
   }

   private static float advance(float progress, boolean showing, float step) {
      return showing ? Math.min(1.0F, progress + step) : Math.max(0.0F, progress - step);
   }

   private static float ease(float progress) {
      return progress * progress * (3.0F - 2.0F * progress);
   }

   private static int withAlpha(int color, int alpha) {
      return (color & 0xFFFFFF) | (alpha << 24);
   }

   private static class HudRow {
      private final Module module;
      private String label;
      private float progress;

      private HudRow(Module module, float progress) {
         this.module = module;
         this.progress = progress;
      }
   }

   private static class RowLayout {
      private final String label;
      private final float textX;
      private final float textY;
      private final float scale;
      private final int textAlpha;
      private final double left;
      private final double top;
      private final double right;
      private double bottom;

      private RowLayout(String label, float textX, float textY, float scale, int textAlpha, double left, double top, double right, double bottom) {
         this.label = label;
         this.textX = textX;
         this.textY = textY;
         this.scale = scale;
         this.textAlpha = textAlpha;
         this.left = left;
         this.top = top;
         this.right = right;
         this.bottom = bottom;
      }
   }

   public static int getLongestModule(FontRenderer fr) {
      int length = 0;

      for (Module module : ModuleManager.organizedModules) {
         if (module.isEnabled()) {
            String moduleName = module.getName();
            if (showInfo.isToggled() && !module.getInfo().isEmpty()) {
               moduleName = moduleName + " §7" + module.getInfo();
            }

            if (lowercase.isToggled()) {
               moduleName = moduleName.toLowerCase();
            }

            if (fr.getStringWidth(moduleName) > length) {
               length = fr.getStringWidth(moduleName);
            }
         }
      }

      return length;
   }

   static class EditScreen extends GuiScreen {
      private final HUD hud;
      final String example = "This is an-Example-HUD";
      GuiButtonExt resetPosition;
      boolean d = false;
      int miY = 0;
      int maX = 0;
      int maY = 0;
      int aX = 5;
      int aY = 70;
      int laX = 0;
      int laY = 0;
      int lmX = 0;
      int lmY = 0;
      int clickMinX = 0;

      EditScreen(HUD hud) {
         this.hud = hud;
      }

      public void initGui() {
         super.initGui();
         this.buttonList.add(this.resetPosition = new GuiButtonExt(1, this.width - 90, this.height - 25, 85, 20, "Reset position"));
         this.aX = HUD.posX;
         this.aY = HUD.posY;
      }

      public void drawScreen(int mX, int mY, float pt) {
         drawRect(0, 0, this.width, this.height, -1308622848);
         HUD.posX = this.aX;
         HUD.posY = this.aY;
         this.drawPreview();
         ScaledResolution res = new ScaledResolution(this.mc);
         int x = res.getScaledWidth() / 2 - 84;
         int y = res.getScaledHeight() / 2 - 20;
         RenderUtils.drawColoredString("Edit the HUD position by dragging.", '-', x, y, 2L, 0L, true, this.mc.fontRendererObj);

         try {
            this.handleInput();
         } catch (IOException var13) {
         }

         super.drawScreen(mX, mY, pt);
      }

      private void drawPreview() {
         List<HudRow> previewRows = new ArrayList<>();
         for (Module module : ModuleManager.organizedModules) {
            if (module.isEnabled() && this.hud.canDisplay(module)) {
               HudRow row = new HudRow(module, 1.0F);
               row.label = getLabel(module);
               previewRows.add(row);
            }
         }

         boolean useExample = previewRows.isEmpty();
         if (useExample) {
            for (String label : this.example.split("-")) {
               HudRow row = new HudRow(null, 1.0F);
               row.label = label;
               previewRows.add(row);
            }
         }

         List<RowLayout> layout = this.hud.layoutRows(previewRows, this.aX, this.aY, 1.0F);
         this.hud.drawRows(layout, 1.0F, useExample);
         this.clickMinX = this.aX;
         this.maX = this.aX;
         for (RowLayout row : layout) {
            this.clickMinX = Math.min(this.clickMinX, (int)Math.floor(row.left));
            this.maX = Math.max(this.maX, (int)Math.ceil(row.right));
         }
         this.miY = (int)Math.floor(layout.get(0).top);
         this.maY = (int)Math.ceil(layout.get(layout.size() - 1).bottom);
      }

      protected void mouseClickMove(int mX, int mY, int b, long t) {
         super.mouseClickMove(mX, mY, b, t);
         if (b == 0) {
            if (this.d) {
               this.aX = this.laX + (mX - this.lmX);
               this.aY = this.laY + (mY - this.lmY);
            } else if (mX > this.clickMinX && mX < this.maX && mY > this.miY && mY < this.maY) {
               this.d = true;
               this.lmX = mX;
               this.lmY = mY;
               this.laX = this.aX;
               this.laY = this.aY;
            }
         }
      }

      protected void mouseReleased(int mX, int mY, int s) {
         super.mouseReleased(mX, mY, s);
         if (s == 0) {
            this.d = false;
         }
      }

      public void actionPerformed(GuiButton b) {
         if (b == this.resetPosition) {
            HUD.posX = 5;
            this.aX = 5;
            HUD.posY = 70;
            this.aY = 70;
         }
      }

      public boolean doesGuiPauseGame() {
         return false;
      }
   }
}
