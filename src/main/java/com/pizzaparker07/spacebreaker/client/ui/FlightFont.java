package com.pizzaparker07.spacebreaker.client.ui;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

/**
 * The flight-display font (assets/spacebreaker/font/flight.json, drawn by tools/ui/gen_font.py): text in it, and its
 * widths for {@link TextFit} as the game's own font renderer measures them.
 */
public final class FlightFont {
    public static final ResourceLocation ID = Spacebreaker.id("flight");
    public static final Style STYLE = Style.EMPTY.withFont(ID);

    private FlightFont() {
    }

    public static MutableComponent text(String s) {
        return Component.literal(s).withStyle(STYLE);
    }

    public static TextFit.Widths widths(Font font) {
        return s -> font.width(text(s));
    }
}
