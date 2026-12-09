package com.pizzaparker07.spacebreaker.content.rocketry.ship;

/**
 * What a cockpit's screens show, worked out from the craft's state: how full the tanks are (from the Δv left and the
 * Δv full, through the engines' exhaust speed), how loud the fuel warning is, the speed, the height or the place, the
 * throttle and the lamps. Pure arithmetic, so a test checks it without a screen.
 *
 * @param fuel     tanks, 0..1
 * @param warning  0 none, 1 amber (a quarter left or less), 2 red, blinking (a tenth left or less)
 * @param deltaV   Δv left, m/s
 * @param speed    m/s
 * @param altitude blocks above the ground or the body's surface (NaN when not known)
 * @param throttle 0..1
 * @param gearDown landing gear down
 * @param assist   flight assist on
 * @param landing  the landing assist holding a slow descent
 * @param pilot    whether the figures come from the pilot's own state (a passenger sees only what the craft shows)
 */
public record CockpitData(double fuel, int warning, double deltaV, double speed, double altitude, double throttle, boolean gearDown,
                          boolean assist, boolean landing, boolean pilot) {
    public static final double AMBER = 0.25, RED = 0.10;

    /** The share of the full load left, from Δv left and full, for engines of this Isp (s). */
    public static double fuelShare(double deltaV, double deltaVFull, double isp) {
        if (deltaVFull <= 0 || isp <= 0) {
            return 0;
        }
        double ve = isp * ShipStats.G0;
        double full = Math.expm1(deltaVFull / ve);
        return full <= 0 ? 0 : Math.max(0, Math.min(1, Math.expm1(Math.max(0, deltaV) / ve) / full));
    }

    /** The warning for this much fuel left. */
    public static int warning(double fuel) {
        return fuel <= RED ? 2 : fuel <= AMBER ? 1 : 0;
    }

    /** The screens' figures from the pilot's state. */
    public static CockpitData of(double deltaV, double deltaVFull, double isp, double speed, double altitude, double throttle, boolean gearDown,
                                 boolean assist, boolean landing) {
        double fuel = fuelShare(deltaV, deltaVFull, isp);
        return new CockpitData(fuel, warning(fuel), deltaV, speed, altitude, throttle, gearDown, assist, landing, true);
    }

    /** What a passenger sees: only the throttle and the gear (the flight figures go to the pilot). */
    public static CockpitData passenger(double throttle, boolean gearDown) {
        return new CockpitData(Double.NaN, 0, Double.NaN, Double.NaN, Double.NaN, throttle, gearDown, false, false, false);
    }
}
