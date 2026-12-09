package keystrokesmod.module.impl.render;

import java.awt.Color;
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
   private final ButtonSetting gaussianBlur;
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
      this.registerSetting(this.gaussianBlur = new ButtonSetting("Gaussian blur", false));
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

         this.drawRows(ease(this.hudProgress));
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

         String label = module.getNameInHud();
         if (showInfo.isToggled()) {
            String info = module.getInfo();
            if (!info.isEmpty()) {
               label += " §7" + info;
            }
         }

         row.label = lowercase.isToggled() ? label.toLowerCase() : label;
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

   private void drawRows(float opacity) {
      FontRenderer font = mc.fontRendererObj;
      boolean rightAligned = alignRight.isToggled();
      int outlineMode = (int)outline.getInput();
      int themeIndex = (int)theme.getInput();
      double rowGap = gap.getInput();
      float rowHeight = (int)(font.FONT_HEIGHT + rowGap);
      int tintAlpha = (int)(backgroundAlpha.getInput() * 2.55);
      boolean prepareBlur = this.gaussianBlur.isToggled();
      boolean blurReady = false;
      float y = posY;
      double gradientOffset = 0.0;
      double previousLeft = 0.0;
      double previousRight = 0.0;
      int previousAlpha = 0;
      for (HudRow row : this.rows) {
         float rowVisibility = ease(row.progress);
         float visibility = opacity * rowVisibility;
         int textAlpha = Math.round(255.0F * visibility);
         // FontRenderer treats alpha values below 4 as fully opaque.
         if (textAlpha < 4) {
            continue;
         }

         if (prepareBlur) {
            blurReady = this.blur.prepare(mc);
            prepareBlur = false;
         }

         int width = font.getStringWidth(row.label);
         float slide = (1.0F - visibility) * SLIDE_DISTANCE;
         float x = rightAligned ? posX - width + slide : posX - slide;
         double left = x - 2;
         double right = x + width + 0.5;
         int color = withAlpha(Theme.getGradient(themeIndex, gradientOffset), textAlpha);

         GlStateManager.pushMatrix();
         try {
            GlStateManager.translate(0.0F, y, 0.0F);
            GlStateManager.scale(1.0F, rowVisibility, 1.0F);
            this.drawBackground(left + 1, -1, right, font.FONT_HEIGHT + 1, tintAlpha, visibility, blurReady);

            if (outlineMode == 1) {
               if (previousAlpha == 0) {
                  RenderUtils.drawRect(left, -2, right + 1, -1, color);
               } else {
                  int joinColor = withAlpha(color, Math.min(previousAlpha, textAlpha));
                  if (left != previousLeft) {
                     RenderUtils.drawRect(Math.min(left, previousLeft), -2, Math.max(left, previousLeft) + 1, -1, joinColor);
                  }
                  if (right != previousRight) {
                     RenderUtils.drawRect(Math.min(right, previousRight), -2, Math.max(right, previousRight) + 1, -1, joinColor);
                  }
               }
            }

            if (outlineMode == 1 || outlineMode == 2 && !rightAligned) {
               RenderUtils.drawRect(left, -1, left + 1, font.FONT_HEIGHT + 1, color);
            }

            if (outlineMode == 1 || outlineMode == 2 && rightAligned) {
               double borderBottom = font.FONT_HEIGHT + (rightAligned ? 1.0 : rowGap / 2.0);
               RenderUtils.drawRect(right, -1, right + 1, borderBottom, color);
            }

            boolean enableBlend = textAlpha < 255 && !GL11.glIsEnabled(GL11.GL_BLEND);
            if (enableBlend) {
               GlStateManager.enableBlend();
               GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            }
            try {
               font.drawString(row.label, x, 0.0F, color, true);
            } finally {
               if (enableBlend) {
                  GlStateManager.disableBlend();
               }
            }
         } finally {
            GlStateManager.popMatrix();
         }

         y += rowHeight * rowVisibility;
         gradientOffset -= themeIndex == 0 ? 120.0 : 12.0;
         previousLeft = left;
         previousRight = right;
         previousAlpha = textAlpha;
      }

      if (outlineMode == 1 && previousAlpha > 0) {
         int color = withAlpha(Theme.getGradient(themeIndex, gradientOffset), previousAlpha);
         RenderUtils.drawRect(previousLeft, y - 1, previousRight + 1, y, color);
      }
   }

   private void drawBackground(double left, double top, double right, double bottom, int tintAlpha, float opacity, boolean blurReady) {
      if (blurReady) {
         this.blur.draw(left, top, right, bottom, opacity);
      }

      int alpha = Math.round(tintAlpha * opacity);
      if (alpha > 0) {
         RenderUtils.drawRect(left, top, right, bottom, alpha << 24);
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
      int miX = 0;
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
         int miX = this.aX;
         int miY = this.aY;
         int maX = miX + 50;
         int maY = miY + 32;
         int[] clickPos = this.d(this.mc.fontRendererObj, this.example);
         this.miX = miX;
         this.miY = miY;
         if (clickPos == null) {
            this.maX = maX;
            this.maY = maY;
            this.clickMinX = miX;
         } else {
            this.maX = clickPos[0];
            this.maY = clickPos[1];
            this.clickMinX = clickPos[2];
         }

         HUD.posX = miX;
         HUD.posY = miY;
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

      private int[] d(FontRenderer fr, String t) {
         boolean blurReady = this.hud.gaussianBlur.isToggled() && this.hud.blur.prepare(this.mc);
         int tintAlpha = (int)(HUD.backgroundAlpha.getInput() * 2.55);
         if (this.empty()) {
            int x = this.miX;
            int y = this.miY;
            String[] var5 = t.split("-");

            for (String s : var5) {
               if (HUD.alignRight.isToggled()) {
                  x += this.mc.fontRendererObj.getStringWidth(var5[0]) - this.mc.fontRendererObj.getStringWidth(s);
               }

               if (blurReady) {
                  this.hud.drawBackground(x - 1, y - 1, x + fr.getStringWidth(s) + 0.5, y + fr.FONT_HEIGHT + 1, tintAlpha, 1.0F, true);
               }

               fr.drawString(s, x, y, Color.white.getRGB(), true);
               y += fr.FONT_HEIGHT + 2;
            }

            return null;
         } else {
            int longestModule = HUD.getLongestModule(this.mc.fontRendererObj);
            int n = this.miY;
            double n2 = 0.0;
            String previousModule = "";
            int lastXPos = 0;

            try {
               for (Module module : ModuleManager.organizedModules) {
                  if (module.isEnabled() && this.hud.canDisplay(module)) {
                     String moduleName = module.getNameInHud();
                     if (HUD.showInfo.isToggled() && !module.getInfo().isEmpty()) {
                        moduleName = moduleName + " §7" + module.getInfo();
                     }

                     if (HUD.lowercase.isToggled()) {
                        moduleName = moduleName.toLowerCase();
                     }

                     int color = Theme.getGradient((int)HUD.theme.getInput(), n2);
                     int xPos = HUD.posX;
                     if (HUD.alignRight.isToggled()) {
                        xPos -= this.mc.fontRendererObj.getStringWidth(moduleName);
                     }

                     this.hud.drawBackground(
                        xPos - 1, n - 1, xPos + fr.getStringWidth(moduleName) + 0.5, n + fr.FONT_HEIGHT + 1, tintAlpha, 1.0F, blurReady
                     );

                     if (HUD.outline.getInput() == 1.0 && n2 == 0.0) {
                        RenderUtils.drawRect(xPos - 2, n - 2, xPos + this.mc.fontRendererObj.getStringWidth(moduleName) + 1.5, n - 1, color);
                     }

                     if (n2 != 0.0 && HUD.outline.getInput() == 1.0) {
                        double difference = this.mc.fontRendererObj.getStringWidth(previousModule)
                           - this.mc.fontRendererObj.getStringWidth(moduleName);
                        RenderUtils.drawRect(xPos - difference - 2.0, n - 2, xPos - 1, n - 1, color);
                     }

                     if (HUD.theme.getInput() == 0.0) {
                        n2 -= 120.0;
                     } else {
                        n2 -= 12.0;
                     }

                     if (n2 != 0.0 && HUD.outline.getInput() == 1.0) {
                        double difference = this.mc.fontRendererObj.getStringWidth(previousModule)
                           - this.mc.fontRendererObj.getStringWidth(moduleName);
                        if (HUD.alphabeticalSort.isToggled() && difference < 0.0) {
                           RenderUtils.drawRect(xPos - 2, n - 2, xPos - difference - 2.0, n - 1, color);
                        } else if (HUD.alignRight.isToggled()) {
                           RenderUtils.drawRect(xPos - difference - 2.0, n - 2, xPos - 1, n - 1, color);
                        } else {
                           RenderUtils.drawRect(
                              xPos + this.mc.fontRendererObj.getStringWidth(moduleName),
                              n - 2,
                              xPos - 1 + difference + this.mc.fontRendererObj.getStringWidth(moduleName),
                              n - 1,
                              color
                           );
                        }
                     }

                     if (HUD.outline.getInput() > 0.0) {
                        if (HUD.alignRight.isToggled()) {
                           RenderUtils.drawRect(
                              xPos + this.mc.fontRendererObj.getStringWidth(moduleName) + 0.5,
                              n - 1,
                              xPos + this.mc.fontRendererObj.getStringWidth(moduleName) + 1.5,
                              n + this.mc.fontRendererObj.FONT_HEIGHT + 1,
                              color
                           );
                        } else {
                           RenderUtils.drawRect(xPos - 2, n - 1, xPos - 1, n + this.mc.fontRendererObj.FONT_HEIGHT + 1, color);
                        }
                     }

                     if (HUD.outline.getInput() == 1.0) {
                        if (HUD.alignRight.isToggled()) {
                           RenderUtils.drawRect(xPos - 2, n - 1, xPos - 1, n + this.mc.fontRendererObj.FONT_HEIGHT + 1, color);
                        } else {
                           RenderUtils.drawRect(
                              xPos + this.mc.fontRendererObj.getStringWidth(moduleName) + 0.5,
                              n - 1,
                              xPos + this.mc.fontRendererObj.getStringWidth(moduleName) + 1.5,
                              n + this.mc.fontRendererObj.FONT_HEIGHT + 1,
                              color
                           );
                        }
                     }

                     this.mc.fontRendererObj.drawString(moduleName, xPos, n, color, true);
                     previousModule = moduleName;
                     lastXPos = xPos;
                     n += this.mc.fontRendererObj.FONT_HEIGHT + 2;
                  }
               }
            } catch (Exception e) {
               Utils.sendMessage("&cAn error occurred rendering HUD. check your logs");
               e.printStackTrace();
            }

            if (HUD.outline.getInput() == 1.0) {
               RenderUtils.drawRect(
                  lastXPos - 2,
                  n - 1,
                  lastXPos + this.mc.fontRendererObj.getStringWidth(previousModule) + 1.5,
                  n,
                  Theme.getGradient((int)HUD.theme.getInput(), n2)
               );
            }

            return new int[]{this.miX + longestModule, n, this.miX - longestModule};
         }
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

      private boolean empty() {
         for (Module module : ModuleManager.organizedModules) {
            if (module.isEnabled() && this.hud.canDisplay(module)) {
               return false;
            }
         }

         return true;
      }
   }
}
