package com.pizzaparker07.spacebreaker.core.astro.flight;

import com.pizzaparker07.spacebreaker.core.astro.AstroBody;
import com.pizzaparker07.spacebreaker.core.astro.Lambert;
import com.pizzaparker07.spacebreaker.core.astro.StateVector;
import com.pizzaparker07.spacebreaker.core.astro.Vec3;

import java.util.Optional;

/**
 * A flight computer that flies a craft from low orbit around the scene's central body to a moon's surface, the way a
 * pilot would: it only chooses where to point, whether to fire and how fast time runs. Phases:
 * <ol>
 *     <li>departure burn along the direction of motion until the orbit reaches out to the moon's distance;</li>
 *     <li>a few hours later, a mid-course correction steered every tick by Lambert's problem towards a point beside the
 *     moon, at the arrival time that needs the least;</li>
 *     <li>the coast out, warping fast and slowing down near the moon;</li>
 *     <li>inside the moon's sphere of influence, a sideways correction to put the closest approach at a low-orbit height;</li>
 *     <li>at the closest approach, a burn that leaves the craft on a circular low orbit;</li>
 *     <li>after a while in orbit, a retrograde burn that lowers the far side of the orbit under the surface, and the
 *     fall to the hand-over.</li>
 * </ol>
 * Pure math: the game supplies the craft's state each tick and carries out the {@link Command}.
 */
public final class LunarAutopilot {
    public enum Phase {
        PARKED, DEPARTURE, DRIFT, MIDCOURSE, COAST_OUT, CORRECTION, APPROACH, ORBIT_INSERTION, LOW_ORBIT, DEORBIT, DESCENT
    }

    /**
     * What to do this tick.
     *
     * @param thrust direction to fire the main engine (ecliptic unit vector), or null to coast
     * @param warp   the time warp wanted
     */
    public record Command(Vec3 thrust, int warp, Phase phase) {
    }

    /** Height of the closest approach aimed for, m above the surface (a band around it is accepted). */
    public static final double APPROACH_ALTITUDE = 150e3;
    public static final double APPROACH_BAND = 70e3;
    /** Periapsis height the de-orbit burn lowers to, m (under the airless entry interface, above the ground). */
    public static final double DEORBIT_PERIAPSIS = 10e3;

    private final ShipFlight flight;
    private final AstroBody moon;
    /** Nominal arrival (sets the plane and the aim of the parking orbit); the mid-course correction picks its own. */
    private final double arrival;
    private double aimArrival;
    private double departedAt = Double.NaN;
    private final double parkedUntil;
    private final double orbitSeconds;
    private Phase phase = Phase.PARKED;
    private double orbitSince = Double.NaN;

    /**
     * @param arrival      simulated time to arrive at the moon (s)
     * @param parkedUntil  simulated time to start the departure burn
     * @param orbitSeconds how long to stay in low orbit before going down
     */
    public LunarAutopilot(ShipFlight flight, AstroBody moon, double arrival, double parkedUntil, double orbitSeconds) {
        this.flight = flight;
        this.moon = moon;
        this.arrival = arrival;
        this.aimArrival = arrival;
        this.parkedUntil = parkedUntil;
        this.orbitSeconds = orbitSeconds;
    }

    public Phase phase() {
        return phase;
    }

    /** Where the departure aims: the moon's position at arrival, set off sideways so gravity does not pull straight in. */
    public Vec3 aimPoint() {
        return aimPoint(arrival);
    }

    private Vec3 aimPoint(double at) {
        StateVector m = flight.bodyState(moon, at);
        Vec3 along = m.velocity().normalize();
        return m.position().add(along.scale(-6 * moon.radius()));
    }

    /**
     * A low parking orbit for the start: in the plane of the departure, {@code leadDeg} past the point opposite the
     * aim, so the transfer angle starts just under 180° (where Lambert's problem is still well posed) and shrinks
     * while the departure burn carries the craft on.
     */
    public StateVector parkingOrbit(double leadDeg) {
        AstroBody c = flight.central();
        StateVector m = flight.bodyState(moon, arrival);
        Vec3 n = m.position().cross(m.velocity()).normalize();
        Vec3 aim = aimPoint().normalize();
        double a = Math.toRadians(180 - leadDeg);
        // rotate the aim direction backwards about the orbit normal (prograde motion carries the craft towards it)
        Vec3 u = aim.scale(Math.cos(-a)).add(n.cross(aim).scale(Math.sin(-a)));
        return ShipRules.circular(c, u, n.cross(u), c.lowOrbitRadius());
    }

    /** The command for this tick, from the craft's state relative to the central body at time t. */
    public Command update(StateVector rel, double t) {
        StateVector m = flight.bodyState(moon, t);
        Vec3 p = rel.position().sub(m.position()), v = rel.velocity().sub(m.velocity());
        double soi = OrbitPredictor.soi(flight.sys(), moon);
        switch (phase) {
            case PARKED -> {
                if (t >= parkedUntil) {
                    phase = Phase.DEPARTURE;
                }
                return new Command(null, t >= parkedUntil - 5 ? 10 : 1, phase);
            }
            case DEPARTURE -> {
                if (apoapsis(rel.position(), rel.velocity(), flight.central().mu()) >= aimPoint(arrival).length()) {
                    phase = Phase.DRIFT;
                    departedAt = t;
                    return new Command(null, 10, phase);
                }
                return new Command(rel.velocity().normalize(), 10, phase);
            }
            case DRIFT -> {
                if (t - departedAt >= DRIFT_SECONDS) {
                    phase = Phase.MIDCOURSE;
                    aimArrival = bestArrival(rel, t);
                    return new Command(null, 1, phase);
                }
                return new Command(null, warpFor((DRIFT_SECONDS - (t - departedAt)) * 1000, 1000), phase);
            }
            case MIDCOURSE -> {
                Optional<Lambert.Solution> s = Lambert.solve(rel.position(), aimPoint(aimArrival), aimArrival - t, flight.central().mu(), true);
                Vec3 dv = s.map(x -> x.v1().sub(rel.velocity())).orElse(Vec3.ZERO);
                if (dv.length() < 0.2) {
                    phase = Phase.COAST_OUT;
                    return new Command(null, 10, phase);
                }
                return new Command(dv.normalize(), dv.length() > FINE_DV ? 10 : 1, phase);
            }
            case COAST_OUT -> {
                if (p.length() < 0.9 * soi) {
                    phase = Phase.CORRECTION;
                    return new Command(null, 1, phase);
                }
                return new Command(null, warpFor(p.length() - 0.9 * soi, rel.velocity().sub(m.velocity()).length()), phase);
            }
            case CORRECTION -> {
                double rp = periapsis(p, v, moon.mu()) - moon.radius();
                if (Math.abs(rp - APPROACH_ALTITUDE) < APPROACH_BAND) {
                    phase = Phase.APPROACH;
                    return new Command(null, 10, phase);
                }
                // sideways, in the plane of the approach: away from the moon raises the closest approach
                Vec3 vh = v.normalize();
                Vec3 side = p.sub(vh.scale(p.dot(vh)));
                Vec3 dir = side.length() < 1 ? vh.cross(new Vec3(0, 0, 1)).normalize() : side.normalize();
                return new Command(rp < APPROACH_ALTITUDE ? dir : dir.scale(-1), 1, phase);
            }
            case APPROACH -> {
                double rp = periapsis(p, v, moon.mu()) - moon.radius();
                if (Math.abs(rp - APPROACH_ALTITUDE) > 1.5 * APPROACH_BAND && p.length() > 4 * moon.radius() && p.dot(v) < 0) {
                    // the planet's pull has moved the closest approach on the way in: correct again
                    phase = Phase.CORRECTION;
                    return new Command(null, 1, phase);
                }
                if (p.dot(v) >= 0) {
                    phase = Phase.ORBIT_INSERTION;
                    return new Command(null, 1, phase);
                }
                // straight-line estimate of the time to the closest approach
                double tca = -p.dot(v) / v.dot(v);
                return new Command(null, warpFor(tca * v.length(), v.length()), phase);
            }
            case ORBIT_INSERTION -> {
                Vec3 radial = p.normalize();
                Vec3 horizontal = v.sub(radial.scale(v.dot(radial)));
                Vec3 target = horizontal.normalize().scale(Math.sqrt(moon.mu() / p.length()));
                Vec3 dv = target.sub(v);
                if (dv.length() < 2) {
                    phase = Phase.LOW_ORBIT;
                    orbitSince = t;
                    return new Command(null, 10, phase);
                }
                // the last tens of m/s at real time, so a late reading cannot overshoot by much
                return new Command(dv.normalize(), dv.length() > FINE_DV ? 10 : 1, phase);
            }
            case LOW_ORBIT -> {
                if (t - orbitSince >= orbitSeconds) {
                    phase = Phase.DEORBIT;
                    return new Command(null, 10, phase);
                }
                return new Command(null, orbitSeconds - (t - orbitSince) > 600 ? 100 : 10, phase);
            }
            case DEORBIT -> {
                if (periapsis(p, v, moon.mu()) - moon.radius() <= DEORBIT_PERIAPSIS) {
                    phase = Phase.DESCENT;
                    return new Command(null, 10, phase);
                }
                return new Command(v.normalize().scale(-1), 10, phase);
            }
            default -> {
                return new Command(null, 100, phase);
            }
        }
    }

    /** Remaining Δv below which a burn finishes at ×1, m/s. */
    public static final double FINE_DV = 40;

    /** Coast after the departure burn before the mid-course correction, s (well clear of the 180° transfer). */
    public static final double DRIFT_SECONDS = 4 * 3600;

    /** The arrival time (from 1 to 6 days ahead) whose Lambert transfer needs the smallest correction now. */
    private double bestArrival(StateVector rel, double t) {
        double best = arrival, bestDv = Double.POSITIVE_INFINITY;
        for (double tof = 0.5 * 86_400; tof <= 6 * 86_400; tof += 1_800) {
            double at = t + tof;
            Optional<Lambert.Solution> s = Lambert.solve(rel.position(), aimPoint(at), tof, flight.central().mu(), true);
            if (s.isPresent()) {
                double dv = s.get().v1().sub(rel.velocity()).length();
                if (dv < bestDv) {
                    bestDv = dv;
                    best = at;
                }
            }
        }
        return best;
    }

    /** Farthest distance from the centre on the conic about a body (infinite when it escapes). */
    public static double apoapsis(Vec3 p, Vec3 v, double mu) {
        double energy = v.dot(v) / 2 - mu / p.length();
        if (energy >= 0) {
            return Double.POSITIVE_INFINITY;
        }
        double a = -mu / (2 * energy);
        Vec3 h = p.cross(v);
        Vec3 e = v.cross(h).scale(1 / mu).sub(p.scale(1 / p.length()));
        return a * (1 + e.length());
    }

    /** Largest warp that still takes about 40 ticks to cover {@code distance} at {@code speed}. */
    static int warpFor(double distance, double speed) {
        double seconds = distance / Math.max(speed, 1);
        int warp = ShipRules.WARP_LEVELS[0];
        for (int w : ShipRules.WARP_LEVELS) {
            if (w * 0.05 * 40 <= seconds) {
                warp = w;
            }
        }
        return warp;
    }

    /** Closest distance to the centre on the conic about a body (works for ellipses and hyperbolas). */
    public static double periapsis(Vec3 p, Vec3 v, double mu) {
        double r = p.length();
        Vec3 h = p.cross(v);
        Vec3 e = v.cross(h).scale(1 / mu).sub(p.scale(1 / r));
        double ecc = e.length();
        double pSemi = h.dot(h) / mu;
        return pSemi / (1 + ecc);
    }
}
