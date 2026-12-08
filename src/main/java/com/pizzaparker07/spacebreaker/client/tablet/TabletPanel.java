package com.pizzaparker07.spacebreaker.client.tablet;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** A tablet page drawn by the tablet itself (missions, planets), laid out in the content area it is given. */
interface TabletPanel {
    void init(Minecraft mc, TabletScreen tablet, int x, int y, int w, int h);

    void render(GuiGraphics g, int mouseX, int mouseY, float partialTick, float seconds);

    default boolean mouseClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    default boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        return false;
    }

    default boolean keyPressed(int key, int scan, int mods) {
        return false;
    }

    /** The tablet is closing or switching away for good. */
    default void close() {
    }
}
