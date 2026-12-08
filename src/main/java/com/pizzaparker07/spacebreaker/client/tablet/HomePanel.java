package com.pizzaparker07.spacebreaker.client.tablet;

import com.pizzaparker07.spacebreaker.client.rocketry.BodyPreview;
import com.pizzaparker07.spacebreaker.content.research.ResearchClientData;
import com.pizzaparker07.spacebreaker.content.research.ResearchTree;
import com.pizzaparker07.spacebreaker.content.rocketry.nav.Location;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * The tablet's home screen: the mission clock large, the five apps as glass tiles, two small widgets (the next goal
 * and the technology count) and, on the right, a hologram of the world you are on, projected from a little base.
 * Behind everything a grid floor slides towards you.
 */
final class HomePanel implements TabletPanel {
    static final int TILE = 32;

    private Minecraft mc;
    private TabletScreen tablet;
    private final MissionsPanel missions;
    private int x, y, w, h;
    private int leftW;
    private int appsY, appGap;
    private int widgetsY, widgetW;

    HomePanel(MissionsPanel missions) {
        this.missions = missions;
    }

    @Override
    public void init(Minecraft mc, TabletScreen tablet, int x, int y, int w, int h) {
        this.mc = mc;
        this.tablet = tablet;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.leftW = Math.round(w * 0.60F);
        int apps = TabletScreen.Tab.values().length;
        this.appGap = Math.max(TILE + 6, Math.min(TILE + 40, (leftW - 20) / apps));
        this.appsY = y + 58;
        this.widgetsY = appsY + TILE + 26;
        this.widgetW = (leftW - 20 - 8) / 2;
    }

    /** Where app {@code i}'s tile is (also the start of the opening animation). */
    int tileX(int i) {
        return x + 12 + i * appGap + (appGap - TILE) / 2;
    }

    int tileY() {
        return appsY;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick, float seconds) {
        Font font = mc.font;
        Hologram.floor(g, x, y, w, h, seconds);
        Hologram.scan(g, x, y, w, h, seconds);

        // the clock, large
        String[] clock = TabletScreen.clockParts();
        g.pose().pushPose();
        g.pose().translate(x + 12, y + 10, 0);
        g.pose().scale(3F, 3F, 1F);
        g.drawString(font, clock[1], 0, 0, TabletStyle.CYAN_BRIGHT, false);
        g.pose().popPose();
        int clockW = font.width(clock[1]) * 3;
        g.drawString(font, clock[0], x + 18 + clockW, y + 12, TabletStyle.AMBER_BRIGHT, false);
        g.drawString(font, TabletScreen.whereName(), x + 18 + clockW, y + 23, TabletStyle.TEXT_DIM, false);
        if (mc.player != null) {
            g.drawString(font, Component.translatable("gui.spacebreaker.tablet.home.hello", mc.player.getName()),
                    x + 12, y + 42, TabletStyle.TEXT, false);
        }

        // the apps
        TabletScreen.Tab[] apps = TabletScreen.Tab.values();
        for (int i = 0; i < apps.length; i++) {
            TabletScreen.Tab t = apps[i];
            int tx = tileX(i), ty = appsY;
            boolean hot = over(mouseX, mouseY, tx, ty, TILE, TILE + 12);
            float lift = hot ? 2 : 0;
            g.pose().pushPose();
            g.pose().translate(0, -lift, 0);
            if (hot) {
                g.fill(tx - 2, ty - 2, tx + TILE + 2, ty + TILE + 2, 0x283FD6E6);
            }
            g.blitSprite(t.app, tx, ty, TILE, TILE);
            g.pose().popPose();
            Component name = t.title();
            int nw = font.width(name);
            g.drawString(font, name, tx + TILE / 2 - nw / 2, ty + TILE + 3, hot ? TabletStyle.TEXT : TabletStyle.TEXT_DIM, false);
            if (t == TabletScreen.Tab.MISSIONS && missions.hasNext()) {
                // a badge: a goal is waiting
                float pulse = 0.5F + 0.5F * Mth.sin(seconds * 3F);
                g.fill(tx + TILE - 7, ty - 1, tx + TILE + 1, ty + 7, TabletStyle.alpha(TabletStyle.AMBER_BRIGHT, 0.7F + 0.3F * pulse));
                g.fill(tx + TILE - 6, ty, tx + TILE, ty + 6, TabletStyle.AMBER);
            }
        }

        // widgets: the next goal and the technology count
        int wy = widgetsY, wh = Math.min(48, y + h - wy - 6);
        if (wh >= 30) {
            int w1x = x + 12, w2x = w1x + widgetW + 8;
            widget(g, w1x, wy, widgetW, wh, over(mouseX, mouseY, w1x, wy, widgetW, wh));
            g.drawString(font, Component.translatable("gui.spacebreaker.tablet.missions.next"), w1x + 6, wy + 5, TabletStyle.AMBER_BRIGHT, false);
            DisplayInfo next = missions.nextDisplay();
            if (next != null) {
                g.renderFakeItem(next.getIcon(), w1x + 6, wy + 17);
                g.drawString(font, font.plainSubstrByWidth(next.getTitle().getString(), widgetW - 34), w1x + 27, wy + 21, TabletStyle.TEXT, false);
            } else {
                g.drawString(font, Component.translatable("gui.spacebreaker.tablet.missions.all_done"), w1x + 6, wy + 21, TabletStyle.GOOD, false);
            }
            TabletStyle.bar(g, w1x + 6, wy + wh - 7, widgetW - 12, 2,
                    missions.doneCount() / (float) missions.roadSize(), TabletStyle.CYAN);

            widget(g, w2x, wy, widgetW, wh, over(mouseX, mouseY, w2x, wy, widgetW, wh));
            g.drawString(font, Component.translatable("gui.spacebreaker.tablet.home.tech"), w2x + 6, wy + 5, TabletStyle.CYAN_BRIGHT, false);
            int known = (int) ResearchTree.all().keySet().stream().filter(ResearchClientData::isKnownOnClient).count();
            int total = ResearchTree.all().size();
            g.pose().pushPose();
            g.pose().translate(w2x + 6, wy + 17, 0);
            g.pose().scale(2F, 2F, 1F);
            g.drawString(font, String.valueOf(known), 0, 0, TabletStyle.TEXT, false);
            g.pose().popPose();
            g.drawString(font, "/ " + total, w2x + 10 + font.width(String.valueOf(known)) * 2, wy + 23, TabletStyle.TEXT_DIM, false);
            TabletStyle.bar(g, w2x + 6, wy + wh - 7, widgetW - 12, 2, total == 0 ? 0 : known / (float) total, TabletStyle.AMBER);
        }

        // the hologram of where you are
        int rx = x + leftW, rw = w - leftW;
        float r = Math.min(rw / 2F - 22, h / 3.2F);
        float gcx = rx + rw / 2F, gcy = y + h * 0.42F;
        hologram(g, TabletScreen.hereBody(), gcx, gcy, r, seconds);
        Component here = Component.translatable("gui.spacebreaker.tablet.home.here");
        int baseY = Math.round(gcy + r + 14);
        g.drawString(font, here, Math.round(gcx - font.width(here) / 2F), baseY + 8, TabletStyle.AMBER_BRIGHT, false);
        Component name = Location.bodyName(TabletScreen.hereBody());
        g.drawString(font, name, Math.round(gcx - font.width(name) / 2F), baseY + 19, TabletStyle.TEXT, false);
    }

    /** The world as a hologram: the block ball inside a wireframe cage, scan lines, a light cone from the base. */
    static void hologram(GuiGraphics g, ResourceLocation body, float cx, float cy, float r, float seconds) {
        float baseY = cy + r + 14;
        // the light cone from the projector
        for (int i = 0; i <= 10; i++) {
            float t = i / 10F;
            Hologram.line(g, cx + (t - 0.5F) * 16, baseY, cx + (t - 0.5F) * 2 * r * 0.95F, cy + r * 0.3F,
                    TabletStyle.alpha(0xFF3FD6E6, 0.10F));
        }
        Hologram.ellipse(g, cx, baseY, 14, 3, TabletStyle.CYAN, 0);
        Hologram.ellipse(g, cx, baseY, 20, 5, TabletStyle.alpha(TabletStyle.CYAN, 0.45F), 3);
        g.fill(Math.round(cx - 10), Math.round(baseY), Math.round(cx + 10), Math.round(baseY + 2), 0xFF1A9DB0);
        // the world, gently bobbing
        float bob = Mth.sin(seconds * 1.3F) * 1.5F;
        float inner = r * 0.5F;
        if (!BodyPreview.draw(g, body, cx, cy + bob, inner, seconds * 0.3F)) {
            g.fill(Math.round(cx - inner), Math.round(cy - inner), Math.round(cx + inner), Math.round(cy + inner), 0x441A9DB0);
        }
        // scan lines across the projected ball only
        for (int dy = -Math.round(r); dy <= Math.round(r); dy += 2) {
            float half = Mth.sqrt(Math.max(0, r * r - dy * dy));
            g.fill(Math.round(cx - half), Math.round(cy + bob + dy), Math.round(cx + half), Math.round(cy + bob + dy) + 1, 0x183FD6E6);
        }
        Hologram.globe(g, cx, cy + bob, r, seconds * 0.25F, 0.35F, 0x3FD6E6);
        // a ring of ticks turning the other way
        int n = 36;
        for (int k = 0; k < n; k++) {
            float a = -seconds * 0.2F + Mth.TWO_PI * k / n;
            float rr = r + 8;
            int px = Math.round(cx + rr * Mth.cos(a)), py = Math.round(cy + bob + rr * 0.3F * Mth.sin(a));
            g.fill(px, py, px + (k % 3 == 0 ? 2 : 1), py + 1, k % 9 == 0 ? TabletStyle.AMBER : 0x993FD6E6);
        }
    }

    private static void widget(GuiGraphics g, int x, int y, int w, int h, boolean hot) {
        TabletStyle.panel(g, x, y, w, h);
        if (hot) {
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x183FD6E6);
        }
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        TabletScreen.Tab[] apps = TabletScreen.Tab.values();
        for (int i = 0; i < apps.length; i++) {
            int tx = tileX(i);
            if (over(mouseX, mouseY, tx, appsY, TILE, TILE + 12)) {
                tablet.launch(apps[i], tx, appsY, TILE, TILE);
                return true;
            }
        }
        int w1x = x + 12, w2x = w1x + widgetW + 8, wh = Math.min(48, y + h - widgetsY - 6);
        if (wh >= 30 && over(mouseX, mouseY, w1x, widgetsY, widgetW, wh)) {
            tablet.launch(TabletScreen.Tab.MISSIONS, w1x, widgetsY, widgetW, wh);
            return true;
        }
        if (wh >= 30 && over(mouseX, mouseY, w2x, widgetsY, widgetW, wh)) {
            tablet.launch(TabletScreen.Tab.TECH, w2x, widgetsY, widgetW, wh);
            return true;
        }
        if (over(mouseX, mouseY, x + leftW, y, w - leftW, h)) {
            // the hologram: open the worlds app on the world you are on
            PlanetsPanel.select(TabletScreen.hereBody());
            tablet.launch(TabletScreen.Tab.PLANETS, x + leftW, y, w - leftW, h);
            return true;
        }
        return false;
    }
}
