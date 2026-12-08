package com.pizzaparker07.spacebreaker.core.astro;

import com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShipRulesTest {
    private static final BodySystem SYS = SolarSystemData.system();
    private static final AstroBody EARTH = SYS.require("spacebreaker:earth"), MOON = SYS.require("spacebreaker:moon");

    @Test
    void warp() {
        assertEquals(10, ShipRules.warpUp(1));
        assertEquals(10000, ShipRules.warpUp(10000));
        assertEquals(1, ShipRules.warpDown(1));
        assertEquals(100, ShipRules.warpDown(1000));
        assertTrue(ShipRules.thrustAllowed(10));
        assertFalse(ShipRules.thrustAllowed(100));
        // low orbit at 10 000x: one tick covers 500 s, split into steps of about 14 s
        int n = ShipRules.substeps(500, EARTH.radius() + 200e3, EARTH.mu());
        assertTrue(n >= 36 && n <= 60, "substeps " + n);
        assertEquals(1, ShipRules.substeps(0.05, EARTH.radius() + 200e3, EARTH.mu()));
    }

    @Test
    void landingAndAscentCosts() {
        // from low lunar orbit: ≈ 1.7 km/s to cancel the orbit and the short fall
        double r = MOON.lowOrbitRadius(), v = Math.sqrt(MOON.mu() / r);
        double land = ShipRules.landingDeltaV(MOON, r, v);
        assertEquals(1.7e3, land, 150);
        // from far out it costs more: the whole fall
        assertTrue(ShipRules.landingDeltaV(MOON, 18_000e3, 800) > 2.3e3);
        // air brakes on Earth
        assertEquals(ShipRules.AIR_LANDING, ShipRules.landingDeltaV(EARTH, EARTH.radius() + 100e3, 7800));
        assertEquals(TransferPlanner.ascent(MOON), ShipRules.ascentDeltaV(MOON));
        // propellant: the rocket equation
        double prop = ShipRules.propellantFor(1000, 450, 20_000);
        assertEquals(1000, RocketMath.deltaV(450, 20_000, 20_000 - prop), 1e-6);
        assertEquals(RocketMath.deltaV(450, 24_000, 6_000), ShipRules.deltaVLeft(6_000, 18_000, 450), 1e-9);
    }

    @Test
    void pocketBand() {
        Vec3 up = new Vec3(1, 0, 0), east = new Vec3(0, 1, 0);
        StateVector circ = ShipRules.circular(EARTH, up, east, EARTH.radius() + 400e3);
        assertTrue(ShipRules.pocketReady(EARTH, circ));
        assertEquals(Math.sqrt(EARTH.mu() / (EARTH.radius() + 400e3)), circ.velocity().length(), 1e-9);
        StateVector fast = new StateVector(circ.position(), circ.velocity().scale(1.05));
        assertFalse(ShipRules.pocketReady(EARTH, fast), "300+ m/s off circular");
        StateVector high = ShipRules.circular(EARTH, up, east, EARTH.radius() + 3000e3);
        assertFalse(ShipRules.pocketReady(EARTH, high), "above the station band");
    }
}
