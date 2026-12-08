package com.pizzaparker07.spacebreaker.client.hud;

import com.pizzaparker07.spacebreaker.client.tablet.TabletStyle;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * The in-game gauge panels in the mission tablet's language, shared by the suit's helmet HUD and the rover's cabin
 * panel: a glass panel with a cyan edge and corner ticks, rows of icon + thin bar + short value, the same colours for
 * the same meaning (cyan information and oxygen, green good, amber caution, red alarm) and a soft breathing pulse
 * instead of hard blinking. Colours are 0xRRGGBB; alpha is passed separately so a panel can fade as a whole.
 */
public final class TabletHud {
    public static final int TEXT = 0xE8F4F8;
    public static final int TEXT_DIM = 0x8FA9B8;
    public static final int OXYGEN = 0x3FD6E6;
    public static final int GOOD = 0x5FD08A;
    public static final int WARN = 0xF19A1C;
    public static final int ALARM = 0xFF6A5A;
    /** Bar length, row pitch and the panel's inner margin, in GUI pixels. */
    public static final int BAR_W = 41, BAR_H = 4, ROW_H = 11, PAD = 3;

    private TabletHud() {
    }

    public static int argb(int rgb, float alpha) {
        return (Mth.clamp(Math.round(alpha * 255), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    /** 0.35..1, a slow breath (about 1.6 s) for alarms. */
    public static float pulse(float ticks) {
        return 0.675F + 0.325F * Mth.sin(ticks * 0.2F);
    }

    /** The panel behind a block of rows: inner size w x h, drawn from (x, y) with the margin round it. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        g.setColor(1F, 1F, 1F, alpha);
        TabletStyle.panel(g, x, y, w + PAD * 2, h + PAD * 2);
        g.setColor(1F, 1F, 1F, 1F);
    }

    /** The tablet's thin bar: dark track, coloured fill with a white cap at its end. */
    public static void bar(GuiGraphics g, int x, int y, float fill, int rgb, float alpha) {
        g.fill(x, y, x + BAR_W, y + BAR_H, argb(0x0A1626, 0.9F * alpha));
        int w = Math.round(BAR_W * Mth.clamp(fill, 0F, 1F));
        if (w > 0) {
            g.fill(x, y, x + w, y + BAR_H, argb(rgb, alpha));
            g.fill(x + w - 1, y, x + w, y + BAR_H, argb(0xFFFFFF, alpha));
        }
    }

    /** An alarm's soft wash over a bar (between pulses). */
    public static void alarmWash(GuiGraphics g, int x, int y, float alpha) {
        g.fill(x, y, x + BAR_W, y + BAR_H, argb(ALARM, 0.2F * alpha));
    }
}
