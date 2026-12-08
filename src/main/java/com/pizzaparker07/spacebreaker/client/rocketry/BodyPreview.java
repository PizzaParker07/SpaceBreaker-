package com.pizzaparker07.spacebreaker.client.rocketry;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * A world drawn as a small turning ball of blocks on any GUI, in the player's planet style (the star map's look).
 * Public entry for other screens (the mission tablet's planets page); the drawing stays in {@link BodyLook}.
 */
public final class BodyPreview {
    private BodyPreview() {
    }

    /**
     * Draws the body centred at (cx, cy) with radius r, turned by {@code spin} (radians).
     *
     * @return false when the classic smooth style is chosen (nothing drawn; the caller shows its own disc)
     */
    public static boolean draw(GuiGraphics g, ResourceLocation body, float cx, float cy, float r, float spin) {
        return BodyLook.drawFlat(g, body, cx, cy, r, spin);
    }
}
