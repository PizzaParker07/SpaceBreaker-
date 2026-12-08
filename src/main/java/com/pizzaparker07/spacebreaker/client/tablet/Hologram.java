package com.pizzaparker07.spacebreaker.client.tablet;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * Holographic drawing for the tablet: thin cyan light on the dark glass. A perspective grid floor that slides
 * towards you, a slow scan band, and wireframe globes made of latitude and longitude lines. Everything is drawn with
 * one-pixel fills, so it stays sharp at any GUI scale.
 */
final class Hologram {
    private Hologram() {
    }

    /** A one-pixel line (fills along the longer axis). */
    static void line(GuiGraphics g, float x0, float y0, float x1, float y1, int color) {
        float dx = x1 - x0, dy = y1 - y0;
        int n = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy))));
        for (int i = 0; i <= n; i++) {
            int x = Math.round(x0 + dx * i / n), y = Math.round(y0 + dy * i / n);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    /**
     * The grid floor in the lower part of an area: lines run to a vanishing point on the horizon, cross lines slide
     * towards the viewer. Fades out towards the horizon.
     */
    static void floor(GuiGraphics g, int x, int y, int w, int h, float seconds) {
        int horizon = y + Math.round(h * 0.50F);
        int bottom = y + h;
        float vx = x + w / 2F;
        // the glow on the horizon
        g.fillGradient(x, horizon - 10, x + w, horizon + 1, 0x001A9DB0, 0x221A9DB0);
        // lines to the vanishing point
        int spokes = 22;
        for (int i = -spokes; i <= spokes; i++) {
            float bx = vx + i * (w / (float) spokes) * 1.6F;
            float x0 = vx, y0 = horizon;
            // clip to the area: step along and skip points outside
            float dx = bx - x0, dy = bottom - y0;
            int n = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
            for (int k = 0; k <= n; k++) {
                float t = k / (float) n;
                int px = Math.round(x0 + dx * t), py = Math.round(y0 + dy * t);
                if (px < x || px >= x + w) {
                    continue;
                }
                int a = Math.round(10 + 60 * t);
                g.fill(px, py, px + 1, py + 1, (a << 24) | 0x3FD6E6);
            }
        }
        // cross lines, spaced by perspective and sliding forward
        float slide = (seconds * 0.35F) % 1F;
        for (int i = 0; i < 12; i++) {
            float z = (i + 1 - slide) / 12F; // 0 near the horizon .. 1 near the viewer
            float depth = z * z;
            int py = horizon + Math.round((bottom - horizon) * depth);
            if (py <= horizon || py >= bottom) {
                continue;
            }
            int a = Math.round(8 + 70 * depth);
            g.fill(x, py, x + w, py + 1, (a << 24) | 0x3FD6E6);
        }
    }

    /** A soft band of light sliding down the area, as if the glass were being refreshed. */
    static void scan(GuiGraphics g, int x, int y, int w, int h, float seconds) {
        float t = (seconds * 0.12F) % 1F;
        int by = y + Math.round(t * (h + 40)) - 20;
        int top = Math.max(y, by - 18), bot = Math.min(y + h, by);
        if (bot > top) {
            g.fillGradient(x, top, x + w, bot, 0x003FD6E6, 0x163FD6E6);
        }
        if (by >= y && by < y + h) {
            g.fill(x, by, x + w, by + 1, 0x303FD6E6);
        }
    }

    /** Horizontal scan lines over an area (a projected image). */
    static void scanLines(GuiGraphics g, int x, int y, int w, int h, int color) {
        for (int yy = y; yy < y + h; yy += 2) {
            g.fill(x, yy, x + w, yy + 1, color);
        }
    }

    /**
     * A wireframe globe: meridians and parallels, the near side bright, the far side faint.
     *
     * @param spin turn about the axis (radians)
     * @param tilt the axis leaning towards the viewer (radians)
     */
    static void globe(GuiGraphics g, float cx, float cy, float r, float spin, float tilt, int rgb) {
        float ct = Mth.cos(tilt), st = Mth.sin(tilt);
        int steps = Math.max(48, Math.round(r * 3));
        // meridians
        for (int m = 0; m < 12; m++) {
            float lon = spin + m * Mth.PI / 6F;
            for (int k = 0; k <= steps; k++) {
                float lat = -Mth.HALF_PI + Mth.PI * k / steps;
                plot(g, cx, cy, r, lat, lon, ct, st, rgb);
            }
        }
        // parallels
        for (int p = -2; p <= 2; p++) {
            float lat = p * Mth.PI / 6F;
            int n = Math.max(32, Math.round(steps * 2 * Mth.cos(lat)));
            for (int k = 0; k < n; k++) {
                float lon = spin + Mth.TWO_PI * k / n;
                plot(g, cx, cy, r, lat, lon, ct, st, rgb);
            }
        }
        // the limb
        int n = Math.round(r * 7);
        for (int k = 0; k < n; k++) {
            float a = Mth.TWO_PI * k / n;
            int px = Math.round(cx + r * Mth.cos(a)), py = Math.round(cy + r * Mth.sin(a));
            g.fill(px, py, px + 1, py + 1, 0xC0000000 | rgb);
        }
    }

    private static void plot(GuiGraphics g, float cx, float cy, float r, float lat, float lon, float ct, float st, int rgb) {
        float x = Mth.cos(lat) * Mth.sin(lon);
        float y = -Mth.sin(lat);
        float z = Mth.cos(lat) * Mth.cos(lon);
        // tilt the axis towards the viewer
        float y2 = y * ct - z * st;
        float z2 = y * st + z * ct;
        int px = Math.round(cx + x * r), py = Math.round(cy + y2 * r);
        int a = z2 >= 0 ? Math.round(110 + 90 * z2) : Math.round(26 + 20 * (1 + z2));
        g.fill(px, py, px + 1, py + 1, (a << 24) | rgb);
    }

    /** An ellipse outline (an orbit seen at a slant); {@code dash} > 0 leaves gaps. */
    static void ellipse(GuiGraphics g, float cx, float cy, float rx, float ry, int color, int dash) {
        int n = Math.max(24, Math.round((rx + ry) * 3.2F));
        for (int k = 0; k < n; k++) {
            if (dash > 0 && (k / dash) % 2 == 1) {
                continue;
            }
            float a = Mth.TWO_PI * k / n;
            int px = Math.round(cx + rx * Mth.cos(a)), py = Math.round(cy + ry * Mth.sin(a));
            g.fill(px, py, px + 1, py + 1, color);
        }
    }

    /** Four corner brackets round a box (a target lock). */
    static void brackets(GuiGraphics g, int x, int y, int w, int h, int len, int color) {
        g.fill(x, y, x + len, y + 1, color);
        g.fill(x, y, x + 1, y + len, color);
        g.fill(x + w - len, y, x + w, y + 1, color);
        g.fill(x + w - 1, y, x + w, y + len, color);
        g.fill(x, y + h - 1, x + len, y + h, color);
        g.fill(x, y + h - len, x + 1, y + h, color);
        g.fill(x + w - len, y + h - 1, x + w, y + h, color);
        g.fill(x + w - 1, y + h - len, x + w, y + h, color);
    }
}
