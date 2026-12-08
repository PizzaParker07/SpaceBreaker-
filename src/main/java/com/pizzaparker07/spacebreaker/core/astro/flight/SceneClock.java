package com.pizzaparker07.spacebreaker.core.astro.flight;

/**
 * A travel scene's own clock: simulated time {@code time} (s) at game tick {@code tick}, then {@code warp} simulated
 * seconds per real second (a tick is 1/20 s).
 */
public record SceneClock(long tick, double time, int warp) {
    public static final double TICK_SECONDS = 0.05;

    public double at(long gameTick) {
        return time + (gameTick - tick) * TICK_SECONDS * warp;
    }

    /** The same clock from {@code gameTick} on at another warp, with no jump in time. */
    public SceneClock rewarp(long gameTick, int newWarp) {
        return new SceneClock(gameTick, at(gameTick), newWarp);
    }
}
