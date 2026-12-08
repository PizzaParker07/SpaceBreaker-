package com.pizzaparker07.spacebreaker.client.tablet;

import com.pizzaparker07.spacebreaker.content.rocketry.nav.Location;
import com.pizzaparker07.spacebreaker.content.rocketry.nav.Locations;
import com.pizzaparker07.spacebreaker.content.rocketry.nav.StarMapData;
import com.pizzaparker07.spacebreaker.core.astro.BodyAdapter;
import com.pizzaparker07.spacebreaker.core.body.CelestialBody;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * The map app: the solar system as a hologram on a tilted plane. The sun in the middle, every planet on its orbit
 * where it is right now (the same clock the sky uses), the asteroid belt as a ring of dust. Distances are squeezed
 * (logarithmic) so the inner planets and the far ones both fit. Your world is marked; click any world to open it in
 * the worlds app. The mouse wheel zooms.
 */
final class MapPanel implements TabletPanel {
    private record Dot(ResourceLocation body, double au, double angle, float size, int moons) {
    }

    private static final double KM_PER_AU = 149_597_870.7;
    /** How flat the orbit plane looks (1 = seen from straight above). */
    private static final float TILT = 0.46F;

    private final List<Dot> dots = new ArrayList<>();
    private final float[][] dust;
    private Minecraft mc;
    private TabletScreen tablet;
    private int x, y, w, h;
    private double minAu = 0.3, maxAu = 50;
    private float zoom = 1F;
    private @Nullable Dot hover;

    MapPanel() {
        Random r = new Random(0xBE17L);
        dust = new float[260][];
        for (int i = 0; i < dust.length; i++) {
            // distance (AU), angle, brightness
            dust[i] = new float[]{2.15F + r.nextFloat() * 1.15F, r.nextFloat() * Mth.TWO_PI, r.nextFloat()};
        }
    }

    @Override
    public void init(Minecraft mc, TabletScreen tablet, int x, int y, int w, int h) {
        this.mc = mc;
        this.tablet = tablet;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        refresh();
    }

    private void refresh() {
        dots.clear();
        double t = mc.level == null ? 0 : BodyAdapter.simTime(mc.level);
        double lo = Double.MAX_VALUE, hi = 0;
        for (ResourceLocation p : StarMapData.planets()) {
            if (StarMapData.COMETS.equals(p) || StarMapData.NEAR_EARTH_ASTEROIDS.equals(p)) {
                continue;
            }
            Optional<CelestialBody> b = Locations.body(p);
            if (b.isEmpty() || b.get().orbit().semiMajorAxisKm() <= 0) {
                continue;
            }
            CelestialBody.Orbit o = b.get().orbit();
            double au = o.semiMajorAxisKm() / KM_PER_AU;
            double days = t / 86400.0;
            double mean = Math.toRadians(o.meanAnomalyDeg() + o.argumentPeriapsisDeg() + o.longitudeAscendingNodeDeg())
                    + (o.periodDays() > 0 ? Mth.TWO_PI * days / o.periodDays() : 0);
            float size = Mth.clamp((float) (Math.log10(Math.max(100, b.get().physical().radiusKm())) - 2) * 2.2F, 1.5F, 5F);
            dots.add(new Dot(p, au, mean, size, StarMapData.moons(p).size()));
            lo = Math.min(lo, au);
            hi = Math.max(hi, au);
        }
        if (!dots.isEmpty()) {
            minAu = lo * 0.8;
            maxAu = hi * 1.05;
        }
    }

    private float cx() {
        return x + w * 0.58F;
    }

    private float cy() {
        return y + h * 0.54F;
    }

    /** Screen radius of a distance from the sun (log scale between the innermost and outermost orbit). */
    private float radius(double au) {
        float rMax = Math.min(w * 0.42F, h * 0.46F / TILT) * zoom;
        float rMin = 20 * zoom;
        double f = Math.log(au / minAu) / Math.log(maxAu / minAu);
        return (float) (rMin + (rMax - rMin) * Math.max(0, f));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick, float seconds) {
        Font font = mc.font;
        if (mc.level != null && ((int) (seconds * 4)) % 20 == 0) {
            refresh();
        }
        g.enableScissor(x, y, x + w, y + h);
        Hologram.scan(g, x, y, w, h, seconds);
        float cx = cx(), cy = cy();
        // the plane: faint spokes from the sun
        for (int k = 0; k < 12; k++) {
            float a = Mth.TWO_PI * k / 12;
            float r = radius(maxAu);
            Hologram.line(g, cx, cy, cx + r * Mth.cos(a), cy + r * TILT * Mth.sin(a), 0x141A9DB0);
        }
        // the belt
        for (float[] d : dust) {
            float r = radius(d[0]);
            float a = d[1] + seconds * 0.01F;
            int px = Math.round(cx + r * Mth.cos(a)), py = Math.round(cy + r * TILT * Mth.sin(a));
            g.fill(px, py, px + 1, py + 1, TabletStyle.alpha(0xFF8FA9B8, 0.25F + 0.45F * d[2]));
        }
        ResourceLocation here = StarMapData.system(TabletScreen.hereBody());
        // orbits
        hover = null;
        double best = 8 * 8;
        for (Dot d : dots) {
            float r = radius(d.au());
            boolean mine = d.body().equals(here);
            Hologram.ellipse(g, cx, cy, r, r * TILT, mine ? 0xAA3FD6E6 : 0x553FD6E6, mine ? 0 : 0);
            float px = cx + r * Mth.cos((float) d.angle()), py = cy + r * TILT * Mth.sin((float) d.angle());
            double dd = (mouseX - px) * (mouseX - px) + (mouseY - py) * (mouseY - py);
            if (dd < best) {
                best = dd;
                hover = d;
            }
        }
        // the sun
        float pulse = 0.5F + 0.5F * Mth.sin(seconds * 2F);
        for (int i = 5; i >= 1; i--) {
            int rr = Math.round((5 + i * 2.5F) * Math.min(1.4F, zoom));
            Hologram.ellipse(g, cx, cy, rr, rr, TabletStyle.alpha(TabletStyle.AMBER, 0.08F * (6 - i) * (0.7F + 0.3F * pulse)), 0);
        }
        disc(g, cx, cy, 4.5F, 0xFFFFC457);
        disc(g, cx, cy, 2.5F, 0xFFFFF0C2);
        // the worlds, far side first so near ones draw over them
        List<Dot> order = new ArrayList<>(dots);
        order.sort((a, b) -> Float.compare(Mth.sin((float) a.angle()), Mth.sin((float) b.angle())));
        for (Dot d : order) {
            float r = radius(d.au());
            float px = cx + r * Mth.cos((float) d.angle()), py = cy + r * TILT * Mth.sin((float) d.angle());
            boolean hot = d == hover;
            // a drop line to the plane gives the dot a little height
            g.fill(Math.round(px), Math.round(py - 6), Math.round(px) + 1, Math.round(py), 0x553FD6E6);
            float s = d.size() * (hot ? 1.3F : 1F);
            disc(g, px, py - 6, s, hot ? TabletStyle.CYAN_BRIGHT : TabletStyle.CYAN);
            disc(g, px - s * 0.3F, py - 6 - s * 0.3F, s * 0.4F, 0xFFE8FEFF);
            for (int m = 0; m < Math.min(4, d.moons()); m++) {
                float a = seconds * (0.8F + m * 0.3F) + m * 1.7F;
                float mr = s + 3 + m * 1.5F;
                int mx = Math.round(px + mr * Mth.cos(a)), my = Math.round(py - 6 + mr * 0.5F * Mth.sin(a));
                g.fill(mx, my, mx + 1, my + 1, 0xAA9AF4FB);
            }
            if (d.body().equals(here)) {
                boolean blink = (int) (seconds * 2) % 2 == 0;
                int b = Math.round(s) + 4;
                Hologram.brackets(g, Math.round(px) - b, Math.round(py - 6) - b, 2 * b + 1, 2 * b + 1, 3,
                        blink ? TabletStyle.AMBER_BRIGHT : TabletStyle.AMBER);
            }
            Component name = Location.bodyName(d.body());
            int nw = font.width(name);
            boolean label = hot || d.body().equals(here) || zoom >= 1.4F || r > radius(maxAu) * 0.35F;
            if (label) {
                int lx = Math.round(px - nw / 2F), ly = Math.round(py + 2);
                if (hot) {
                    g.fill(lx - 2, ly - 1, lx + nw + 2, ly + 9, 0xCC06101E);
                }
                g.drawString(font, name, lx, ly, hot ? TabletStyle.TEXT : d.body().equals(here) ? TabletStyle.AMBER_BRIGHT : TabletStyle.TEXT_DIM, false);
            }
        }
        g.disableScissor();

        // the legend
        int lw = 22 + Math.max(font.width(Component.translatable("gui.spacebreaker.tablet.map.you")),
                Math.max(font.width(Component.translatable("gui.spacebreaker.tablet.map.world")),
                        font.width(Component.translatable("gui.spacebreaker.tablet.map.scale"))));
        TabletStyle.panel(g, x + 4, y + 4, lw, 56);
        g.drawString(font, Component.translatable("gui.spacebreaker.tablet.map.title"), x + 10, y + 9, TabletStyle.CYAN_BRIGHT, false);
        legendDot(g, x + 12, y + 25, TabletStyle.AMBER_BRIGHT);
        g.drawString(font, Component.translatable("gui.spacebreaker.tablet.map.you"), x + 20, y + 22, TabletStyle.TEXT_DIM, false);
        legendDot(g, x + 12, y + 36, TabletStyle.CYAN);
        g.drawString(font, Component.translatable("gui.spacebreaker.tablet.map.world"), x + 20, y + 33, TabletStyle.TEXT_DIM, false);
        g.drawString(font, Component.translatable("gui.spacebreaker.tablet.map.scale"), x + 10, y + 47, TabletStyle.TEXT_FAINT, false);
        Component hint = Component.translatable("gui.spacebreaker.tablet.map.hint");
        g.drawString(font, hint, x + w - font.width(hint) - 4, y + h - 10, TabletStyle.TEXT_FAINT, false);
        if (hover != null) {
            g.renderTooltip(font, List.of(Location.bodyName(hover.body()),
                    Component.translatable("gui.spacebreaker.tablet.map.au", String.format(java.util.Locale.ROOT, "%.2f", hover.au()))
                            .withStyle(net.minecraft.ChatFormatting.GRAY)), Optional.empty(), mouseX, mouseY);
        }
    }

    private static void legendDot(GuiGraphics g, int x, int y, int color) {
        g.fill(x - 2, y - 2, x + 2, y + 2, color);
    }

    /** A filled disc of radius r. */
    static void disc(GuiGraphics g, float cx, float cy, float r, int color) {
        int ir = (int) Math.ceil(r);
        for (int dy = -ir; dy <= ir; dy++) {
            float half = Mth.sqrt(Math.max(0, r * r - dy * dy));
            if (half <= 0.2F) {
                continue;
            }
            g.fill(Math.round(cx - half), Math.round(cy + dy), Math.round(cx + half), Math.round(cy + dy) + 1, color);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (hover != null && button == 0) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.4F, 0.35F));
            PlanetsPanel.select(hover.body());
            float r = radius(hover.au());
            int px = Math.round(cx() + r * Mth.cos((float) hover.angle())), py = Math.round(cy() + r * TILT * Mth.sin((float) hover.angle()));
            tablet.launch(TabletScreen.Tab.PLANETS, px - 6, py - 12, 12, 12);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        zoom = Mth.clamp(zoom * (scrollY > 0 ? 1.15F : 1 / 1.15F), 0.6F, 3F);
        return true;
    }

    /** For the showcase. */
    void setZoom(float z) {
        zoom = z;
    }
}
