package com.pizzaparker07.spacebreaker.core.astro;

import com.pizzaparker07.spacebreaker.core.astro.flight.EntryGate;
import com.pizzaparker07.spacebreaker.core.astro.flight.SceneClock;
import com.pizzaparker07.spacebreaker.core.astro.flight.SceneScale;
import com.pizzaparker07.spacebreaker.core.astro.flight.ShipFlight;
import com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** The travel scene's flight model, as the spacecraft runs it every tick (no server needed). */
class ShipFlightTest {
    private static final BodySystem SYS = SolarSystemData.system();
    private static final AstroBody EARTH = SYS.require("spacebreaker:earth"), MOON = SYS.require("spacebreaker:moon");
    /** Same layout rule as the scene: the Moon drawn at least 24 blocks, other bodies at least 8. */
    private static final ShipFlight FLIGHT = new ShipFlight(SYS, EARTH, List.of(EARTH, MOON), SceneScale.EARTH_MOON,
            id -> id.equals("spacebreaker:moon") ? 24 : 8);
    private static final double T0 = 1.0e8;

    @Test
    void sceneClockWarpsWithoutJumping() {
        SceneClock c = new SceneClock(100, 5000, 1);
        assertEquals(5000 + 20 * 0.05, c.at(120), 1e-9, "warp 1: real time");
        SceneClock fast = c.rewarp(120, 1000);
        assertEquals(c.at(120), fast.at(120), 1e-9, "no jump when the warp changes");
        assertEquals(fast.at(120) + 1000, fast.at(140), 1e-9, "warp 1000: 20 ticks are 1000 s");
    }

    @Test
    void craftHoldsALowOrbitAtHighWarp() {
        double r0 = EARTH.radius() + 400e3;
        StateVector s = ShipRules.circular(EARTH, new Vec3(1, 0, 0), new Vec3(0, 1, 0), r0);
        double t = T0;
        // three orbits at warp 10 000 (500 s a tick), as the server steps them
        double dt = 0.05 * 10_000;
        for (int i = 0; i < 3 * 5560 / dt; i++) {
            s = FLIGHT.step(s, Vec3.ZERO, 35_000, t, dt);
            t += dt;
            assertEquals(r0, s.position().length(), 0.01 * r0, "orbit drifted at tick " + i);
        }
        // a drawn craft in low orbit stays clear of the drawn Earth
        assertTrue(SceneScale.EARTH_MOON.blocks(s.position().length()) > SceneScale.EARTH_MOON.radiusBlocks());
        assertTrue(FLIGHT.contact(s, t).isEmpty(), "a circular orbit is not a landing");
    }

    @Test
    void thrustRaisesTheOrbit() {
        double r0 = EARTH.radius() + 400e3;
        StateVector s = ShipRules.circular(EARTH, new Vec3(1, 0, 0), new Vec3(0, 1, 0), r0);
        // a prograde burn of 120 kN on 35 t for 60 s: ≈ 200 m/s
        StateVector after = FLIGHT.step(s, s.velocity().normalize().scale(120e3), 35_000, T0, 60);
        double energy0 = s.velocity().dot(s.velocity()) / 2 - EARTH.mu() / s.position().length();
        double energy1 = after.velocity().dot(after.velocity()) / 2 - EARTH.mu() / after.position().length();
        assertTrue(energy1 > energy0 + 1.2e6, "prograde burn adds orbital energy");
    }

    @Test
    void assistRoundsAnOrbit() {
        double r0 = EARTH.radius() + 400e3;
        StateVector s = ShipRules.circular(EARTH, new Vec3(1, 0, 0), new Vec3(0, 1, 0), r0);
        StateVector eccentric = new StateVector(s.position(), s.velocity().scale(1.03));
        ShipFlight.Assist a = FLIGHT.circularize(eccentric, T0, 50);
        assertEquals(50, a.deltaV(), 1e-6, "limited by the thrusters");
        ShipFlight.Assist all = FLIGHT.circularize(eccentric, T0, 1e4);
        assertEquals(0.03 * s.velocity().length(), all.deltaV(), 1, "enough thrust: exactly circular");
        assertTrue(ShipRules.pocketReady(EARTH, all.state()), "a round 400 km orbit drops into the station pocket");
        assertFalse(ShipRules.pocketReady(EARTH, eccentric), "+230 m/s is too fast for the pocket");
    }

    @Test
    void nearTheMoonTheCraftIsDrawnToMatchIt() {
        StateVector moon = FLIGHT.bodyState(MOON, T0);
        Vec3 mc = SceneScale.EARTH_MOON.toBlocks(moon.position());
        double rd = FLIGHT.drawnRadius(MOON, T0), soi = com.pizzaparker07.spacebreaker.core.astro.flight.OrbitPredictor.soi(SYS, MOON);
        assertEquals(24, rd, 1e-9);
        for (Vec3 dir : List.of(new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1), moon.position().normalize().scale(-1),
                new Vec3(0.3, -0.8, 0.5).normalize())) {
            // continuous at the sphere of influence's edge: inside and outside meet
            Vec3 inside = moon.position().add(dir.scale(soi * 0.999999)), outside = moon.position().add(dir.scale(soi * 1.000001));
            assertEquals(0, FLIGHT.drawn(inside, T0).distance(FLIGHT.drawn(outside, T0)), 0.01, "jump at the SOI edge");
            // further out is drawn further out, all the way in
            double prev = Double.POSITIVE_INFINITY;
            for (double d = soi * 0.99; d > MOON.radius(); d *= 0.8) {
                double drawnD = FLIGHT.drawn(moon.position().add(dir.scale(d)), T0).distance(mc);
                assertTrue(drawnD < prev, "monotonic");
                prev = drawnD;
            }
            // the surface is drawn on the drawn sphere; low orbit just above it
            assertEquals(rd, FLIGHT.drawn(moon.position().add(dir.scale(MOON.radius())), T0).distance(mc), 1e-6);
            double llo = FLIGHT.drawn(moon.position().add(dir.scale(MOON.lowOrbitRadius())), T0).distance(mc);
            assertEquals(rd + 4, llo, 0.1, "low lunar orbit drawn " + (llo - rd) + " blocks up");
        }
        // far from the Moon: the plain compression
        StateVector leo = ShipRules.circular(EARTH, new Vec3(1, 0, 0), new Vec3(0, 1, 0), EARTH.radius() + 400e3);
        assertEquals(0, FLIGHT.drawn(leo.position(), T0).distance(SceneScale.EARTH_MOON.toBlocks(leo.position())), 1e-9);
    }

    @Test
    void lunarOrbitThenLanding() {
        StateVector moon = FLIGHT.bodyState(MOON, T0);
        // a low lunar orbit is an orbit, not a landing, and it holds
        StateVector llo = ShipRules.circular(MOON, new Vec3(1, 0, 0), new Vec3(0, 1, 0), MOON.lowOrbitRadius());
        StateVector s = new StateVector(llo.position().add(moon.position()), llo.velocity().add(moon.velocity()));
        double t = T0;
        for (int i = 0; i < 400; i++) {
            s = FLIGHT.step(s, Vec3.ZERO, 35_000, t, 15);
            t += 15;
            assertTrue(FLIGHT.contact(s, t).isEmpty(), "low lunar orbit counted as a landing at step " + i);
        }
        StateVector local = new StateVector(s.position().sub(FLIGHT.bodyState(MOON, t).position()), Vec3.ZERO);
        assertEquals(MOON.lowOrbitRadius(), local.position().length(), 0.02 * MOON.radius(), "orbit kept round");
        // a straight fall at 800 m/s meets it at the entry interface (≈ 43 km up)
        Vec3 up = moon.position().scale(-1).normalize();
        Optional<ShipFlight.Contact> met = Optional.empty();
        double metAt = 0;
        for (double h = 2_000e3; h > 0; h -= 1e3) {
            StateVector f = new StateVector(moon.position().add(up.scale(MOON.radius() + h)), moon.velocity().add(up.scale(-800)));
            met = FLIGHT.contact(f, T0);
            if (met.isPresent()) {
                metAt = h;
                break;
            }
        }
        assertTrue(met.isPresent());
        assertSame(MOON, met.get().body());
        assertEquals(EntryGate.entryAltitude(MOON), metAt, 1.5e3);
        // its picture is then just above the drawn surface (the hull's height)
        double drawnD = FLIGHT.drawn(met.get().local().position().add(moon.position()), T0).distance(SceneScale.EARTH_MOON.toBlocks(moon.position()));
        assertTrue(drawnD > 25.5 && drawnD < 28, "drawn at the hand-over: " + (drawnD - 24) + " blocks up");
        // the honest cost from there, and the default craft can afford the whole trip
        // (5 t dry, 32 t propellant, 450 s: ShipEntity.DEFAULT_*)
        double dv = ShipRules.landingDeltaV(MOON, met.get().local().position().length(), met.get().local().velocity().length());
        assertEquals(800, dv, 100);
        double budget = ShipRules.deltaVLeft(5_000, 32_000, 450);
        double tli = 3_150, loi = 850, fromLlo = ShipRules.landingDeltaV(MOON, MOON.lowOrbitRadius(), Math.sqrt(MOON.mu() / MOON.lowOrbitRadius()));
        double ascent = ShipRules.ascentDeltaV(MOON), home = 900 + ShipRules.AIR_LANDING;
        double trip = tli + loi + fromLlo + ascent + home;
        assertTrue(budget > trip, "round trip " + trip + " > " + budget);
        // leaving is never a landing
        StateVector away = new StateVector(met.get().local().position().add(moon.position()), met.get().local().velocity().scale(-1).add(moon.velocity()));
        assertTrue(FLIGHT.contact(away, T0).isEmpty());
    }

    @Test
    void earthEntryAndBounce() {
        // descending through Earth's air top: a real (not only drawn) contact
        double r = EARTH.radius() + 0.5 * EntryGate.entryAltitude(EARTH);
        Vec3 down = new Vec3(-1, 0, 0);
        StateVector s = new StateVector(new Vec3(r, 0, 0), new Vec3(-50, 7_700, 0));
        ShipFlight.Contact c = FLIGHT.contact(s, T0).orElseThrow();
        assertSame(EARTH, c.body());
        // with no Δv the craft swings back out: the radial speed flips, the rest is kept
        StateVector out = ShipFlight.bounce(s, c);
        assertEquals(50, out.velocity().dot(down.scale(-1)), 1e-9);
        assertEquals(7_700, out.velocity().y(), 1e-9);
        assertTrue(FLIGHT.contact(out, T0).isEmpty());
    }

    @Test
    void stationOrbitIsEquatorial() {
        Vec3 spin = new Vec3(0, -0.3978, 0.9175).normalize();
        Vec3 meridian = new Vec3(1, 0, 0);
        for (double phase = 0; phase < 6.3; phase += 0.7) {
            StateVector s = ShipFlight.equatorialOrbit(EARTH, spin, meridian, 400e3, phase);
            assertEquals(EARTH.radius() + 400e3, s.position().length(), 1e-3);
            assertEquals(0, s.position().normalize().dot(spin), 1e-9, "over the equator");
            assertTrue(s.position().cross(s.velocity()).normalize().dot(spin) > 0.999, "prograde, inclination 0");
            assertTrue(ShipRules.pocketReady(EARTH, s));
        }
    }

    @Test
    void warpIsHeldDownWhereThePictureMovesFast() {
        StateVector leo = ShipRules.circular(EARTH, new Vec3(1, 0, 0), new Vec3(0, 1, 0), EARTH.radius() + 400e3);
        int nearEarth = FLIGHT.warpLimit(leo, T0);
        assertTrue(nearEarth >= 10 && nearEarth <= 1000, "low Earth orbit: up to ×" + nearEarth);
        assertTrue(nearEarth * 0.05 * FLIGHT.drawnSpeed(leo, T0) <= ShipFlight.MAX_DRAWN_STEP);
        // half way to the Moon, coasting at 1 km/s, the full warp is allowed
        StateVector moon = FLIGHT.bodyState(MOON, T0);
        StateVector coast = new StateVector(moon.position().scale(0.5), moon.position().normalize().scale(1_000));
        assertEquals(10_000, FLIGHT.warpLimit(coast, T0));
    }

    @Test
    void dominantBody() {
        StateVector moon = FLIGHT.bodyState(MOON, T0);
        StateVector near = new StateVector(moon.position().add(new Vec3(MOON.radius() + 100e3, 0, 0)), moon.velocity());
        assertSame(MOON, FLIGHT.dominant(near, T0));
        StateVector leo = ShipRules.circular(EARTH, new Vec3(1, 0, 0), new Vec3(0, 1, 0), EARTH.radius() + 400e3);
        assertSame(EARTH, FLIGHT.dominant(leo, T0));
    }
}
