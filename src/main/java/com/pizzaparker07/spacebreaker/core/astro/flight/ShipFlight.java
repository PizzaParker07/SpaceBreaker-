package com.pizzaparker07.spacebreaker.core.astro.flight;

import com.pizzaparker07.spacebreaker.core.astro.AstroBody;
import com.pizzaparker07.spacebreaker.core.astro.BodySystem;
import com.pizzaparker07.spacebreaker.core.astro.StateVector;
import com.pizzaparker07.spacebreaker.core.astro.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.function.ToDoubleFunction;

/**
 * One craft's flight in a travel scene, free of game classes: the state is kept relative to the scene's central body
 * (ecliptic, m and m/s), the other bodies of the scene pull on it, and it meets a body at the body's entry interface,
 * which is also where its picture reaches the body's drawn sphere ({@link #drawn}).
 *
 * @param sys       the body system
 * @param central   the scene's central body (the frame's origin)
 * @param bodies    the bodies of the scene, the central one included
 * @param scale     the scene's compression
 * @param minRadius smallest drawn radius of a body other than the central one, blocks
 */
public record ShipFlight(BodySystem sys, AstroBody central, List<AstroBody> bodies, SceneScale scale, ToDoubleFunction<String> minRadius) {
    /** Largest substep count one call may take (a lag spike at high warp is cut short rather than stall the server). */
    public static final int MAX_SUBSTEPS = 4000;

    /** A body met by the craft, with the craft's state relative to it. */
    public record Contact(AstroBody body, StateVector local) {
    }

    /** What the flight assist did: the new state and the Δv it spent. */
    public record Assist(StateVector state, double deltaV) {
    }

    /** Position and velocity of a scene body relative to the central body. */
    public StateVector bodyState(AstroBody b, double t) {
        if (b == central) {
            return new StateVector(Vec3.ZERO, Vec3.ZERO);
        }
        return new StateVector(sys.position(b, t).sub(sys.position(central, t)), sys.velocity(b, t).sub(sys.velocity(central, t)));
    }

    /** Advances by {@code dt} seconds from {@code t0} under the scene's gravity and a thrust {@code thrustN} (N, ecliptic). */
    public StateVector step(StateVector rel, Vec3 thrustN, double mass, double t0, double dt) {
        if (dt <= 0) {
            return rel;
        }
        int n = Math.min(MAX_SUBSTEPS, ShipRules.substeps(dt, rel.position().length(), central.mu()));
        FlightState s = new FlightState(rel.position(), rel.velocity(), mass)
                .advance((p, time) -> Gravity.acceleration(sys, central, bodies, p, time), thrustN, 0, t0, dt, n);
        return new StateVector(s.position(), s.velocity());
    }

    /** The body whose pull dominates at the craft: a moon inside its sphere of influence, else the central body. */
    public AstroBody dominant(StateVector rel, double t) {
        for (AstroBody b : bodies) {
            if (b != central && rel.position().sub(bodyState(b, t).position()).length() < OrbitPredictor.soi(sys, b)) {
                return b;
            }
        }
        return central;
    }

    /**
     * Flight assist: eases the orbit round about the dominant body, changing the velocity by at most {@code maxDv}
     * (the attitude thrusters' share over the step).
     */
    public Assist circularize(StateVector rel, double t, double maxDv) {
        AstroBody b = dominant(rel, t);
        StateVector c = bodyState(b, t);
        Vec3 p = rel.position().sub(c.position()), v = rel.velocity().sub(c.velocity());
        double r = p.length();
        Vec3 radial = p.normalize();
        Vec3 horizontal = v.sub(radial.scale(v.dot(radial)));
        if (horizontal.length() < 1 || r < b.radius() || maxDv <= 0) {
            return new Assist(rel, 0);
        }
        Vec3 target = horizontal.normalize().scale(Math.sqrt(b.mu() / r));
        Vec3 nv = FlightState.assist(v, target, maxDv);
        return new Assist(new StateVector(rel.position(), nv.add(c.velocity())), nv.sub(v).length());
    }

    /**
     * Furthest a craft's picture may move in one tick, blocks. Faster, it would outrun the chunks its crew can see and
     * the clients would lose it (and drop the crew out of it); the time warp is held down to keep under this.
     */
    public static final double MAX_DRAWN_STEP = 4;

    /** How fast the craft's picture moves, blocks per simulated second. */
    public double drawnSpeed(StateVector rel, double t) {
        double h = 1;
        Vec3 later = rel.position().add(rel.velocity().scale(h));
        return drawn(later, t + h).distance(drawn(rel.position(), t)) / h;
    }

    /** The highest time warp that keeps the picture under {@link #MAX_DRAWN_STEP} blocks a tick (at least ×1). */
    public int warpLimit(StateVector rel, double t) {
        double speed = drawnSpeed(rel, t);
        int limit = ShipRules.WARP_LEVELS[0];
        for (int w : ShipRules.WARP_LEVELS) {
            if (w * SceneClock.TICK_SECONDS * speed <= MAX_DRAWN_STEP) {
                limit = w;
            }
        }
        return limit;
    }

    /** Drawn radius of a scene body, blocks. */
    public double drawnRadius(AstroBody b, double t) {
        if (b == central) {
            return scale.radiusBlocks();
        }
        return scale.displayRadius(b.radius(), Math.max(bodyState(b, t).position().length(), central.radius()), minRadius.applyAsDouble(b.id()));
    }

    /** Shape of the magnification near a moon: lower spreads the last few hundred km over more blocks. */
    public static final double LENS_POWER = 0.4;
    /** How high a moon's low orbit is drawn above its drawn surface, blocks. */
    public static final double LOW_ORBIT_BLOCKS = 4;

    /**
     * Where the craft is drawn, in the scene's compressed frame (blocks, before the scene's rotation). Far from the
     * other bodies this is just the scene's compression. Inside a moon's sphere of influence the moon is drawn much
     * bigger than its true local size, so close to it the craft's height is stretched to match, the same way in every
     * direction: height h (as a share of the sphere's depth) is drawn at {@code rd + K · h^LENS_POWER} from the drawn
     * centre, K putting low orbit {@link #LOW_ORBIT_BLOCKS} above the drawn surface. Towards the sphere's edge this
     * blends (weight h²) into the plain compression, which it meets exactly there. Reaching the surface is reaching
     * the drawn sphere.
     */
    public Vec3 drawn(Vec3 rel, double t) {
        Vec3 plain = scale.toBlocks(rel);
        for (AstroBody b : bodies) {
            if (b == central) {
                continue;
            }
            Vec3 c = bodyState(b, t).position();
            Vec3 off = rel.sub(c);
            double d = off.length(), soi = OrbitPredictor.soi(sys, b), depth = soi - b.radius();
            if (d >= soi || d < 1 || depth <= 0) {
                continue;
            }
            Vec3 cb = scale.toBlocks(c);
            double rd = drawnRadius(b, t);
            double h = Math.max(0, d - b.radius()) / depth;
            double hLow = (b.lowOrbitRadius() - b.radius()) / depth;
            double k = LOW_ORBIT_BLOCKS / Math.pow(hLow, LENS_POWER);
            Vec3 inner = off.scale((rd + k * Math.pow(h, LENS_POWER)) / d);
            double w = h * h;
            return cb.add(inner.scale(1 - w).add(plain.sub(cb).scale(w)));
        }
        return plain;
    }

    /**
     * The body the craft meets, descending through its entry interface (the top of its air, or a low pass over an
     * airless world). Thanks to {@link #drawn}, that is also where the craft's picture reaches the drawn body.
     */
    public Optional<Contact> contact(StateVector rel, double t) {
        for (AstroBody b : bodies) {
            StateVector c = bodyState(b, t);
            Vec3 p = rel.position().sub(c.position()), v = rel.velocity().sub(c.velocity());
            if (p.dot(v) < 0 && p.length() - b.radius() < EntryGate.entryAltitude(b)) {
                return Optional.of(new Contact(b, new StateVector(p, v)));
            }
        }
        return Optional.empty();
    }

    /** The craft swings back out from a body it could not land on: its speed towards the body is turned outward. */
    public static StateVector bounce(StateVector rel, Contact contact) {
        Vec3 radial = contact.local().position().normalize();
        Vec3 v = contact.local().velocity();
        Vec3 out = v.sub(radial.scale(2 * v.dot(radial)));
        return new StateVector(rel.position(), rel.velocity().add(out.sub(v)));
    }

    /** A station's orbit: circular at {@code altitude} over the equator ({@code spin} is the body's spin axis), at {@code phase}. */
    public static StateVector equatorialOrbit(AstroBody body, Vec3 spin, Vec3 primeMeridian, double altitude, double phase) {
        Vec3 z = spin.normalize(), x = primeMeridian.sub(z.scale(primeMeridian.dot(z))).normalize(), y = z.cross(x);
        Vec3 up = x.scale(Math.cos(phase)).add(y.scale(Math.sin(phase)));
        return ShipRules.circular(body, up, z.cross(up), body.radius() + altitude);
    }
}
