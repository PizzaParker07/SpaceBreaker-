package com.pizzaparker07.spacebreaker.core.astro.flight;

import com.pizzaparker07.spacebreaker.core.astro.AstroBody;
import com.pizzaparker07.spacebreaker.core.astro.Kepler;
import com.pizzaparker07.spacebreaker.core.astro.RocketMath;
import com.pizzaparker07.spacebreaker.core.astro.StateVector;
import com.pizzaparker07.spacebreaker.core.astro.TransferPlanner;
import com.pizzaparker07.spacebreaker.core.astro.Vec3;

/**
 * The rules a free-flying craft plays by, kept free of game classes so they can be tested: time warp, how finely to
 * integrate, what landing on and leaving a world cost, and when a craft may drop back into a station's orbit pocket.
 */
public final class ShipRules {
    /** Time-warp steps (simulated seconds per real second). */
    public static final int[] WARP_LEVELS = {1, 10, 100, 1000, 10000};
    /** Engines only fire up to this warp; faster, the craft coasts on its orbit. */
    public static final int MAX_THRUST_WARP = 10;
    /** Largest integration step, s. */
    public static final double MAX_STEP = 10;
    /** Steps per orbit at least (keeps low orbits round at high warp). */
    public static final int STEPS_PER_ORBIT = 400;
    /** Touchdown speed allowance included in a powered landing, m/s. */
    public static final double TOUCHDOWN = 5;
    /** Parachute and final retro-burn on a world with air, m/s. */
    public static final double AIR_LANDING = 150;
    /** Largest deviation from a circular orbit that still drops into a station pocket, m/s. */
    public static final double POCKET_SPEED = 100;

    /** Landing assist: works this close to the ground, m. */
    public static final double ASSIST_HEIGHT = 40;
    /** Landing assist: the fastest descent it allows, and the touchdown speed it aims for, m/s. */
    public static final double ASSIST_DESCENT = 3;
    public static final double ASSIST_TOUCHDOWN = 1.5;
    /** Landing assist: how quickly it corrects the descent rate, s. */
    public static final double ASSIST_RESPONSE = 0.4;

    private ShipRules() {
    }

    /**
     * Landing assist: the share of full thrust (0..1, pointing up) that brings the descent rate towards
     * {@link #ASSIST_DESCENT} high up and {@link #ASSIST_TOUCHDOWN} at the ground.
     *
     * @param height   above the ground, m
     * @param vy       vertical velocity, m/s (negative going down)
     * @param gravity  local gravity, m/s²
     * @param accelMax the engine's full acceleration on the craft, m/s²
     */
    public static double landingAssistThrottle(double height, double vy, double gravity, double accelMax) {
        if (accelMax <= 0 || height > ASSIST_HEIGHT || vy >= 0) {
            return 0;
        }
        double want = -Math.max(ASSIST_TOUCHDOWN, Math.min(ASSIST_DESCENT, height * 0.1));
        double accel = (want - vy) / ASSIST_RESPONSE + gravity;
        return Math.max(0, Math.min(1, accel / accelMax));
    }

    public static int warpUp(int warp) {
        for (int w : WARP_LEVELS) {
            if (w > warp) return w;
        }
        return WARP_LEVELS[WARP_LEVELS.length - 1];
    }

    public static int warpDown(int warp) {
        int out = WARP_LEVELS[0];
        for (int w : WARP_LEVELS) {
            if (w < warp) out = w;
        }
        return out;
    }

    public static boolean thrustAllowed(int warp) {
        return warp <= MAX_THRUST_WARP;
    }

    /** Integration substeps for a tick of {@code dt} simulated seconds at distance {@code r} from a body of {@code mu}. */
    public static int substeps(double dt, double r, double mu) {
        double period = Kepler.TWO_PI * Math.sqrt(r * r * r / mu);
        double step = Math.min(MAX_STEP, period / STEPS_PER_ORBIT);
        return Math.max(1, (int) Math.ceil(dt / step));
    }

    /**
     * Δv to land from a point at distance {@code r} (m, from the body's centre) moving at {@code vRel} (m/s, relative
     * to the body): the fall to the surface turned into speed, then cancelled ({@code √(v² + 2μ(1/R − 1/r))}). A world
     * with air brakes for free and only needs the parachute and retro allowance.
     */
    public static double landingDeltaV(AstroBody body, double r, double vRel) {
        if (body.hasAtmosphere()) return AIR_LANDING;
        double fall = 2 * body.mu() * (1 / body.radius() - 1 / Math.max(r, body.radius()));
        return Math.sqrt(vRel * vRel + fall) + TOUCHDOWN;
    }

    /** Δv to climb from the surface into low orbit (with gravity and drag losses, the planner's figure). */
    public static double ascentDeltaV(AstroBody body) {
        return TransferPlanner.ascent(body);
    }

    /** Propellant (kg) to give a craft of total mass {@code mass} (kg) the Δv {@code dv} at {@code isp}. */
    public static double propellantFor(double dv, double isp, double mass) {
        return mass * (1 - 1 / RocketMath.massRatio(dv, isp));
    }

    /** Δv the craft still has: dry mass, propellant left, specific impulse. */
    public static double deltaVLeft(double dryMass, double propellant, double isp) {
        return RocketMath.deltaV(isp, dryMass + propellant, dryMass);
    }

    /**
     * Whether a craft (state relative to the body) is in a near-circular orbit inside the station band (between the
     * low-orbit and twice-the-low-orbit altitudes): then it can drop back into the orbit pocket.
     */
    public static boolean pocketReady(AstroBody body, StateVector rel) {
        double r = rel.position().length(), alt = r - body.radius();
        double low = body.lowOrbitRadius() - body.radius();
        if (alt < low * 0.7 || alt > 2.5 * low) return false;
        Vec3 radial = rel.position().normalize();
        Vec3 horizontal = rel.velocity().sub(radial.scale(rel.velocity().dot(radial)));
        if (horizontal.length() < 1) return false;
        Vec3 circular = horizontal.normalize().scale(Math.sqrt(body.mu() / r));
        return rel.velocity().sub(circular).length() <= POCKET_SPEED;
    }

    /** Circular orbit state at radius r over the direction {@code up}, moving along {@code east}, relative to the body. */
    public static StateVector circular(AstroBody body, Vec3 up, Vec3 east, double r) {
        Vec3 u = up.normalize();
        Vec3 e = east.sub(u.scale(east.dot(u))).normalize();
        return new StateVector(u.scale(r), e.scale(Math.sqrt(body.mu() / r)));
    }

    /** Engine temperature at rest and at full throttle, °C; time constants for heating up and cooling down, s. */
    public static final double ENGINE_IDLE_C = 20, ENGINE_FULL_C = 900, ENGINE_HEAT_TAU = 6, ENGINE_COOL_TAU = 40;

    /**
     * A simple engine temperature: it approaches the temperature for the throttle (20 °C idle to 900 °C at full) with
     * a time constant of 6 s while heating up and 40 s while cooling down (radiating into space).
     *
     * @param celsius  temperature now, °C
     * @param throttle 0 to 1
     * @param dt       time step, s
     */
    public static double engineTemperature(double celsius, double throttle, double dt) {
        double target = ENGINE_IDLE_C + Math.max(0, Math.min(1, throttle)) * (ENGINE_FULL_C - ENGINE_IDLE_C);
        double tau = target > celsius ? ENGINE_HEAT_TAU : ENGINE_COOL_TAU;
        return target + (celsius - target) * Math.exp(-dt / tau);
    }
}
