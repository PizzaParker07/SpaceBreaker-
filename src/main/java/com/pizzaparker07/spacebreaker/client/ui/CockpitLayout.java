package com.pizzaparker07.spacebreaker.client.ui;

/**
 * The cockpit displays' layout space, in pixels of the flight font (a line is {@link #LINE} tall). The screens are
 * 6.5 x 4.2 px of the nose model and the warning panel 6.5 x 1.8 px (rocketry's slots); at this scale a capital
 * letter is about a third of a model pixel, readable from the seat. Everything the displays draw is placed in these
 * units, and every label is fitted into its box with {@link TextFit}.
 */
public final class CockpitLayout {
    /** Height of one line of the flight font. */
    public static final float LINE = 12;
    /** A screen's face and the warning panel's face. */
    public static final float SCREEN_W = 266, SCREEN_H = 172, PANEL_W = 266, PANEL_H = 74;
    /** Model pixels per layout pixel (6.5 px of screen across 266 layout pixels). */
    public static final float MODEL_PX = 6.5F / SCREEN_W;

    /** The warning lamps sit two by two: low fuel and landing gear above, landing assist and emergency return below. */
    public static final int LAMP_COLS = 2, LAMP_ROWS = 2;
    public static final float LAMP_GAP = 4, LAMP_ICON = 16, LAMP_PAD = 8;
    public static final float LAMP_W = (PANEL_W - (LAMP_COLS + 1) * LAMP_GAP) / LAMP_COLS;
    public static final float LAMP_H = (PANEL_H - (LAMP_ROWS + 1) * LAMP_GAP) / LAMP_ROWS;
    /** Room for a lamp's label, right of its icon. */
    public static final float LAMP_LABEL_W = LAMP_W - LAMP_ICON - 2 * LAMP_PAD;
    /** Room for a screen's page title (left of the page's own status corner). */
    public static final float TITLE_W = SCREEN_W - 2 * 8 - 60;

    /** The lamps' label keys, in panel order. */
    public static final String[] LAMPS = {"cockpit.spacebreaker.lamp.low_fuel", "cockpit.spacebreaker.lamp.gear",
            "cockpit.spacebreaker.lamp.assist", "cockpit.spacebreaker.lamp.emergency"};
    /** The head-up display's face (6 x 3.4 px of the nose model, at the screens' scale) and its small status labels,
     * which sit under the heading tape in a box a third of its width. */
    public static final float HUD_W = 6F / MODEL_PX, HUD_H = 3.4F / MODEL_PX, HUD_LABEL_W = HUD_W / 3;
    public static final String[] HUD_LABELS = {"cockpit.spacebreaker.hud.free_look"};
    /** The screens' page titles. */
    public static final String[] TITLES = {"cockpit.spacebreaker.page.thrust", "cockpit.spacebreaker.page.flight",
            "cockpit.spacebreaker.page.nav"};

    private CockpitLayout() {
    }
}
