package com.pizzaparker07.spacebreaker.client.tablet;

import net.minecraft.client.gui.GuiGraphics;

/**
 * The mission tablet's look in one place: deep blue glass, cyan for information, amber for what wants attention,
 * white text. Every tablet page draws its panels, rules and bars with these.
 */
public final class TabletStyle {
    /** Glass, top and bottom of its gradient. */
    public static final int GLASS_TOP = 0xFF081A33, GLASS_BOTTOM = 0xFF02060E;
    /** Panel fill (a little lighter than the glass) and its edge. */
    public static final int PANEL = 0xC00B2240, PANEL_EDGE = 0xFF1A9DB0;
    public static final int CYAN = 0xFF3FD6E6, CYAN_DIM = 0xFF1A9DB0, CYAN_FAINT = 0x5520B8CC, CYAN_BRIGHT = 0xFF9AF4FB;
    public static final int AMBER = 0xFFF19A1C, AMBER_BRIGHT = 0xFFFFC457;
    public static final int TEXT = 0xFFE8F4F8, TEXT_DIM = 0xFF8FA9B8, TEXT_FAINT = 0xFF56708A;
    public static final int GOOD = 0xFF5FD08A, BAD = 0xFFFF6A5A;

    private TabletStyle() {
    }

    /** A framed panel: translucent fill, cyan edge, small corner ticks. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PANEL);
        outline(g, x, y, w, h, 0x881A9DB0);
        // corner ticks in the bright cyan, like targeting brackets
        int t = 4;
        g.fill(x, y, x + t, y + 1, CYAN);
        g.fill(x, y, x + 1, y + t, CYAN);
        g.fill(x + w - t, y, x + w, y + 1, CYAN);
        g.fill(x + w - 1, y, x + w, y + t, CYAN);
        g.fill(x, y + h - 1, x + t, y + h, CYAN);
        g.fill(x, y + h - t, x + 1, y + h, CYAN);
        g.fill(x + w - t, y + h - 1, x + w, y + h, CYAN);
        g.fill(x + w - 1, y + h - t, x + w, y + h, CYAN);
    }

    public static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** A thin bar: dark track, filled part in {@code color}, a brighter cap at the end of the fill. */
    public static void bar(GuiGraphics g, int x, int y, int w, int h, float fill, int color) {
        g.fill(x, y, x + w, y + h, 0xFF0A1626);
        int f = Math.round(w * Math.max(0F, Math.min(1F, fill)));
        if (f > 0) {
            g.fill(x, y, x + f, y + h, color);
            g.fill(x + f - 1, y, x + f, y + h, 0xFFFFFFFF);
        }
    }

    /** Small caps style label: drawn in the dim cyan, with letter spacing by a space. */
    public static String caps(String s) {
        return s.toUpperCase(java.util.Locale.ROOT);
    }

    /** A number formatted for the game's language (a decimal comma in Turkish, a point in English). */
    public static String num(String format, Object... args) {
        String code = net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected();
        java.util.Locale locale = java.util.Locale.forLanguageTag(code.replace('_', '-'));
        return String.format(locale, format, args);
    }

    /** Colour with a new alpha (0..1). */
    public static int alpha(int color, float a) {
        int al = Math.max(0, Math.min(255, Math.round(((color >>> 24) & 0xFF) * a)));
        return (al << 24) | (color & 0xFFFFFF);
    }
}
