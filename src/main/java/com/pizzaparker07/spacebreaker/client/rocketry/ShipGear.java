package com.pizzaparker07.spacebreaker.client.rocketry;

import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import net.minecraft.util.Mth;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * A craft's landing gear as drawn: it follows {@link ShipEntity#gearDown()} over about a second and a half, so the
 * legs fold up after take-off and come down on the approach rather than jumping.
 */
final class ShipGear {
    /** Per craft: the amount down at the last tick, now, and the tick it was worked out at. */
    private static final class State {
        float before, now = -1;
        int tick = Integer.MIN_VALUE;
    }

    private static final Map<ShipEntity, State> STATES = new WeakHashMap<>();
    /** How much the gear moves per tick. */
    private static final float STEP = 1 / 30F;

    private ShipGear() {
    }

    /** How far down the gear is, 0 (up) .. 1 (down). */
    static float amount(ShipEntity ship, float partialTick) {
        if (ship.designTag().isEmpty()) {
            return 1;   // not a built craft (a parked preview): legs shown as drawn
        }
        State s = STATES.computeIfAbsent(ship, k -> new State());
        float target = ship.gearDown() ? 1 : 0;
        if (s.now < 0) {
            s.now = s.before = target;   // first seen: as it is, no animation
            s.tick = ship.tickCount;
        }
        while (s.tick < ship.tickCount) {
            s.before = s.now;
            s.now += Mth.clamp(target - s.now, -STEP, STEP);
            s.tick++;
            if (ship.tickCount - s.tick > 60) {
                s.tick = ship.tickCount;   // a long gap (out of sight): catch up at once
                s.before = s.now = target;
            }
        }
        float k = Mth.lerp(partialTick, s.before, s.now);
        return k * k * (3 - 2 * k);   // smooth at both ends
    }
}
