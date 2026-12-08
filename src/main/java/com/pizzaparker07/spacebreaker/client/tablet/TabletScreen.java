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
import java.util.Random;

/**
 * The mission tablet: the field guide, the research tree, the next goals and the worlds in one hand-held screen.
 * <p>
 * Space-agency hardware: an aluminium bezel with orange foam corners around deep blue glass. On the glass a slow
 * star field drifts behind everything; a header shows the mission clock and where you are; tabs down the left switch
 * between the pages. Opening it plays a short power-on: a line of light across the glass, a few boot lines, then the
 * page fades in. The guide and the tree are the existing screens, laid out inside the glass ({@code embed}).
 */
public class TabletScreen extends Screen {
    public enum Tab {
        GUIDE("guide"), TECH("tech"), MISSIONS("missions"), PLANETS("planets");

        final String id;
        final ResourceLocation icon;

        Tab(String id) {
            this.id = id;
            this.icon = Spacebreaker.id("tablet/icon_" + id);
        }

        Component title() {
            return Component.translatable("gui.spacebreaker.tablet.tab." + id);
        }
    }

    private static final ResourceLocation BEZEL = Spacebreaker.id("tablet/bezel");
    /** Bezel thickness, tab column width and header height (GUI pixels). */
    private static final int BEZEL_W = 14, TABS_W = 30, HEADER_H = 16, FOOTER_H = 11;
    /** Power-on timing (ms): the light line, the boot text, the page fading in. */
    private static final long LINE_MS = 180, BOOT_MS = 520, FADE_MS = 780;
    /** Remembered between openings. */
    private static Tab lastTab = Tab.GUIDE;
    /** The power-on plays in full only the first time in a play session; afterwards a quick flicker. */
    private static boolean bootedOnce;

    private Tab tab;
    private @Nullable GuideScreen guide;
    private @Nullable ResearchScreen tree;
    private @Nullable Screen child;
    private @Nullable TabletPanel panel;
    private final MissionsPanel missions = new MissionsPanel();
    private final PlanetsPanel planets = new PlanetsPanel();
    private @Nullable ResourceLocation pendingChapter;

    private final long openedAt = Util.getMillis();
    private final boolean fullBoot;
    private long tabSince = Util.getMillis();

    private int bx, by, bw, bh;
    private int sx, sy, sw, sh;
    private int cx, cy, cw, ch;

    private final float[][] stars;

    public TabletScreen(@Nullable Tab tab) {
        super(Component.translatable("item.spacebreaker.guide_book"));
        this.tab = tab == null ? lastTab : tab;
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

    public static void open(@Nullable Tab tab) {
        Minecraft.getInstance().setScreen(new TabletScreen(tab));
    }

    /** Opens the guide page of the tablet at a chapter. */
    public static void openChapter(ResourceLocation chapter) {
        TabletScreen t = new TabletScreen(Tab.GUIDE);
        t.pendingChapter = chapter;
        Minecraft.getInstance().setScreen(t);
    }

    public Tab tab() {
        return tab;
    }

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
        cx = sx + TABS_W;
        cy = sy + HEADER_H;
        cw = sw - TABS_W;
        ch = sh - HEADER_H - FOOTER_H;
        show(tab);
    }

    /** Switches to a page (the guide and the tree keep their state while the tablet is open). */
    public void show(Tab t) {
        if (t != tab) {
            tabSince = Util.getMillis();
        }
        tab = t;
        lastTab = t;
        child = null;
        panel = null;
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
        drawTabs(g, mouseX, mouseY, since);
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
        // a short fade when changing page
        float tabFade = 1F - Math.min(1F, (now - tabSince) / 160F);
        if (tabFade > 0) {
            g.fill(cx, cy, cx + cw, cy + ch, TabletStyle.alpha(0xFF02060E, tabFade * 0.85F));
        }
        drawPowerOn(g, ms, bootEnd);
        drawTabTooltip(g, mouseX, mouseY);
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

    private int tabY(int i) {
        return cy + 6 + i * 30;
    }

    private void drawTabs(GuiGraphics g, int mouseX, int mouseY, float seconds) {
        g.fill(sx, cy, sx + TABS_W, sy + sh - FOOTER_H, 0x9906101E);
        g.fill(sx + TABS_W - 1, cy, sx + TABS_W, sy + sh - FOOTER_H, 0x661A9DB0);
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            int x = sx + 3, y = tabY(i);
            boolean sel = t == tab;
            boolean hot = mouseX >= x && mouseX < x + 24 && mouseY >= y && mouseY < y + 24;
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
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            int x = sx + 3, y = tabY(i);
            if (mouseX >= x && mouseX < x + 24 && mouseY >= y && mouseY < y + 24) {
                g.renderTooltip(font, Component.translatable("gui.spacebreaker.tablet.tab_tip", tabs[i].title(), i + 1), mouseX, mouseY);
            }
        }
    }

    private void drawFooter(GuiGraphics g) {
        int y = sy + sh - FOOTER_H;
        g.fill(sx, y, sx + sw, sy + sh, 0xCC06101E);
        g.fill(sx, y, sx + sw, y + 1, 0x661A9DB0);
        Component left = tab.title().copy().withStyle(s -> s.withColor(TabletStyle.CYAN_BRIGHT));
        g.drawString(font, left, sx + 6, y + 2, TabletStyle.CYAN_BRIGHT, false);
        Component hint = Component.translatable("gui.spacebreaker.tablet.footer");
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
            g.fill(sx, sy, sx + sw, sy + sh, TabletStyle.alpha(0xFF02060E, 0.75F));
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
                g.drawString(font, s, cx + 10, cy + 12 + i * 11, i == 0 ? TabletStyle.AMBER_BRIGHT : TabletStyle.CYAN_BRIGHT, false);
            }
            if (((ms / 120) % 2) == 0) {
                int cursorLine = Math.min(shown, lines.length - 1);
                g.fill(cx + 10, cy + 20 + cursorLine * 11, cx + 15, cy + 21 + cursorLine * 11, TabletStyle.CYAN_BRIGHT);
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
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            int x = sx + 3, y = tabY(i);
            if (mouseX >= x && mouseX < x + 24 && mouseY >= y && mouseY < y + 24) {
                if (tabs[i] != tab) {
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.35F));
                    show(tabs[i]);
                }
                return true;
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
            onClose();
            return true;
        }
        if (!typing() && key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_4) {
            Tab t = Tab.values()[key - GLFW.GLFW_KEY_1];
            if (t != tab) {
                show(t);
            }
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
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
