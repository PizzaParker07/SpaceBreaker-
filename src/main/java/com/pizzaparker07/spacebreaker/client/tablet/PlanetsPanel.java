package com.pizzaparker07.spacebreaker.client.tablet;

import com.pizzaparker07.spacebreaker.client.rocketry.BodyPreview;
import com.pizzaparker07.spacebreaker.content.rocketry.nav.Location;
import com.pizzaparker07.spacebreaker.content.rocketry.nav.Locations;
import com.pizzaparker07.spacebreaker.content.rocketry.nav.StarMapData;
import com.pizzaparker07.spacebreaker.core.body.CelestialBody;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The worlds page: every world in the catalogue down the left (planets with their moons indented), and the chosen
 * one on the right as a slowly turning ball of blocks with a moon on a dotted orbit, its kind, a line about it and
 * its numbers (gravity, day and night temperature, air) and dangers.
 */
final class PlanetsPanel implements TabletPanel {
    private record Row(ResourceLocation body, int depth) {
    }

    private static @Nullable ResourceLocation selected;

    private final List<Row> rows = new ArrayList<>();
    private Minecraft mc;
    private TabletScreen tablet;
    private int linkX, linkY, linkW;
    private boolean linkShown;
    private int x, y, w, h;
    private int listW;
    private double scroll;

    @Override
    public void init(Minecraft mc, TabletScreen tablet, int x, int y, int w, int h) {
        this.mc = mc;
        this.tablet = tablet;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.listW = Math.min(120, w / 3);
        rows.clear();
        for (ResourceLocation p : StarMapData.planets()) {
            boolean group = StarMapData.COMETS.equals(p) || StarMapData.NEAR_EARTH_ASTEROIDS.equals(p);
            if (!group) {
                rows.add(new Row(p, 0));
            }
            for (ResourceLocation m : StarMapData.moons(p)) {
                rows.add(new Row(m, group ? 0 : 1));
            }
        }
        if (selected == null || rows.stream().noneMatch(r -> r.body().equals(selected))) {
            selected = here();
        }
    }

    /** The world the player is on (or orbiting), or the Earth. */
    private ResourceLocation here() {
        if (mc.level != null) {
            Optional<Location> l = Locations.at(mc.level.dimension(), null);
            if (l.isPresent()) {
                return l.get().body();
            }
        }
        return Location.EARTH;
    }

    private static final int ROW_H = 11;

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick, float seconds) {
        Font font = mc.font;
        // the list
        TabletStyle.panel(g, x, y, listW, h);
        g.enableScissor(x + 1, y + 1, x + listW - 1, y + h - 1);
        int maxScroll = Math.max(0, rows.size() * ROW_H + 6 - h);
        scroll = Mth.clamp(scroll, 0, maxScroll);
        ResourceLocation here = here();
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int ry = y + 4 + i * ROW_H - (int) scroll;
            if (ry < y - ROW_H || ry > y + h) {
                continue;
            }
            boolean sel = r.body().equals(selected);
            boolean hot = mouseX >= x && mouseX < x + listW && mouseY >= ry && mouseY < ry + ROW_H && mouseY >= y && mouseY < y + h;
            if (sel) {
                g.fill(x + 2, ry - 1, x + listW - 2, ry + ROW_H - 1, 0x553FD6E6);
                g.fill(x + 2, ry - 1, x + 4, ry + ROW_H - 1, TabletStyle.CYAN);
            } else if (hot) {
                g.fill(x + 2, ry - 1, x + listW - 2, ry + ROW_H - 1, 0x22FFFFFF);
            }
            String name = Location.bodyName(r.body()).getString();
            int tx = x + 7 + r.depth() * 8;
            if (r.depth() > 0) {
                g.fill(tx - 5, ry + 4, tx - 2, ry + 5, TabletStyle.TEXT_FAINT);
            }
            g.drawString(font, font.plainSubstrByWidth(name, listW - (tx - x) - 12), tx, ry + 1,
                    sel ? TabletStyle.TEXT : r.depth() == 0 ? TabletStyle.CYAN_BRIGHT : TabletStyle.TEXT_DIM, false);
            if (r.body().equals(here)) {
                // you are here
                boolean blink = (int) (seconds * 2) % 2 == 0;
                g.fill(x + listW - 8, ry + 3, x + listW - 5, ry + 6, blink ? TabletStyle.AMBER_BRIGHT : TabletStyle.AMBER);
            }
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int trackH = h - 8;
            int thumb = Math.max(10, trackH * h / (rows.size() * ROW_H + 6));
            int ty = y + 4 + (int) ((trackH - thumb) * (scroll / maxScroll));
            g.fill(x + listW - 3, ty, x + listW - 2, ty + thumb, TabletStyle.CYAN_DIM);
        }

        if (selected == null) {
            return;
        }
        // the chosen world
        int px = x + listW + 8, pw = w - listW - 8;
        Optional<CelestialBody> body = Locations.body(selected);
        int r = Math.max(24, Math.min(58, Math.min(pw / 5, (h - 118) / 2 - 8)));
        int bcx = px + r + 20, bcy = y + r + 18;
        // a faint target ring and a moon on a dotted orbit, the world turning slowly inside
        drawOrbit(g, bcx, bcy, r + 10, seconds);
        if (!BodyPreview.draw(g, selected, bcx, bcy, r, seconds * 0.2F)) {
            disc(g, bcx, bcy, r);
        }
        int tx = px + 2 * r + 46, tw = px + pw - tx;
        g.drawString(font, Location.bodyName(selected).copy().withStyle(s -> s.withBold(true)), tx, y + 8, TabletStyle.TEXT, false);
        Component kind = Component.translatable("gui.spacebreaker.star_map.kind." + body.map(b -> b.type().name()).orElse("TERRESTRIAL").toLowerCase(Locale.ROOT));
        g.drawString(font, kind, tx, y + 20, TabletStyle.AMBER_BRIGHT, false);
        String aboutKey = "gui.spacebreaker.star_map.about." + selected.getPath();
        if (I18n.exists(aboutKey) && tw > 40) {
            List<FormattedCharSequence> lines = font.split(Component.translatable(aboutKey), tw);
            int maxLines = Math.max(2, (2 * r - 34) / 10);
            for (int i = 0; i < Math.min(maxLines, lines.size()); i++) {
                g.drawString(font, lines.get(i), tx, y + 34 + i * 10, TabletStyle.TEXT_DIM, false);
            }
        }
        // a link to the world's chapter in the guide, when it has one
        linkShown = com.pizzaparker07.spacebreaker.client.guide.GuideBook.INSTANCE.chapter(selected) != null;
        if (linkShown) {
            Component link = Component.translatable("gui.spacebreaker.tablet.missions.read");
            linkW = font.width(link) + 10;
            linkX = tx;
            linkY = y + 2 * r + 14;
            boolean hot = mouseX >= linkX && mouseX < linkX + linkW && mouseY >= linkY && mouseY < linkY + 12;
            g.fill(linkX, linkY, linkX + linkW, linkY + 12, hot ? 0x663FD6E6 : 0x331A9DB0);
            TabletStyle.outline(g, linkX, linkY, linkW, 12, TabletStyle.CYAN);
            g.drawString(font, link, linkX + 5, linkY + 2, TabletStyle.CYAN_BRIGHT, false);
        }
        // numbers and dangers
        int statY = y + 2 * r + 36;
        if (body.isPresent()) {
            CelestialBody b = body.get();
            int col = (pw - 8) / 3;
            stat(g, font, px, statY, col, Component.translatable("gui.spacebreaker.tablet.planets.gravity"),
                    String.format(Locale.ROOT, "%.2f g", b.physical().surfaceGravity() / 9.81));
            stat(g, font, px + col + 4, statY, col, Component.translatable("gui.spacebreaker.tablet.planets.temperature"),
                    String.format(Locale.ROOT, "%d / %d °C", Math.round(b.climate().dayTempC()), Math.round(b.climate().nightTempC())));
            double kpa = b.atmosphere().pressureKpa();
            stat(g, font, px + 2 * (col + 4), statY, col, Component.translatable("gui.spacebreaker.tablet.planets.air"),
                    kpa < 0.01 ? Component.translatable("gui.spacebreaker.star_map.hazard.no_air").getString()
                            : kpa < 10 ? String.format(Locale.ROOT, "%.2f kPa", kpa) : String.format(Locale.ROOT, "%.0f kPa", kpa));
            orbitSketch(g, font, px, statY + 28, pw, 36, b, seconds);
            int chipX = px, chipY = statY + 70;
            for (StarMapData.Hazard hz : StarMapData.hazards(b)) {
                Component c = Component.translatable(hz.key());
                int cw = font.width(c) + 8;
                if (chipX + cw > px + pw) {
                    chipX = px;
                    chipY += 14;
                }
                g.fill(chipX, chipY, chipX + cw, chipY + 11, 0x55FF6A5A);
                TabletStyle.outline(g, chipX, chipY, cw, 11, 0xCCFF8A6A);
                g.drawString(font, c, chipX + 4, chipY + 2, 0xFFFFD0C8, false);
                chipX += cw + 4;
            }
        }
    }

    private static final double KM_PER_AU = 149_597_870.7;

    /**
     * A small orbit sketch: the Sun on the left, a line out to the far planets with a tick for each, and this world
     * (or the planet it circles) on it, with its distance from the Sun, its day and its year.
     */
    private void orbitSketch(GuiGraphics g, Font font, int x, int y, int w, int hh, CelestialBody b, float seconds) {
        TabletStyle.panel(g, x, y, w, hh);
        ResourceLocation sys = StarMapData.system(selected);
        CelestialBody around = Locations.body(sys).filter(p -> p.orbit().semiMajorAxisKm() > 0).orElse(b);
        double au = around.orbit().semiMajorAxisKm() / KM_PER_AU;
        // the line from the Sun, log scale 0.3 .. 60 AU
        int lx0 = x + 14, lx1 = x + w - 10, ly = y + 12;
        MapPanel.disc(g, lx0, ly, 4F, TabletStyle.AMBER_BRIGHT);
        g.fill(lx0 + 6, ly, lx1, ly + 1, 0x553FD6E6);
        for (ResourceLocation p : StarMapData.planets()) {
            Optional<CelestialBody> pb = Locations.body(p);
            if (pb.isEmpty() || pb.get().orbit().semiMajorAxisKm() <= 0) {
                continue;
            }
            int tx = lineX(pb.get().orbit().semiMajorAxisKm() / KM_PER_AU, lx0 + 8, lx1);
            g.fill(tx, ly - 2, tx + 1, ly + 3, 0x881A9DB0);
        }
        if (au > 0) {
            int wx = lineX(au, lx0 + 8, lx1);
            boolean blink = (int) (seconds * 2) % 2 == 0;
            MapPanel.disc(g, wx, ly, 2.5F, TabletStyle.CYAN_BRIGHT);
            Hologram.brackets(g, wx - 5, ly - 5, 11, 11, 3, blink ? TabletStyle.CYAN : TabletStyle.CYAN_DIM);
        }
        // the numbers
        String dist = au > 0 ? String.format(Locale.ROOT, "%.2f", au) : "—";
        double dayH = b.rotation().dayLengthHours();
        String day = b.rotation().tidallyLocked() && b.orbit().periodDays() > 0
                ? days(b.orbit().periodDays()) : Math.abs(dayH) >= 48 ? days(Math.abs(dayH) / 24) : String.format(Locale.ROOT, "%.1f h", Math.abs(dayH));
        String year = around.orbit().periodDays() > 0 ? days(around.orbit().periodDays()) : "—";
        Component line = Component.translatable("gui.spacebreaker.tablet.planets.orbit", dist, day, year);
        g.drawString(font, font.plainSubstrByWidth(line.getString(), w - 12), x + 6, y + hh - 13, TabletStyle.TEXT_DIM, false);
    }

    private static String days(double d) {
        return d >= 1000 ? String.format(Locale.ROOT, "%.1f %s", d / 365.25, I18n.get("gui.spacebreaker.tablet.planets.years"))
                : String.format(Locale.ROOT, d < 10 ? "%.1f %s" : "%.0f %s", d, I18n.get("gui.spacebreaker.tablet.planets.days"));
    }

    private static int lineX(double au, int x0, int x1) {
        double f = Math.log(Math.max(0.3, au) / 0.3) / Math.log(60 / 0.3);
        return x0 + (int) Math.round((x1 - x0) * Math.min(1, f));
    }

    private static void stat(GuiGraphics g, Font font, int x, int y, int w, Component label, String value) {
        TabletStyle.panel(g, x, y, w, 24);
        g.drawString(font, label, x + 5, y + 3, TabletStyle.TEXT_FAINT, false);
        g.drawString(font, value, x + 5, y + 13, TabletStyle.CYAN_BRIGHT, false);
    }

    /** A dotted orbit ring with a small moon going round it, slightly tilted. */
    private static void drawOrbit(GuiGraphics g, int cx, int cy, int r, float seconds) {
        for (int i = 0; i < 72; i += 2) {
            double a = i / 72.0 * Math.PI * 2;
            int px = cx + (int) Math.round(Math.cos(a) * r);
            int py = cy + (int) Math.round(Math.sin(a) * r * 0.35);
            g.fill(px, py, px + 1, py + 1, 0x663FD6E6);
        }
        double a = seconds * 0.6;
        int mx = cx + (int) Math.round(Math.cos(a) * r);
        int my = cy + (int) Math.round(Math.sin(a) * r * 0.35);
        if (Math.sin(a) > -0.2 || Math.abs(Math.cos(a)) > 0.6) {
            g.fill(mx - 1, my - 1, mx + 2, my + 2, 0xFFFFC457);
        }
        // targeting brackets round the ball
        int b = r + 14, t = 6;
        g.fill(cx - b, cy - b, cx - b + t, cy - b + 1, TabletStyle.CYAN_DIM);
        g.fill(cx - b, cy - b, cx - b + 1, cy - b + t, TabletStyle.CYAN_DIM);
        g.fill(cx + b - t, cy + b - 1, cx + b, cy + b, TabletStyle.CYAN_DIM);
        g.fill(cx + b - 1, cy + b - t, cx + b, cy + b, TabletStyle.CYAN_DIM);
    }

    /** The classic smooth style: a plain shaded disc. */
    private static void disc(GuiGraphics g, int cx, int cy, int r) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt(r * r - dy * dy);
            float shade = 0.45F + 0.4F * (1F - (dy + r) / (2F * r));
            int c = 0xFF000000 | (Math.round(0x3F * shade) << 16) | (Math.round(0xD6 * shade) << 8) | Math.round(0xE6 * shade);
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, c);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (linkShown && selected != null && mouseX >= linkX && mouseX < linkX + linkW && mouseY >= linkY && mouseY < linkY + 12) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.35F));
            tablet.showChapter(selected);
            return true;
        }
        if (mouseX >= x && mouseX < x + listW && mouseY >= y && mouseY < y + h) {
            int i = (int) ((mouseY - y - 4 + scroll + 1) / ROW_H);
            if (i >= 0 && i < rows.size()) {
                selected = rows.get(i).body();
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.8F, 0.25F));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        if (mouseX >= x && mouseX < x + listW) {
            scroll -= scrollY * ROW_H * 2;
            return true;
        }
        return false;
    }

    /** For the showcase: pick a world. */
    static void select(ResourceLocation body) {
        selected = body;
    }
}
