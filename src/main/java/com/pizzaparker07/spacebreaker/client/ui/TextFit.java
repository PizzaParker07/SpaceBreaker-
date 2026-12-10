package com.pizzaparker07.spacebreaker.client.ui;

import java.util.Map;

/**
 * Fits a line of text into a box: as it is when it fits, a little smaller (down to {@link #MIN_SCALE}) when it is
 * slightly too long, otherwise cut short with an ellipsis at the smallest size. Text drawn this way never runs past
 * its box or over a neighbour. Pure arithmetic on a width function, so a test checks it without the game.
 */
public final class TextFit {
    /** How small a label may be drawn before it is shortened instead. */
    public static final float MIN_SCALE = 0.75F;
    public static final String ELLIPSIS = "…";

    /** The width of a string in the font's pixels at scale 1. */
    @FunctionalInterface
    public interface Widths {
        float width(String s);
    }

    /** What to draw: this text at this scale (its width times the scale fits the box). */
    public record Fit(String text, float scale) {
        public boolean shortened() {
            return text.endsWith(ELLIPSIS);
        }
    }

    private TextFit() {
    }

    public static Fit fit(String text, float box, Widths w) {
        float full = w.width(text);
        if (full <= box) {
            return new Fit(text, 1F);
        }
        if (full * MIN_SCALE <= box) {
            return new Fit(text, box / full);
        }
        // cut at the longest prefix (code point boundaries, trailing spaces dropped) that fits with the ellipsis
        int[] cps = text.codePoints().toArray();
        for (int n = cps.length - 1; n >= 0; n--) {
            String head = new String(cps, 0, n).stripTrailing();
            String s = head + ELLIPSIS;
            if (w.width(s) * MIN_SCALE <= box) {
                return new Fit(s, MIN_SCALE);
            }
        }
        return new Fit("", MIN_SCALE);
    }

    /**
     * A width table: each character's advance, as the game measures a bitmap font (tools/ui/gen_font.py writes the
     * flight font's to assets/spacebreaker/ui/flight_widths.json). In the game, {@link FlightFont#widths} asks the font.
     */
    public static Widths table(Map<Integer, Float> advances, float fallback) {
        return s -> {
            float sum = 0;
            for (int cp : s.codePoints().toArray()) {
                sum += advances.getOrDefault(cp, fallback);
            }
            return sum;
        };
    }
}
