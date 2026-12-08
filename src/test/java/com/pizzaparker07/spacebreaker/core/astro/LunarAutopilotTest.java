package com.pizzaparker07.spacebreaker.core.astro;

import com.pizzaparker07.spacebreaker.core.astro.flight.LunarAutopilot;
import com.pizzaparker07.spacebreaker.core.astro.flight.SceneScale;
import com.pizzaparker07.spacebreaker.core.astro.flight.ShipFlight;
import com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The whole Earth-orbit-to-the-Moon flight, ticked exactly as the spacecraft is in the game (20 ticks a second, the
 * time warp changing one step a tick, engines only up to ×10), with the default craft's figures.
 */
class LunarAutopilotTest {
    private static final BodySystem SYS = SolarSystemData.system();
    private static final AstroBody EARTH = SYS.require("spacebreaker:earth"), MOON = SYS.require("spacebreaker:moon");
    private static final ShipFlight FLIGHT = new ShipFlight(SYS, EARTH, List.of(EARTH, MOON), SceneScale.EARTH_MOON,
            id -> id.equals("spacebreaker:moon") ? 24 : 8);
    /** The default spacecraft (ShipEntity.DEFAULT_*). */
    private static final double DRY = 5_000, PROPELLANT = 32_000, THRUST = 120_000, ISP = 450;

    @Test
    void fliesFromLowEarthOrbitToTheMoonsSurface() {
        double t0 = 2.0e8;
        LunarAutopilot ap = new LunarAutopilot(FLIGHT, MOON, t0 + 3.5 * 86_400, t0 + 10, 1_800);
        StateVector rel = ap.parkingOrbit(-30);
        double t = t0, prop = PROPELLANT;
        int warp = 1;
        EnumSet<LunarAutopilot.Phase> seen = EnumSet.noneOf(LunarAutopilot.Phase.class);
        double lloMin = Double.POSITIVE_INFINITY, lloMax = 0, departureDv = 0;
        Optional<ShipFlight.Contact> landed = Optional.empty();
        long ticks = 0;
        double maxStep = 0;
        for (; ticks < 2_000_000 && landed.isEmpty(); ticks++) {
            LunarAutopilot.Command c = ap.update(rel, t);
            seen.add(c.phase());
            warp = c.warp() > warp ? ShipRules.warpUp(warp) : c.warp() < warp ? ShipRules.warpDown(warp) : warp;
            // the server holds the warp down where the craft's picture would move too fast
            warp = Math.min(warp, FLIGHT.warpLimit(rel, t));
            maxStep = Math.max(maxStep, FLIGHT.drawnSpeed(rel, t) * 0.05 * warp);
            double dt = 0.05 * warp;
            Vec3 f = Vec3.ZERO;
            double mass = DRY + prop;
            if (c.thrust() != null && ShipRules.thrustAllowed(warp) && prop > 0) {
                double need = THRUST / (ISP * 9.80665) * dt, share = Math.min(1, prop / need);
                prop -= need * share;
                f = c.thrust().scale(THRUST * share);
                if (c.phase() == LunarAutopilot.Phase.DEPARTURE) {
                    departureDv += THRUST * share / mass * dt;
                }
            }
            rel = FLIGHT.step(rel, f, mass, t, dt);
            t += dt;
            if (c.phase() == LunarAutopilot.Phase.LOW_ORBIT) {
                double alt = rel.position().sub(FLIGHT.bodyState(MOON, t).position()).length() - MOON.radius();
                lloMin = Math.min(lloMin, alt);
                lloMax = Math.max(lloMax, alt);
            }
            assertTrue(FLIGHT.contact(rel, t).map(x -> x.body() != EARTH).orElse(true), "fell back to Earth in " + c.phase());
            landed = FLIGHT.contact(rel, t).filter(x -> x.body() == MOON);
        }
        assertTrue(landed.isPresent(), "never reached the Moon; phases " + seen + ", " + (t - t0) / 86_400 + " days");
        assertEquals(EnumSet.allOf(LunarAutopilot.Phase.class), seen, "skipped a phase");
        assertTrue(departureDv > 3_000 && departureDv < 3_300, "departure " + departureDv + " m/s");
        assertTrue(lloMin > 60e3 && lloMax < 300e3, "low lunar orbit " + lloMin / 1e3 + "–" + lloMax / 1e3 + " km");
        StateVector local = landed.get().local();
        double landing = ShipRules.landingDeltaV(MOON, local.position().length(), local.velocity().length());
        double left = ShipRules.deltaVLeft(DRY, prop, ISP);
        assertTrue(left > landing, "cannot afford the landing: " + landing + " > " + left);
        // with what is left after landing, the craft can still climb back to low lunar orbit
        assertTrue(left - landing > ShipRules.ascentDeltaV(MOON), "stranded on the Moon: " + (left - landing) + " m/s left");
        double days = (t - t0) / 86_400;
        assertTrue(days > 2 && days < 7, "flight time " + days + " days");
        // a few minutes of real time: most of it at high warp
        assertTrue(maxStep <= ShipFlight.MAX_DRAWN_STEP + 1e-9, "the picture jumped " + maxStep + " blocks in a tick");
        assertTrue(ticks < 40_000, "took " + ticks + " ticks (" + ticks / 1200.0 + " real minutes)");
        System.out.printf("Moon flight: %.2f days, %d ticks (%.1f real minutes), departure %.0f m/s, low orbit %.0f–%.0f km, landing %.0f m/s, %.0f m/s left after landing%n",
                days, ticks, ticks / 1200.0, departureDv, lloMin / 1e3, lloMax / 1e3, landing, left - landing);
    }
}
