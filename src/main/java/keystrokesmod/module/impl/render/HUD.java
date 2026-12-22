package keystrokesmod.module.impl.render;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import keystrokesmod.module.Module;
import keystrokesmod.module.ModuleManager;
import keystrokesmod.module.setting.impl.ButtonSetting;
import keystrokesmod.module.setting.impl.DescriptionSetting;
import keystrokesmod.module.setting.impl.SliderSetting;
import keystrokesmod.utility.RenderUtils;
import keystrokesmod.utility.Theme;
import keystrokesmod.utility.Utils;
import keystrokesmod.utility.shader.HudGlass;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.StringUtils;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.client.config.GuiButtonExt;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent.Phase;
import net.minecraftforge.fml.common.gameevent.TickEvent.RenderTickEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

public class HUD extends Module {
   private static final float APPEAR_MS = 165.0F;
   private static final float DISAPPEAR_MS = 130.0F;
   private static final float REORDER_MS = 200.0F;
   private static final float WIDTH_MS = 185.0F;
   private static final float HORIZONTAL_PADDING = 3.0F;
   private static final int GLYPH_AND_SHADOW_HEIGHT = 8;
   private static final int TEXT_SHADOW_ALPHA = 74;
   private static final int VALUE_COLOR = 0xD0D6DE;
   private static final int UNIT_COLOR = 0xC3CBD5;
   private static final int INFO_COLOR = 0xC0CAD5;
   private static final int SMOKE_COLOR = 0x292C31;
   private static final int AUTO_X = Integer.MIN_VALUE;
   private static final int SCREEN_MARGIN = 5;
   private static final String[] OUTLINE_MODES = {"None", "Full", "Side"};
   private static final Pattern VALUE_WITH_UNIT = Pattern.compile(
      "(?iu)(?<![\\p{L}\\p{N}])[+-]?(?:\\d+(?:[.,]\\d+)?|[.,]\\d+)(?:[-–][+-]?\\d+(?:[.,]\\d+)?)?"
         + "([ \\t]*(?:m/s|ms|s|ticks?|blocks?|bps|cps|fps|[%°×x]))?(?![\\p{L}\\p{N}])");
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
   public static int posX = AUTO_X;
   public static int posY = 70;
   private boolean isAlphabeticalSort;
   private boolean canShowInfo;
   private final ButtonSetting transitionAnimation;
   private final ButtonSetting backgroundBlur;
   private final SliderSetting blurRadius;
   private final HudGlass glass = new HudGlass();
   private final Map<Module, HudRow> rowsByModule = new IdentityHashMap<>();
   private List<HudRow> rows = new ArrayList<>();
   private List<RowLayout> pendingLayout;
   private long lastRenderNanos;
   private float hudProgress;

   public HUD() {
      super("HUD", Module.category.render);
      // Keep receiving render ticks while the HUD finishes fading out.
      this.alwaysOn = true;
      this.registerSetting(new DescriptionSetting("Right click bind to hide modules."));
      this.registerSetting(theme = new SliderSetting("Theme", 0, Theme.themes));
      this.registerSetting(outline = new SliderSetting("Outline", 2, OUTLINE_MODES));
      this.registerSetting(new ButtonSetting("Edit position", () -> mc.displayGuiScreen(new HUD.EditScreen(this))));
      this.registerSetting(alignRight = new ButtonSetting("Align right", true));
      this.registerSetting(alphabeticalSort = new ButtonSetting("Alphabetical sort", false));
      this.registerSetting(this.transitionAnimation = new ButtonSetting("Transition animation", true));
      this.registerSetting(backgroundAlpha = new SliderSetting("Background alpha", 50.0, 0.0, 100.0, 1.0));
      this.registerSetting(this.backgroundBlur = new ButtonSetting("Blur", true) {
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
      this.registerSetting(gap = new SliderSetting("Gap", 3.5, 0.0, 10.0, 0.5));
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

   @SubscribeEvent(priority = EventPriority.HIGHEST)
   public void onOverlayPre(RenderGameOverlayEvent.Pre event) {
      if (event.type != RenderGameOverlayEvent.ElementType.ALL || !this.canRenderInGame()) {
         return;
      }

      long now = System.nanoTime();
      float elapsed = this.lastRenderNanos == 0L ? 0.0F : (now - this.lastRenderNanos) / 1_000_000.0F;
      this.lastRenderNanos = now;
      boolean animate = this.transitionAnimation.isToggled();
      boolean enabled = this.isEnabled();
      boolean starting = this.hudProgress == 0.0F;
      this.hudProgress = animate ? advance(this.hudProgress, enabled, elapsed, enabled ? APPEAR_MS : DISAPPEAR_MS)
         : enabled ? 1.0F : 0.0F;
      if (!enabled && this.hudProgress == 0.0F) {
         this.clearRows();
         return;
      }

      if (enabled) {
         this.updateModuleOrder();
         this.updateRows(elapsed, starting || !animate);
      }
      ScaledResolution resolution = event.resolution;
      this.pendingLayout = this.layoutRows(this.rows, anchorX(resolution), posY, ease(this.hudProgress));
      this.captureBackdrop(this.pendingLayout, resolution);
   }

   @SubscribeEvent(priority = EventPriority.LOWEST)
   public void onOverlayPost(RenderGameOverlayEvent.Post event) {
      if (event.type == RenderGameOverlayEvent.ElementType.ALL && this.pendingLayout != null) {
         this.drawRows(this.pendingLayout, ease(this.hudProgress), event.resolution.getScaleFactor());
         this.pendingLayout = null;
      }
   }

   @SubscribeEvent
   public void onRenderTick(RenderTickEvent event) {
      if (event.phase == Phase.END) {
         this.pendingLayout = null;
         if (!this.canRenderInGame()) {
            this.lastRenderNanos = 0L;
         }
         if (!Utils.nullCheck()) {
            this.hudProgress = 0.0F;
            this.clearRows();
         }
      }
   }

   private boolean canRenderInGame() {
      return Utils.nullCheck() && mc.currentScreen == null && !mc.gameSettings.showDebugInfo && !mc.gameSettings.hideGUI;
   }

   private void clearRows() {
      this.rows.clear();
      this.rowsByModule.clear();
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

   private void updateRows(float elapsed, boolean immediate) {
      for (HudRow row : this.rows) {
         row.targetIndex = -1;
      }

      List<HudRow> desired = new ArrayList<>(this.rows.size());
      for (Module module : ModuleManager.organizedModules) {
         if (module.isEnabled() && this.canDisplay(module)) {
            HudRow row = this.rowsByModule.computeIfAbsent(module, HudRow::new);
            row.targetIndex = desired.size();
            row.updateLabel(getName(module), getInfo(module), mc.fontRendererObj, elapsed, immediate);
            desired.add(row);
         }
      }

      if (immediate) {
         this.rowsByModule.values().removeIf(row -> row.targetIndex < 0);
         for (HudRow row : desired) {
            row.progress = 1.0F;
            row.attached = true;
            row.moving = false;
         }
         this.rows = desired;
         return;
      }

      this.markRowsToMove();
      List<HudRow> next = new ArrayList<>(Math.max(this.rows.size(), desired.size()));
      for (HudRow row : this.rows) {
         boolean visible = row.targetIndex >= 0 && !row.moving;
         float duration = row.moving || row.arrivingAfterMove ? REORDER_MS / 2.0F : visible ? APPEAR_MS : DISAPPEAR_MS;
         row.progress = advance(row.progress, visible, elapsed, duration);
         if (row.progress > 0.0F || visible) {
            next.add(row);
            if (row.progress == 1.0F) {
               row.arrivingAfterMove = false;
            }
         } else {
            row.attached = false;
            row.arrivingAfterMove = row.moving;
            row.moving = false;
            if (row.targetIndex < 0) {
               this.rowsByModule.remove(row.module);
            }
         }
      }

      int cursor = 0;
      for (HudRow row : desired) {
         if (row.moving) {
            continue;
         }
         if (row.attached) {
            cursor = next.indexOf(row) + 1;
         } else {
            while (cursor < next.size() && (next.get(cursor).moving || next.get(cursor).targetIndex < 0)) {
               cursor++;
            }
            row.attached = true;
            next.add(cursor++, row);
         }
      }
      this.rows = next;
   }

   private void markRowsToMove() {
      int lastIndex = -1;
      for (HudRow row : this.rows) {
         if (row.targetIndex >= 0 && !row.moving) {
            if (row.targetIndex < lastIndex) {
               this.keepOrderedSubsequence();
               return;
            }
            lastIndex = row.targetIndex;
         }
      }
   }

   private void keepOrderedSubsequence() {
      // Keep the largest set of rows already in the right order. A displaced row closes
      // and reopens at its destination so two sets of glyphs never cross or overlap.
      List<HudRow> candidates = new ArrayList<>();
      for (HudRow row : this.rows) {
         if (row.targetIndex >= 0 && !row.moving) {
            candidates.add(row);
            row.moving = true;
         }
      }

      int[] lengths = new int[candidates.size()];
      int[] previous = new int[candidates.size()];
      int longest = 0;
      for (int i = 0; i < candidates.size(); i++) {
         lengths[i] = 1;
         previous[i] = -1;
         for (int j = 0; j < i; j++) {
            if (candidates.get(j).targetIndex < candidates.get(i).targetIndex && lengths[j] + 1 > lengths[i]) {
               lengths[i] = lengths[j] + 1;
               previous[i] = j;
            }
         }
         if (lengths[i] > lengths[longest]) {
            longest = i;
         }
      }

      for (int i = longest; i >= 0; i = previous[i]) {
         candidates.get(i).moving = false;
      }
   }

   private static String getName(Module module) {
      return formatText(module.getNameInHud());
   }

   private static String getInfo(Module module) {
      return showInfo.isToggled() ? formatText(module.getInfo()) : "";
   }

   private static String formatText(String text) {
      String clean = StringUtils.stripControlCodes(text);
      if (clean == null) {
         return "";
      }
      return lowercase.isToggled() ? clean.toLowerCase(Locale.ROOT) : clean;
   }

   private static int anchorX(ScaledResolution resolution) {
      if (posX != AUTO_X) {
         return posX;
      }
      return alignRight.isToggled() ? (int)resolution.getScaledWidth_double() - SCREEN_MARGIN : SCREEN_MARGIN;
   }

   private float rowHeight() {
      return mc.fontRendererObj.FONT_HEIGHT + (float)gap.getInput();
   }

   private List<RowLayout> layoutRows(List<HudRow> rows, int anchorX, int anchorY, float opacity) {
      boolean rightAligned = alignRight.isToggled();
      float height = this.rowHeight();
      float top = anchorY - Math.round((height - GLYPH_AND_SHADOW_HEIGHT) / 2.0F);
      List<RowLayout> layout = new ArrayList<>(rows.size());
      for (HudRow row : rows) {
         if (row.progress <= 0.0F) {
            continue;
         }
         float shownHeight = height * ease(row.progress);
         float bottom = top + shownHeight;
         float left = rightAligned ? anchorX - row.width - HORIZONTAL_PADDING : anchorX - HORIZONTAL_PADDING;
         float right = rightAligned ? anchorX + HORIZONTAL_PADDING : anchorX + row.width + HORIZONTAL_PADDING;
         int textX = rightAligned ? anchorX - row.label.width : anchorX;
         int textY = Math.round((top + bottom - GLYPH_AND_SHADOW_HEIGHT) / 2.0F);

         // A collapsing strip can be shorter than a glyph. Fade the text while it still fits.
         float textProgress = (shownHeight - GLYPH_AND_SHADOW_HEIGHT - 0.5F) / (height - GLYPH_AND_SHADOW_HEIGHT - 0.5F);
         int textAlpha = Math.round(255.0F * opacity * ease(Math.max(0.0F, Math.min(1.0F, textProgress))));
         layout.add(new RowLayout(row.label, textX, textY, textAlpha, left, top, right, bottom));
         top = bottom;
      }
      return layout;
   }

   private void captureBackdrop(List<RowLayout> layout, ScaledResolution resolution) {
      float strength = this.backgroundBlur.isToggled() ? (float)this.blurRadius.getInput() : 0.0F;
      this.glass.capture(mc, layout, resolution.getScaleFactor(), this.rowHeight(), strength);
   }

   private void drawRows(List<RowLayout> layout, float opacity, int scale) {
      if (layout.isEmpty() || opacity <= 0.0F) {
         return;
      }

      float background = (float)backgroundAlpha.getInput() / 100.0F;
      float materialOpacity = Math.min(1.0F, background * 2.0F);
      float tint = 0.35F + 0.20F * background;
      boolean rendered = this.glass.render(mc, layout, scale, opacity, materialOpacity, tint, outline.getInputAsInt(), alignRight.isToggled());
      if (!rendered && materialOpacity > 0.0F) {
         int color = withAlpha(SMOKE_COLOR, Math.round(255.0F * opacity * materialOpacity));
         for (RowLayout row : layout) {
            RenderUtils.drawRect(row.left, row.top, row.right, row.bottom, color);
         }
      }
      this.drawText(layout);
   }

   private void drawText(List<RowLayout> layout) {
      FontRenderer font = mc.fontRendererObj;
      boolean hadAlpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
      GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
      try {
         GlStateManager.enableAlpha();
         GL11.glAlphaFunc(GL11.GL_GREATER, 1.0F / 255.0F);
         GL11.glEnable(GL11.GL_BLEND);
         GL14.glBlendEquation(GL14.GL_FUNC_ADD);
         GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
         GL11.glDisable(GL11.GL_DEPTH_TEST);

         int themeIndex = Math.max(0, Math.min(Theme.values().length - 1, theme.getInputAsInt()));
         float rowHeight = Math.max(1.0F, this.rowHeight());
         float baseTop = layout.get(0).top;

         for (RowLayout row : layout) {
            double rowPosition = (row.top - baseTop) / rowHeight;
            double delay = themeIndex == 0 ? rowPosition * 300.0 : rowPosition * 0.8;
            int nameColor = Theme.getGradient(themeIndex, delay);
            // FontRenderer interprets alpha below 4 as an unspecified alpha channel.
            int shadowAlpha = row.textAlpha * TEXT_SHADOW_ALPHA / 255;
            if (shadowAlpha >= 4) {
               row.label.draw(font, row.textX + 1, row.textY + 1, nameColor, shadowAlpha, true);
            }
            if (row.textAlpha >= 4) {
               row.label.draw(font, row.textX, row.textY, nameColor, row.textAlpha, false);
            }
         }
      } finally {
         if (!hadAlpha) {
            GlStateManager.disableAlpha();
         }
         GL11.glPopAttrib();
         GlStateManager.resetColor();
      }
   }

   private static float advance(float progress, boolean showing, float elapsed, float duration) {
      return showing ? Math.min(1.0F, progress + elapsed / duration) : Math.max(0.0F, progress - elapsed / duration);
   }

   private static float ease(float progress) {
      return progress * progress * (3.0F - 2.0F * progress);
   }

   private static int withAlpha(int color, int alpha) {
      return (color & 0x00FFFFFF) | (alpha << 24);
   }

   private static final class HudRow {
      private final Module module;
      private HudLabel label;
      private float progress;
      private float width;
      private int targetIndex;
      private boolean attached;
      private boolean moving;
      private boolean arrivingAfterMove;

      private HudRow(Module module) {
         this.module = module;
      }

      private void updateLabel(String name, String info, FontRenderer font, float elapsed, boolean immediate) {
         if (this.label == null || !name.equals(this.label.name) || !info.equals(this.label.info)) {
            this.label = new HudLabel(name, info);
         }
         this.label.measure(font);
         // Growth is immediate so newly visible glyphs always fit. A receding edge eases inward.
         if (immediate || this.width - this.label.width <= 0.05F) {
            this.width = this.label.width;
         } else {
            this.width = this.label.width + (this.width - this.label.width) * (float)Math.exp(-4.6F * elapsed / WIDTH_MS);
         }
      }
   }

   private static final class HudLabel {
      private final String name;
      private final String info;
      private final List<TextSpan> spans = new ArrayList<>();
      private int width;

      private HudLabel(String name, String info) {
         this.name = name;
         this.info = info;
         if (!info.isEmpty()) {
            Matcher matcher = VALUE_WITH_UNIT.matcher(info);
            int end = 0;
            while (matcher.find()) {
               this.addSpan(info.substring(end, matcher.start()), INFO_COLOR);
               int unitStart = matcher.start(1);
               if (unitStart >= 0) {
                  this.addSpan(info.substring(matcher.start(), unitStart), VALUE_COLOR);
                  this.addSpan(matcher.group(1), UNIT_COLOR);
               } else {
                  this.addSpan(matcher.group(), VALUE_COLOR);
               }
               end = matcher.end();
            }
            this.addSpan(info.substring(end), INFO_COLOR);
         }
      }

      private void addSpan(String text, int color) {
         if (!text.isEmpty()) {
            this.spans.add(new TextSpan(text, color));
         }
      }

      private void measure(FontRenderer font) {
         this.width = font.getStringWidth(this.name);
         if (this.width > 0 && !this.spans.isEmpty()) {
            this.width += font.getCharWidth(' ');
         }
         for (TextSpan span : this.spans) {
            span.offset = this.width;
            this.width += font.getStringWidth(span.text);
         }
      }

      private void draw(FontRenderer font, int x, int y, int nameColor, int alpha, boolean shadow) {
         font.drawString(this.name, x, y, withAlpha(shadow ? 0 : nameColor, alpha));
         for (TextSpan span : this.spans) {
            font.drawString(span.text, x + span.offset, y, withAlpha(shadow ? 0 : span.color, alpha));
         }
      }
   }

   private static final class TextSpan {
      private final String text;
      private final int color;
      private int offset;

      private TextSpan(String text, int color) {
         this.text = text;
         this.color = color;
      }
   }

   private static final class RowLayout extends HudGlass.Strip {
      private final HudLabel label;
      private final int textX;
      private final int textY;
      private final int textAlpha;

      private RowLayout(HudLabel label, int textX, int textY, int textAlpha, float left, float top, float right, float bottom) {
         super(left, top, right, bottom);
         this.label = label;
         this.textX = textX;
         this.textY = textY;
         this.textAlpha = textAlpha;
      }
   }

   public static int getLongestModule(FontRenderer font) {
      int longest = 0;
      for (Module module : ModuleManager.organizedModules) {
         if (module.isEnabled()) {
            HudLabel label = new HudLabel(getName(module), getInfo(module));
            label.measure(font);
            longest = Math.max(longest, label.width);
         }
      }
      return longest;
   }

   static class EditScreen extends GuiScreen {
      private final HUD hud;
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
         this.aX = anchorX(new ScaledResolution(this.mc));
         this.aY = HUD.posY;
      }

      public void drawScreen(int mX, int mY, float pt) {
         ScaledResolution res = new ScaledResolution(this.mc);
         this.aX = anchorX(res);
         List<RowLayout> preview = this.previewLayout();
         this.hud.captureBackdrop(preview, res);
         drawRect(0, 0, this.width, this.height, -1308622848);
         this.hud.drawRows(preview, 1.0F, res.getScaleFactor());
         this.updateDragBounds(preview);
         int x = res.getScaledWidth() / 2 - 84;
         int y = res.getScaledHeight() / 2 - 20;
         RenderUtils.drawColoredString("Edit the HUD position by dragging.", '-', x, y, 2L, 0L, true, this.mc.fontRendererObj);

         try {
            this.handleInput();
         } catch (IOException var13) {
         }

         super.drawScreen(mX, mY, pt);
      }

      private List<RowLayout> previewLayout() {
         List<HudRow> previewRows = new ArrayList<>();
         for (Module module : ModuleManager.organizedModules) {
            if (module.isEnabled() && this.hud.canDisplay(module)) {
               HudRow row = new HudRow(module);
               row.progress = 1.0F;
               row.updateLabel(getName(module), getInfo(module), this.mc.fontRendererObj, 0.0F, true);
               previewRows.add(row);
            }
         }

         if (previewRows.isEmpty()) {
            String[] names = {"Brightness", "Timer", "HUD"};
            String[] info = {"", "1.25x", ""};
            for (int i = 0; i < names.length; i++) {
               HudRow row = new HudRow(null);
               row.progress = 1.0F;
               row.updateLabel(formatText(names[i]), showInfo.isToggled() ? info[i] : "", this.mc.fontRendererObj, 0.0F, true);
               previewRows.add(row);
            }
         }
         return this.hud.layoutRows(previewRows, this.aX, this.aY, 1.0F);
      }

      private void updateDragBounds(List<RowLayout> layout) {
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
               HUD.posX = this.aX;
               HUD.posY = this.aY;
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
            HUD.posX = AUTO_X;
            this.aX = anchorX(new ScaledResolution(this.mc));
            HUD.posY = 70;
            this.aY = 70;
         }
      }

      public boolean doesGuiPauseGame() {
         return false;
      }
   }
}
