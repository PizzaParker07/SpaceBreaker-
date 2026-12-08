package com.pizzaparker07.spacebreaker.client.tablet;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.client.guide.GuideScreen;
import com.pizzaparker07.spacebreaker.client.research.ResearchScreen;
import com.pizzaparker07.spacebreaker.content.rocketry.nav.Location;
import com.pizzaparker07.spacebreaker.content.rocketry.nav.Locations;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;
import java.util.Optional;
import java.util.Random;

/**
 * The mission tablet: a small hand-held computer with its own apps (the field guide, the research tree, the next
 * goals, the worlds and the solar system map).
 * <p>
 * Space-agency hardware: an aluminium bezel with orange foam corners around deep blue glass. On the glass a slow
 * star field drifts behind everything; a header shows the mission clock and where you are. The home screen shows the
 * apps as glass tiles over a holographic grid with a hologram of the world you are on; an open app has a dock down the
 * left (home on top, then the apps). Opening the tablet plays a power-on: a line of light across the glass, the
 * tablet's mark with a loading bar and boot lines, then the home screen fades in. Opening an app grows a frame from
 * its tile. The guide and the tree are the existing screens, laid out inside the glass ({@code embed}).
 */
public class TabletScreen extends Screen {
    public enum Tab {
        GUIDE("guide"), TECH("tech"), MISSIONS("missions"), PLANETS("planets"), MAP("map");

        final String id;
        /** The small dock icon and the large home screen tile. */
        final ResourceLocation icon, app;

        Tab(String id) {
            this.id = id;
            this.icon = Spacebreaker.id("tablet/icon_" + id);
            this.app = Spacebreaker.id("tablet/app_" + id);
        }

        Component title() {
            return Component.translatable("gui.spacebreaker.tablet.tab." + id);
        }
    }

    private static final ResourceLocation BEZEL = Spacebreaker.id("tablet/bezel");
    private static final ResourceLocation HOME_ICON = Spacebreaker.id("tablet/icon_home");
    private static final ResourceLocation MARK = Spacebreaker.id("tablet/app_mark");
    /** Bezel thickness, tab column width and header height (GUI pixels). */
    private static final int BEZEL_W = 14, TABS_W = 30, HEADER_H = 16, FOOTER_H = 11;
    /** Power-on timing (ms): the light line, the boot text, the page fading in. */
    private static final long LINE_MS = 180, BOOT_MS = 980, FADE_MS = 1240;
    /** How long an app takes to open from its tile (ms). */
    private static final long LAUNCH_MS = 220;
    /** Remembered between openings (null: the home screen). */
    private static @Nullable Tab lastTab;
    /** The power-on plays in full only the first time in a play session; afterwards a quick flicker. */
    private static boolean bootedOnce;

    /** The open app, or null on the home screen. */
    private @Nullable Tab tab;
    private @Nullable GuideScreen guide;
    private @Nullable ResearchScreen tree;
    private @Nullable Screen child;
    private @Nullable TabletPanel panel;
    private final MissionsPanel missions = new MissionsPanel();
    private final PlanetsPanel planets = new PlanetsPanel();
    private final MapPanel map = new MapPanel();
    private final HomePanel home = new HomePanel(missions);
    private @Nullable ResourceLocation pendingChapter;

    private final long openedAt = Util.getMillis();
    private final boolean fullBoot;
    private long tabSince = Util.getMillis();
    /** The tile (or link) an app was opened from, for the opening frame; null when opened from the dock or keys. */
    private int @Nullable [] launchFrom;

    private int bx, by, bw, bh;
    private int sx, sy, sw, sh;
    private int cx, cy, cw, ch;

    private final float[][] stars;

    public TabletScreen(@Nullable Tab tab) {
        this(tab, tab == null);
    }

    /** @param fromLast with a null tab: reopen what was open last time (else the home screen) */
    private TabletScreen(@Nullable Tab tab, boolean fromLast) {
        super(Component.translatable("item.spacebreaker.guide_book"));
        this.tab = tab == null && fromLast ? lastTab : tab;
        this.fullBoot = !bootedOnce;
        bootedOnce = true;
        Random r = new Random(0x5BAC3L);
        stars = new float[240][];
        for (int i = 0; i < stars.length; i++) {
            // x, y in 0..1, depth (speed and size), twinkle phase, colour class
            stars[i] = new float[]{r.nextFloat(), r.nextFloat(), 0.25F + r.nextFloat() * 0.75F, r.nextFloat() * 6.28F, r.nextFloat()};
        }
    }

    /** For the showcase: show the power-on at a fixed moment (ms after opening); -1 = live. */
    private static long frozenMs = -1;
    private static boolean frozenFullBoot;

    public static void freezePowerOn(long ms) {
        frozenMs = ms;
        frozenFullBoot = ms >= 0;
    }

    /** For the showcase: the world shown on the planets page. */
    public static void selectWorld(ResourceLocation body) {
        PlanetsPanel.select(body);
    }

    private long elapsed() {
        return frozenMs >= 0 ? frozenMs : Util.getMillis() - openedAt;
    }

    private boolean full() {
        return frozenMs >= 0 ? frozenFullBoot : fullBoot;
    }

    /** Opens the tablet at an app; null reopens what was open last (the home screen the first time). */
    public static void open(@Nullable Tab tab) {
        Minecraft.getInstance().setScreen(new TabletScreen(tab));
    }

    public static void openHome() {
        Minecraft.getInstance().setScreen(new TabletScreen(null, false));
    }

    /** Opens the guide page of the tablet at a chapter. */
    public static void openChapter(ResourceLocation chapter) {
        TabletScreen t = new TabletScreen(Tab.GUIDE);
        t.pendingChapter = chapter;
        Minecraft.getInstance().setScreen(t);
    }

    public @Nullable Tab tab() {
        return tab;
    }

    /** For the showcase: the map's zoom. */
    public static float mapZoom = 1F;

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        bw = Math.min(width - 8, 560 + 2 * BEZEL_W + TABS_W);
        bh = Math.min(height - 8, 330);
        bx = (width - bw) / 2;
        by = (height - bh) / 2;
        sx = bx + BEZEL_W;
        sy = by + BEZEL_W;
        sw = bw - 2 * BEZEL_W;
        sh = bh - 2 * BEZEL_W;
        layoutContent();
        show(tab);
    }

    /** The content area: the whole glass under the header on the home screen, right of the dock in an app. */
    private void layoutContent() {
        int dock = tab == null ? 0 : TABS_W;
        cx = sx + dock;
        cy = sy + HEADER_H;
        cw = sw - dock;
        ch = sh - HEADER_H - FOOTER_H;
    }

    /** Opens an app with a frame growing from where it was clicked (a home screen tile, a map dot). */
    void launch(Tab t, int fromX, int fromY, int fromW, int fromH) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.35F));
        show(t);
        launchFrom = new int[]{fromX, fromY, fromW, fromH};
    }

    /** Back to the home screen. */
    public void goHome() {
        show(null);
    }

    /** Switches to an app, or the home screen with null (the guide and the tree keep their state while open). */
    public void show(@Nullable Tab t) {
        if (t != tab) {
            tabSince = Util.getMillis();
        }
        launchFrom = null;
        tab = t;
        lastTab = t;
        layoutContent();
        child = null;
        panel = null;
        if (t == null) {
            panel = home;
            panel.init(minecraft, this, sx, cy, sw, ch);
            return;
        }
        switch (t) {
            case GUIDE -> {
                if (guide == null) {
                    guide = new GuideScreen();
                }
                guide.embed(this, cx + 2, cy, cw - 4, ch);
                guide.init(minecraft, width, height);
                if (pendingChapter != null) {
                    guide.show(pendingChapter);
                    pendingChapter = null;
                }
                child = guide;
            }
            case TECH -> {
                if (tree == null) {
                    tree = new ResearchScreen(null);
                }
                tree.embed(cx + 2, cy + 2, cw - 4, ch - 2);
                tree.init(minecraft, width, height);
                child = tree;
            }
            case MISSIONS -> panel = missions;
            case PLANETS -> panel = planets;
            case MAP -> {
                panel = map;
                map.setZoom(mapZoom);
            }
        }
        if (panel != null) {
            panel.init(minecraft, this, cx + 6, cy + 4, cw - 12, ch - 6);
        }
    }

    /** Opens the guide page at a chapter (links from the missions page). */
    public void showChapter(ResourceLocation chapter) {
        pendingChapter = chapter;
        show(Tab.GUIDE);
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(g);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        long now = Util.getMillis();
        long ms = elapsed();
        float since = frozenMs >= 0 ? (now - openedAt) / 1000F : ms / 1000F;
        // the tablet rises into place
        float rise = ease(Math.min(1F, ms / 260F));
        g.pose().pushPose();
        g.pose().translate(0, (1 - rise) * 14, 0);

        g.blitSprite(BEZEL, bx, by, bw, bh);
        g.fillGradient(sx, sy, sx + sw, sy + sh, TabletStyle.GLASS_TOP, TabletStyle.GLASS_BOTTOM);
        g.enableScissor(sx, sy + Math.round((1 - rise) * 14), sx + sw, sy + sh);
        drawStars(g, since);
        g.disableScissor();
        drawHeader(g, since);
        if (tab != null) {
            drawTabs(g, mouseX, mouseY, since);
        }
        drawFooter(g);
        g.pose().popPose();

        // the page
        long bootEnd = full() ? FADE_MS : 220;
        if (ms > (full() ? BOOT_MS - 120 : 60)) {
            if (child != null) {
                child.render(g, mouseX, mouseY, partialTick);
            } else if (panel != null) {
                panel.render(g, mouseX, mouseY, partialTick, since);
            }
        }
        // a short fade when changing page; an app opened from a tile grows a frame out of it
        float tabFade = 1F - Math.min(1F, (now - tabSince) / (launchFrom != null ? (float) LAUNCH_MS : 160F));
        if (tabFade > 0) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.fill(cx, cy, cx + cw, cy + ch, TabletStyle.alpha(0xFF02060E, tabFade * 0.85F));
            if (launchFrom != null) {
                drawLaunch(g, 1F - tabFade);
            }
            g.pose().popPose();
        }
        drawPowerOn(g, ms, bootEnd);
        if (tab != null) {
            drawTabTooltip(g, mouseX, mouseY);
        }
    }

    /** The opening frame: a cyan box growing from the tile to the content area, its corners bright. */
    private void drawLaunch(GuiGraphics g, float t) {
        float e = ease(t);
        int[] f = launchFrom;
        int x0 = Math.round(Mth.lerp(e, f[0], cx)), y0 = Math.round(Mth.lerp(e, f[1], cy));
        int x1 = Math.round(Mth.lerp(e, f[0] + f[2], cx + cw)), y1 = Math.round(Mth.lerp(e, f[1] + f[3], cy + ch));
        g.fill(x0, y0, x1, y1, TabletStyle.alpha(0xFF0B2240, 0.55F * (1 - t)));
        TabletStyle.outline(g, x0, y0, x1 - x0, y1 - y0, TabletStyle.alpha(TabletStyle.CYAN, 1 - t * 0.6F));
        Hologram.brackets(g, x0 - 2, y0 - 2, x1 - x0 + 4, y1 - y0 + 4, 6, TabletStyle.alpha(TabletStyle.CYAN_BRIGHT, 1 - t));
    }

    private static float ease(float t) {
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    /** A slow star field: three depths drifting left at different speeds, a few stars in cyan and amber, twinkling. */
    private void drawStars(GuiGraphics g, float seconds) {
        for (float[] s : stars) {
            float speed = 0.004F * s[2];
            float x = (s[0] - seconds * speed) % 1F;
            if (x < 0) {
                x += 1F;
            }
            int px = sx + Math.round(x * sw);
            int py = sy + Math.round(s[1] * sh);
            float tw = 0.55F + 0.45F * Mth.sin(seconds * (1.2F + s[2] * 2F) + s[3]);
            int base = s[4] < 0.08F ? 0xF19A1C : s[4] < 0.22F ? 0x7FE6F2 : 0xFFFFFF;
            int a = Math.round(255 * tw * (0.35F + 0.65F * s[2]));
            g.fill(px, py, px + 1, py + 1, (a << 24) | base);
            if (s[2] > 0.92F) {
                // the nearest stars get a faint cross
                int a2 = a / 4;
                g.fill(px - 1, py, px, py + 1, (a2 << 24) | base);
                g.fill(px + 1, py, px + 2, py + 1, (a2 << 24) | base);
                g.fill(px, py - 1, px + 1, py, (a2 << 24) | base);
                g.fill(px, py + 1, px + 1, py + 2, (a2 << 24) | base);
            }
        }
    }

    private void drawHeader(GuiGraphics g, float seconds) {
        g.fill(sx, sy, sx + sw, sy + HEADER_H, 0xCC06101E);
        g.fill(sx, sy + HEADER_H - 1, sx + sw, sy + HEADER_H, TabletStyle.CYAN_DIM);
        // left: the mission patch dot and the title
        boolean blink = (int) (seconds * 1.6F) % 2 == 0;
        g.fill(sx + 6, sy + 5, sx + 10, sy + 9, blink ? TabletStyle.AMBER_BRIGHT : TabletStyle.AMBER);
        g.drawString(font, Component.translatable("gui.spacebreaker.tablet.header"), sx + 14, sy + 4, TabletStyle.AMBER_BRIGHT, false);
        // right: where you are and the mission clock
        Component right = Component.translatable("gui.spacebreaker.tablet.clock", where(), clock());
        int rw = font.width(right);
        g.drawString(font, right, sx + sw - 8 - rw, sy + 4, TabletStyle.CYAN_BRIGHT, false);
        g.fill(sx + sw - 5, sy + 6, sx + sw - 3, sy + 8, blink ? TabletStyle.GOOD : 0xFF2E6B48);
    }

    private Component where() {
        return whereName();
    }

    /** The world the player is on (or orbiting), or the Earth. */
    static ResourceLocation hereBody() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            Optional<Location> l = Locations.at(mc.level.dimension(), null);
            if (l.isPresent()) {
                return l.get().body();
            }
        }
        return Location.EARTH;
    }

    /** {"DAY n", "hh:mm"} of the mission clock (empty strings without a world). */
    static String[] clockParts() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return new String[]{"", ""};
        }
        long t = mc.level.getDayTime();
        long day = t / 24000L + 1;
        long tod = (t + 6000L) % 24000L;
        int hh = (int) (tod / 1000L), mm = (int) ((tod % 1000L) * 60 / 1000L);
        return new String[]{Component.translatable("gui.spacebreaker.tablet.day").getString().toUpperCase(Locale.ROOT) + " " + day,
                String.format(Locale.ROOT, "%02d:%02d", hh, mm)};
    }

    static Component whereName() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return Component.empty();
        }
        if (mc.level.dimension() == Level.OVERWORLD) {
            return Location.EARTH_SURFACE.name();
        }
        return Locations.at(mc.level.dimension(), null).map(Location::name)
                .orElse(Component.translatable("dimension." + mc.level.dimension().location().getNamespace() + "." + mc.level.dimension().location().getPath()));
    }

    private String clock() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return "";
        }
        long t = mc.level.getDayTime();
        long day = t / 24000L + 1;
        long tod = (t + 6000L) % 24000L;
        int hh = (int) (tod / 1000L), mm = (int) ((tod % 1000L) * 60 / 1000L);
        return String.format(Locale.ROOT, "%s %d · %02d:%02d", Component.translatable("gui.spacebreaker.tablet.day").getString(), day, hh, mm);
    }

    /** Dock slot i: 0 is home, then the apps (with a gap after home). */
    private int tabY(int i) {
        return cy + 4 + i * 26 + (i > 0 ? 6 : 0);
    }

    private boolean overSlot(double mouseX, double mouseY, int i) {
        int x = sx + 3, y = tabY(i);
        return mouseX >= x && mouseX < x + 24 && mouseY >= y && mouseY < y + 24;
    }

    private void drawTabs(GuiGraphics g, int mouseX, int mouseY, float seconds) {
        g.fill(sx, cy, sx + TABS_W, sy + sh - FOOTER_H, 0x9906101E);
        g.fill(sx + TABS_W - 1, cy, sx + TABS_W, sy + sh - FOOTER_H, 0x661A9DB0);
        // home
        {
            int x = sx + 3, y = tabY(0);
            if (overSlot(mouseX, mouseY, 0)) {
                g.fill(x, y, x + 24, y + 24, 0x33FFFFFF);
                TabletStyle.outline(g, x, y, 24, 24, 0x661A9DB0);
            }
            g.blitSprite(HOME_ICON, x + 4, y + 4, 16, 16);
            g.fill(sx + 6, tabY(1) - 4, sx + TABS_W - 6, tabY(1) - 3, 0x661A9DB0);
        }
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            int x = sx + 3, y = tabY(i + 1);
            boolean sel = t == tab;
            boolean hot = overSlot(mouseX, mouseY, i + 1);
            if (sel) {
                float pulse = 0.5F + 0.5F * Mth.sin(seconds * 3F);
                g.fill(x, y, x + 24, y + 24, TabletStyle.alpha(0xFF1A9DB0, 0.30F + 0.15F * pulse));
                g.fill(sx, y, sx + 2, y + 24, TabletStyle.CYAN);
                TabletStyle.outline(g, x, y, 24, 24, TabletStyle.CYAN);
            } else if (hot) {
                g.fill(x, y, x + 24, y + 24, 0x33FFFFFF);
                TabletStyle.outline(g, x, y, 24, 24, 0x661A9DB0);
            }
            g.blitSprite(t.icon, x + 4, y + 4, 16, 16);
            if (t == Tab.MISSIONS && missions.hasNext() && !sel) {
                // amber dot: there is a goal waiting
                g.fill(x + 19, y + 2, x + 22, y + 5, TabletStyle.AMBER_BRIGHT);
            }
        }
    }

    private void drawTabTooltip(GuiGraphics g, int mouseX, int mouseY) {
        if (overSlot(mouseX, mouseY, 0)) {
            g.renderTooltip(font, Component.translatable("gui.spacebreaker.tablet.home_tip"), mouseX, mouseY);
        }
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            if (overSlot(mouseX, mouseY, i + 1)) {
                g.renderTooltip(font, Component.translatable("gui.spacebreaker.tablet.tab_tip", tabs[i].title(), i + 1), mouseX, mouseY);
            }
        }
    }

    private void drawFooter(GuiGraphics g) {
        int y = sy + sh - FOOTER_H;
        g.fill(sx, y, sx + sw, sy + sh, 0xCC06101E);
        g.fill(sx, y, sx + sw, y + 1, 0x661A9DB0);
        Component left = tab == null ? Component.translatable("gui.spacebreaker.tablet.home") : tab.title();
        g.drawString(font, left, sx + 6, y + 2, TabletStyle.CYAN_BRIGHT, false);
        Component hint = Component.translatable(tab == null ? "gui.spacebreaker.tablet.footer" : "gui.spacebreaker.tablet.footer.app");
        g.drawString(font, hint, sx + sw - 6 - font.width(hint), y + 2, TabletStyle.TEXT_FAINT, false);
    }

    /**
     * Power-on: a line of light opens across the glass, boot lines type out, then the page fades in. After the first
     * time in a session only a quick flicker.
     */
    private void drawPowerOn(GuiGraphics g, long ms, long end) {
        if (ms >= end) {
            return;
        }
        if (!full()) {
            float a = 1F - ms / (float) end;
            g.fill(sx, sy, sx + sw, sy + sh, TabletStyle.alpha(0xFF02060E, a));
            return;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        int midY = sy + sh / 2;
        if (ms < LINE_MS) {
            g.fill(sx, sy, sx + sw, sy + sh, 0xFF010309);
            float t = ease(ms / (float) LINE_MS);
            int half = Math.round(sw / 2F * t);
            int c = sx + sw / 2;
            g.fill(c - half, midY - 1, c + half, midY + 1, TabletStyle.CYAN_BRIGHT);
            g.fill(c - half, midY - 3, c + half, midY + 3, TabletStyle.alpha(0xFF3FD6E6, 0.25F));
        } else if (ms < BOOT_MS) {
            float t = (ms - LINE_MS) / (float) (BOOT_MS - LINE_MS);
            // the glass opens from the line
            int open = Math.round(sh / 2F * ease(Math.min(1F, t * 2.2F)));
            g.fill(sx, sy, sx + sw, midY - open, 0xFF010309);
            g.fill(sx, midY + open, sx + sw, sy + sh, 0xFF010309);
            g.fill(sx, sy, sx + sw, sy + sh, TabletStyle.alpha(0xFF02060E, 0.88F));
            // the tablet's mark, a ring of light turning round it, the name and a loading bar
            float logo = ease(Math.min(1F, t * 3F));
            int lx = sx + sw / 2, ly = sy + sh / 2 - 26;
            int ls = Math.round(40 * (0.8F + 0.2F * logo));
            g.setColor(1F, 1F, 1F, logo);
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.blitSprite(MARK, lx - ls / 2, ly - ls / 2, ls, ls);
            g.setColor(1F, 1F, 1F, 1F);
            float spin = ms / 220F;
            for (int k = 0; k < 24; k++) {
                float a = spin + Mth.TWO_PI * k / 24;
                int px = Math.round(lx + 28 * Mth.cos(a)), py = Math.round(ly + 28 * Mth.sin(a));
                int al = Math.round(255 * logo * (k / 24F));
                g.fill(px, py, px + 1, py + 1, (al << 24) | 0x3FD6E6);
            }
            Component name = Component.translatable("gui.spacebreaker.tablet.os");
            g.drawString(font, name, lx - font.width(name) / 2, ly + 30, TabletStyle.alpha(TabletStyle.TEXT, logo), false);
            TabletStyle.bar(g, lx - 50, ly + 43, 100, 2, Math.min(1F, t * 1.15F), TabletStyle.CYAN);
            String[] lines = {"SB-MCT  //  " + Component.translatable("gui.spacebreaker.tablet.boot.0").getString(),
                    Component.translatable("gui.spacebreaker.tablet.boot.1").getString(),
                    Component.translatable("gui.spacebreaker.tablet.boot.2").getString(),
                    Component.translatable("gui.spacebreaker.tablet.boot.3").getString()};
            int shown = (int) (t * (lines.length + 0.99F));
            for (int i = 0; i < Math.min(shown + 1, lines.length); i++) {
                String s = lines[i];
                if (i == shown) {
                    float lt = t * (lines.length + 0.99F) - shown;
                    s = s.substring(0, Math.min(s.length(), Math.round(s.length() * lt)));
                }
                g.drawString(font, s, sx + 10, sy + sh - 52 + i * 10, i == 0 ? TabletStyle.AMBER_BRIGHT : TabletStyle.alpha(TabletStyle.CYAN_BRIGHT, 0.8F), false);
            }
            if (((ms / 120) % 2) == 0) {
                int cursorLine = Math.min(shown, lines.length - 1);
                g.fill(sx + 10, sy + sh - 44 + cursorLine * 10, sx + 15, sy + sh - 43 + cursorLine * 10, TabletStyle.CYAN_BRIGHT);
            }
        } else {
            float a = 1F - (ms - BOOT_MS) / (float) (end - BOOT_MS);
            g.fill(sx, sy, sx + sw, sy + sh, TabletStyle.alpha(0xFF02060E, a * 0.85F));
        }
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ input

    private boolean booting() {
        return elapsed() < (full() ? BOOT_MS - 120 : 60);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (tab != null) {
            if (overSlot(mouseX, mouseY, 0)) {
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.3F, 0.35F));
                goHome();
                return true;
            }
            Tab[] tabs = Tab.values();
            for (int i = 0; i < tabs.length; i++) {
                if (overSlot(mouseX, mouseY, i + 1)) {
                    if (tabs[i] != tab) {
                        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.35F));
                        show(tabs[i]);
                    }
                    return true;
                }
            }
        }
        if (booting()) {
            return true;
        }
        if (child != null) {
            return child.mouseClicked(mouseX, mouseY, button);
        }
        return panel != null && panel.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return child != null && child.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return child != null && child.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (child != null) {
            return child.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        return panel != null && panel.mouseScrolled(mouseX, mouseY, scrollY);
    }

    private boolean typing() {
        return child != null && child.getFocused() instanceof EditBox box && box.isFocused();
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE && !typing()) {
            // an app goes back to the home screen; the home screen closes the tablet
            if (tab != null) {
                goHome();
            } else {
                onClose();
            }
            return true;
        }
        if (!typing() && key >= GLFW.GLFW_KEY_1 && key < GLFW.GLFW_KEY_1 + Tab.values().length) {
            Tab t = Tab.values()[key - GLFW.GLFW_KEY_1];
            if (t != tab) {
                show(t);
            }
            return true;
        }
        if (!typing() && (key == GLFW.GLFW_KEY_0 || key == GLFW.GLFW_KEY_HOME) && tab != null) {
            goHome();
            return true;
        }
        if (child != null) {
            return child.keyPressed(key, scan, mods);
        }
        return panel != null && panel.keyPressed(key, scan, mods);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        return child != null && child.keyReleased(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return child != null && child.charTyped(c, mods);
    }

    @Override
    public void tick() {
        if (child != null) {
            child.tick();
        }
    }

    @Override
    public void removed() {
        if (guide != null) {
            guide.removed();
        }
        missions.close();
        planets.close();
        map.close();
        home.close();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
