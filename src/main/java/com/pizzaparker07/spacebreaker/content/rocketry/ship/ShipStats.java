package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a craft built from modules can do: its mass, propellant, thrust and efficiency, the Δv that buys, its
 * thrust-to-weight ratio at 1 g, cargo slots and seats. The garage shows these live as parts change; the shipyard
 * builds the craft with them.
 *
 * @param dryKg      mass without propellant
 * @param propKg     propellant carried, full
 * @param thrustKn   all engines together
 * @param isp        the engines' specific impulse, weighted by their thrust (s)
 * @param deltaV     Δv with full tanks (m/s)
 * @param twr        thrust-to-weight at 1 g, full
 * @param cargo      cargo slots
 * @param seats      crew seats
 */
public record ShipStats(double dryKg, double propKg, double thrustKn, double isp, double deltaV, double twr, int cargo, int seats) {
    /** One module's share. */
    public record Part(double dryKg, double propKg, double thrustKn, double isp, int cargo, int seats) {
    }

    private static final Map<String, Part> PARTS = new HashMap<>();

    private static void part(String id, double dryKg, double propKg, double thrustKn, double isp, int cargo, int seats) {
        PARTS.put(id, new Part(dryKg, propKg, thrustKn, isp, cargo, seats));
    }

    static {
        // civil / science line
        part("nose_capsule", 2500, 0, 0, 0, 1, 2);
        part("nose_canopy", 2000, 0, 0, 0, 0, 1);
        part("nose_bridge", 4500, 0, 0, 0, 1, 3);
        part("tank_cylinder", 900, 12000, 0, 0, 0, 0);
        part("tank_sphere", 1100, 16000, 0, 0, 0, 0);
        part("tank_conformal", 1000, 10000, 0, 0, 1, 0);
        part("engine_single", 1500, 0, 900, 380, 0, 0);
        part("engine_twin", 2200, 0, 1100, 370, 0, 0);
        part("engine_quad", 2800, 0, 1600, 350, 0, 0);
        part("engine_nuclear", 3200, 0, 300, 900, 0, 0);
        // military line
        part("nose_fighter", 2200, 0, 0, 0, 0, 1);
        part("nose_sensor", 2600, 0, 0, 0, 1, 1);
        part("nose_command", 4000, 0, 0, 0, 1, 3);
        part("body_fighter", 1800, 6000, 0, 0, 1, 0);
        part("body_explorer", 2400, 14000, 0, 0, 2, 0);
        part("body_cargo", 3000, 4000, 0, 0, 8, 0);
        part("engine_twin_box", 1600, 0, 900, 360, 0, 0);
        part("engine_quad_box", 3400, 0, 1400, 330, 0, 0);
        part("engine_single_box", 1400, 0, 300, 420, 0, 0);
        part("engine_bell_shroud", 1500, 0, 450, 380, 0, 0);
        part("wings_delta", 800, 0, 0, 0, 0, 0);
        part("wings_forward", 900, 0, 0, 0, 0, 0);
        part("rcs_quads", 150, 0, 0, 0, 0, 0);
        part("rcs_pods", 220, 0, 0, 0, 0, 0);
        part("sensor_dish", 250, 0, 0, 0, 0, 0);
        part("sensor_dome", 300, 0, 0, 0, 0, 0);
        part("sensor_mast", 150, 0, 0, 0, 0, 0);
        part("legs_hydraulic", 450, 0, 0, 0, 0, 0);
        part("legs_skids", 250, 0, 0, 0, 0, 0);
        part("hardpoints", 300, 0, 0, 0, 0, 0);
        part("adapter_round_flat", 400, 0, 0, 0, 0, 0);
        part("adapter_flat_round", 400, 0, 0, 0, 0, 0);
    }

    public static final double G0 = 9.80665;

    /** A module's share (nothing for an unknown one). */
    public static Part of(ShipModule module) {
        return PARTS.getOrDefault(module.id(), new Part(0, 0, 0, 0, 0, 0));
    }

    /** Whether every module in the catalog has its figures here. */
    public static boolean covers(ShipModule module) {
        return PARTS.containsKey(module.id());
    }

    /** The figures of a craft (nose first; the collars between lines are counted too). */
    public static ShipStats of(List<ShipModule> modules) {
        List<ShipModule> spine = ShipAssembler.spineOf(modules);
        double dry = 0, prop = 0, thrust = 0, ispThrust = 0;
        int cargo = 0, seats = 0;
        for (List<ShipModule> group : List.of(spine, modules.stream().filter(m -> !m.slot().spine).toList())) {
            for (ShipModule m : group) {
                Part p = of(m);
                dry += p.dryKg();
                prop += p.propKg();
                thrust += p.thrustKn();
                ispThrust += p.isp() * p.thrustKn();
                cargo += p.cargo();
                seats += p.seats();
            }
        }
        double isp = thrust > 0 ? ispThrust / thrust : 0;
        // the same sum the flying craft spends from (its setSpec takes these figures)
        double dv = dry > 0 && isp > 0 ? com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules.deltaVLeft(dry, prop, isp) : 0;
        double twr = dry + prop > 0 ? thrust * 1000 / ((dry + prop) * G0) : 0;
        return new ShipStats(dry, prop, thrust, isp, dv, twr, cargo, seats);
    }
}
