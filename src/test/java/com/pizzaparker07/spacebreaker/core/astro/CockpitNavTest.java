package com.pizzaparker07.spacebreaker.core.astro;

import com.pizzaparker07.spacebreaker.core.astro.flight.CockpitNav;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CockpitNavTest {
    private static final Vec3 Z = new Vec3(0, 0, 1);

    @Test
    void nearestPointOfTheRingIsBelowTheCraft() {
        Vec3 p = CockpitNav.nearestOnRing(new Vec3(3, 4, 50), Z, 10);
        assertEquals(6, p.x(), 1e-9);
        assertEquals(8, p.y(), 1e-9);
        assertEquals(0, p.z(), 1e-9);
        // straight over the pole: still a point of the ring
        assertEquals(10, CockpitNav.nearestOnRing(new Vec3(0, 0, 5), Z, 10).length(), 1e-9);
    }

    @Test
    void ringPointsMoveProgradeAtCircularSpeed() {
        Vec3 v = CockpitNav.ringVelocity(new Vec3(4, 0, 0), Z, 16);
        assertEquals(0, v.x(), 1e-12);
        assertEquals(2, v.y(), 1e-12);
    }

    @Test
    void closingIsPositiveTowardsTheTarget() {
        Vec3 to = new Vec3(100, 0, 0);
        assertEquals(5, CockpitNav.closing(to, new Vec3(5, 3, 0)), 1e-12);
        assertEquals(-5, CockpitNav.closing(to, new Vec3(-5, 0, 0)), 1e-12);
        assertEquals(0, CockpitNav.closing(Vec3.ZERO, new Vec3(5, 0, 0)), 1e-12);
    }

    @Test
    void attitudeAgainstTheOrbit() {
        // over +x, moving along +y: r × v points along +z
        Vec3 r = new Vec3(7e6, 0, 0), v = new Vec3(0, 7600, 0);
        assertAttitude(0, 0, CockpitNav.attitude(r, v, new Vec3(0, 1, 0)));
        assertAttitude(90, 0, CockpitNav.attitude(r, v, Z));
        assertAttitude(180, 0, CockpitNav.attitude(r, v, new Vec3(0, -1, 0)));
        assertAttitude(270, 0, CockpitNav.attitude(r, v, new Vec3(0, 0, -1)));
        assertAttitude(0, 45, CockpitNav.attitude(r, v, new Vec3(1, 1, 0)));
        assertEquals(-90, CockpitNav.attitude(r, v, new Vec3(-1, 0, 0)).pitch(), 1e-5);
    }

    @Test
    void engineHeatsUpQuicklyAndCoolsSlowly() {
        double t = com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules.ENGINE_IDLE_C;
        for (int i = 0; i < 6 * 20; i++) {
            t = com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules.engineTemperature(t, 1, 0.05);
        }
        // one heating time constant: 63 % of the way to 900 °C
        assertEquals(20 + 880 * (1 - Math.exp(-1)), t, 1e-6);
        double hot = t;
        for (int i = 0; i < 40 * 20; i++) {
            t = com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules.engineTemperature(t, 0, 0.05);
        }
        assertEquals(20 + (hot - 20) * Math.exp(-1), t, 1e-6);
        // half throttle settles half-way
        for (int i = 0; i < 20 * 600; i++) {
            t = com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules.engineTemperature(t, 0.5, 0.05);
        }
        assertEquals(460, t, 1e-3);
    }

    private static void assertAttitude(double heading, double pitch, CockpitNav.Attitude a) {
        assertEquals(heading, a.heading(), 1e-6);
        assertEquals(pitch, a.pitch(), 1e-6);
    }
}
