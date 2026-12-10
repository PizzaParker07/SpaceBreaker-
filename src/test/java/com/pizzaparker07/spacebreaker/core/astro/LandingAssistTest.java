package com.pizzaparker07.spacebreaker.core.astro;

import com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The landing assist's controller, flown tick by tick (20 a second) as the craft runs it on a surface. */
class LandingAssistTest {
    private static final double TICK = 0.05;

    /** Falls from {@code h0} at {@code v0}; returns {touchdown speed, fastest descent in the last 10 m}. */
    private static double[] fly(double g, double accelMax, double h0, double v0, double chute) {
        double h = h0, v = v0, worstLow = 0;
        for (int i = 0; i < 20_000 && h > 0; i++) {
            double u = ShipRules.landingAssistThrottle(h, v, g, accelMax);
            double up = u * accelMax;
            v += (up - g) * TICK;
            if (chute > 0) {
                double terminal = chute * Math.max(0, 1 - up / g);
                v = Math.max(v, -terminal);
            }
            h += v * TICK;
            if (h < 10) {
                worstLow = Math.max(worstLow, -v);
            }
        }
        return new double[]{-v, worstLow};
    }

    @Test
    void airlessMoonLandsSoftly() {
        // the default craft after the trip down: ~9 t, 120 kN; falling in from the hand-over at 20 m/s
        double[] r = fly(1.62, 120e3 / 9_000, 40, -20, 0);
        assertTrue(r[0] <= 2.0, "touchdown " + r[0] + " m/s");
        assertTrue(r[1] <= ShipRules.ASSIST_DESCENT + 0.2, "too fast near the ground: " + r[1]);
    }

    @Test
    void earthUnderChutesLandsSafely() {
        // a full craft cannot hover on Earth (3.2 m/s² against 9.8): the assist slows the parachute fall, honestly
        double[] r = fly(9.81, 120e3 / 37_000, 40, -8, 8);
        assertTrue(r[0] < 6, "touchdown " + r[0] + " m/s");
        assertTrue(r[0] < 10, "would hurt the crew");
    }

    @Test
    void doesNothingWhenClimbingOrHigh() {
        assertEquals(0, ShipRules.landingAssistThrottle(10, 2, 1.62, 10));
        assertEquals(0, ShipRules.landingAssistThrottle(ShipRules.ASSIST_HEIGHT + 1, -20, 1.62, 10));
        assertEquals(0, ShipRules.landingAssistThrottle(10, -2, 1.62, 0), "no engine, no assist");
        assertTrue(ShipRules.landingAssistThrottle(5, -10, 1.62, 10) == 1, "full thrust when falling fast low down");
    }
}
