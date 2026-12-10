package com.pizzaparker07.spacebreaker.core.astro.flight;

import com.pizzaparker07.spacebreaker.core.astro.Vec3;

/**
 * Plain arithmetic behind a cockpit's navigation instruments, in any one frame (metres, m/s): where a station's orbit
 * is nearest, how fast a target closes, and which way the craft looks against its orbit.
 */
public final class CockpitNav {
    private CockpitNav() {
    }

    /**
     * The point of a circular ring (centred on the origin, in the plane normal to {@code axis}) nearest to {@code pos}.
     * Straight over a pole every point is as near; the ring's point along the first axis perpendicular to it is given.
     */
    public static Vec3 nearestOnRing(Vec3 pos, Vec3 axis, double radius) {
        Vec3 n = axis.normalize();
        Vec3 flat = pos.sub(n.scale(pos.dot(n)));
        if (flat.length() < 1e-9 * Math.max(1, pos.length())) {
            Vec3 any = Math.abs(n.x()) < 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            flat = any.sub(n.scale(any.dot(n)));
        }
        return flat.normalize().scale(radius);
    }

    /** Velocity of a circular orbit's point {@code onRing} about a body of gravitational parameter mu (prograde about axis). */
    public static Vec3 ringVelocity(Vec3 onRing, Vec3 axis, double mu) {
        double r = onRing.length();
        return axis.normalize().cross(onRing.normalize()).scale(Math.sqrt(mu / r));
    }

    /**
     * How fast the distance to a target shrinks, m/s: positive while closing, negative while drawing away.
     *
     * @param toTarget target position minus the craft's
     * @param relative the craft's velocity minus the target's
     */
    public static double closing(Vec3 toTarget, Vec3 relative) {
        double d = toTarget.length();
        return d < 1e-9 ? 0 : toTarget.dot(relative) / d;
    }

    /**
     * Which way a look points against the orbit: heading in the local horizontal plane (0° prograde, 90° towards the
     * orbit's normal r × v, 180° retrograde, 270° anti-normal) and pitch above the local horizon (90° straight up).
     */
    public record Attitude(double heading, double pitch) {
    }

    /** The attitude of a look direction for a craft at {@code r} moving at {@code v} about a body. */
    public static Attitude attitude(Vec3 r, Vec3 v, Vec3 look) {
        Vec3 up = r.normalize();
        Vec3 l = look.normalize();
        double pitch = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, l.dot(up)))));
        Vec3 prograde = v.sub(up.scale(v.dot(up)));
        if (prograde.length() < 1e-9) {
            // no motion along the horizon: measure from any fixed horizontal direction
            Vec3 any = Math.abs(up.x()) < 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            prograde = any.sub(up.scale(any.dot(up)));
        }
        prograde = prograde.normalize();
        Vec3 normal = up.cross(prograde);   // the r × v direction, horizontal
        Vec3 flat = l.sub(up.scale(l.dot(up)));
        if (flat.length() < 1e-9) {
            return new Attitude(0, pitch);
        }
        double heading = Math.toDegrees(Math.atan2(flat.dot(normal), flat.dot(prograde)));
        return new Attitude(heading < 0 ? heading + 360 : heading, pitch);
    }
}
