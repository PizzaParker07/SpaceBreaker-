package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One module of a shipyard craft: which slot it fills and how big it is. Each module is its own GeckoLib model
 * (assets/spacebreaker/geo/ship/ship_&lt;id&gt;.geo.json, built by tools/models/modules/geo_ship_modules.py) in the ship
 * frame: centred on the craft's long axis, from its rear ring forward. Modules of the spine (nose, cabin, cargo, tank,
 * engine) join end to end at standard rings, so any order of them meets without a gap.
 *
 * @param id     the module's name (also its model's: ship_&lt;id&gt;)
 * @param slot   the slot it fills
 * @param line   the look it belongs to (a collar joins neighbours of different lines)
 * @param length blocks along the craft
 * @param radius blocks from the axis down to the module's lowest point (how high the axis must ride to clear the ground)
 */
public record ShipModule(String id, Slot slot, Line line, float length, float radius) {
    /** Where on a craft a module goes. Spine slots join end to end, nose first; the rest hang on the spine. */
    public enum Slot {
        NOSE(true), HAB(true), CARGO(true), TANK(true), ENGINE(true), WINGS(false), RCS(false), SENSOR(false), LEGS(false),
        HARDPOINT(false),
        /** A collar the assembler puts between two spine modules of different lines; never chosen by hand. */
        ADAPTER(true);

        public final boolean spine;

        Slot(boolean spine) {
            this.spine = spine;
        }
    }

    private static final Map<String, ShipModule> ALL = new LinkedHashMap<>();

    // the civil / science line: round sections
    public static final ShipModule NOSE_CAPSULE = add("nose_capsule", Slot.NOSE, Line.CIVIL, 4F, 2.6F);
    public static final ShipModule NOSE_CANOPY = add("nose_canopy", Slot.NOSE, Line.CIVIL, 5.125F, 2.9F);
    public static final ShipModule NOSE_BRIDGE = add("nose_bridge", Slot.NOSE, Line.CIVIL, 5.5F, 3.3F);
    public static final ShipModule TANK_CYLINDER = add("tank_cylinder", Slot.TANK, Line.CIVIL, 5F, 2.7F);
    public static final ShipModule TANK_SPHERE = add("tank_sphere", Slot.TANK, Line.CIVIL, 6F, 2.5F);
    public static final ShipModule TANK_CONFORMAL = add("tank_conformal", Slot.TANK, Line.CIVIL, 5F, 3.7F);
    public static final ShipModule ENGINE_SINGLE = add("engine_single", Slot.ENGINE, Line.CIVIL, 4F, 2.5F);
    public static final ShipModule ENGINE_TWIN = add("engine_twin", Slot.ENGINE, Line.CIVIL, 4F, 2.5F);
    public static final ShipModule ENGINE_QUAD = add("engine_quad", Slot.ENGINE, Line.CIVIL, 4F, 2.5F);
    public static final ShipModule ENGINE_NUCLEAR = add("engine_nuclear", Slot.ENGINE, Line.CIVIL, 6F, 2.8F);
    // the angular (military) line: flat chamfered sections
    public static final ShipModule NOSE_FIGHTER = add("nose_fighter", Slot.NOSE, Line.MILITARY, 5.25F, 1.0F);
    public static final ShipModule BODY_FIGHTER = add("body_fighter", Slot.TANK, Line.MILITARY, 3.5F, 1.15F);
    public static final ShipModule ENGINE_TWIN_BOX = add("engine_twin_box", Slot.ENGINE, Line.MILITARY, 2.75F, 0.9F);
    public static final ShipModule WINGS_DELTA = add("wings_delta", Slot.WINGS, Line.MILITARY, 3F, 0.4F);
    public static final ShipModule NOSE_SENSOR = add("nose_sensor", Slot.NOSE, Line.MILITARY, 5.25F, 1.2F);
    public static final ShipModule NOSE_COMMAND = add("nose_command", Slot.NOSE, Line.MILITARY, 2.875F, 1.3F);
    public static final ShipModule BODY_EXPLORER = add("body_explorer", Slot.TANK, Line.MILITARY, 5F, 1.15F);
    public static final ShipModule BODY_CARGO = add("body_cargo", Slot.CARGO, Line.MILITARY, 4F, 1.0F);
    public static final ShipModule ENGINE_QUAD_BOX = add("engine_quad_box", Slot.ENGINE, Line.MILITARY, 3F, 1.3F);
    public static final ShipModule ENGINE_SINGLE_BOX = add("engine_single_box", Slot.ENGINE, Line.MILITARY, 2.75F, 0.9F);
    public static final ShipModule ENGINE_BELL_SHROUD = add("engine_bell_shroud", Slot.ENGINE, Line.MILITARY, 3F, 0.9F);
    public static final ShipModule RCS_QUADS = add("rcs_quads", Slot.RCS, Line.MILITARY, 3F, 1.1F);
    public static final ShipModule RCS_PODS = add("rcs_pods", Slot.RCS, Line.MILITARY, 3F, 0.5F);
    public static final ShipModule SENSOR_DISH = add("sensor_dish", Slot.SENSOR, Line.MILITARY, 3F, 0F);
    public static final ShipModule SENSOR_DOME = add("sensor_dome", Slot.SENSOR, Line.MILITARY, 3F, 0F);
    public static final ShipModule SENSOR_MAST = add("sensor_mast", Slot.SENSOR, Line.MILITARY, 3F, 0F);
    public static final ShipModule LEGS_HYDRAULIC = add("legs_hydraulic", Slot.LEGS, Line.MILITARY, 3F, 2.5F);
    public static final ShipModule LEGS_SKIDS = add("legs_skids", Slot.LEGS, Line.MILITARY, 3.5F, 1.9F);
    public static final ShipModule HARDPOINTS = add("hardpoints", Slot.HARDPOINT, Line.MILITARY, 3F, 1.2F);
    public static final ShipModule ADAPTER_ROUND_FLAT = add("adapter_round_flat", Slot.ADAPTER, Line.MILITARY, 1.5F, 2.6F);
    public static final ShipModule ADAPTER_FLAT_ROUND = add("adapter_flat_round", Slot.ADAPTER, Line.MILITARY, 1.5F, 2.6F);
    public static final ShipModule WINGS_FORWARD = add("wings_forward", Slot.WINGS, Line.MILITARY, 3.625F, 0.4F);

    /** The two looks a craft can be built in. */
    public enum Line {
        /** Round sections: capsules, cylinder and sphere tanks, bell engines. */
        CIVIL,
        /** Flat chamfered sections: wedge noses, armoured housings, wings. */
        MILITARY
    }



    private static ShipModule add(String id, Slot slot, Line line, float length, float radius) {
        ShipModule m = new ShipModule(id, slot, line, length, radius);
        ALL.put(id, m);
        return m;
    }

    public static Optional<ShipModule> get(String id) {
        return Optional.ofNullable(ALL.get(id));
    }

    /** The module a layout entry names ("spacebreaker:ship/&lt;id&gt;"), if it is one. */
    public static Optional<ShipModule> of(ResourceLocation layoutId) {
        String path = layoutId.getPath();
        return Spacebreaker.MOD_ID.equals(layoutId.getNamespace()) && path.startsWith("ship/") ? get(path.substring(5)) : Optional.empty();
    }

    public static List<ShipModule> all() {
        return Collections.unmodifiableList(new ArrayList<>(ALL.values()));
    }

    public static List<ShipModule> inSlot(Slot slot) {
        return ALL.values().stream().filter(m -> m.slot == slot).toList();
    }

    /** The craft layout entry of this module. */
    public ResourceLocation layoutId() {
        return Spacebreaker.id("ship/" + id);
    }
}
