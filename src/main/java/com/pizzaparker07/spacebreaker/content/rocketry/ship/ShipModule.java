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
 * @param length blocks along the craft
 * @param radius blocks from the axis down to the module's lowest point (how high the axis must ride to clear the ground)
 */
public record ShipModule(String id, Slot slot, float length, float radius) {
    /** Where on a craft a module goes. Spine slots join end to end, nose first; the rest hang on the spine. */
    public enum Slot {
        NOSE(true), HAB(true), CARGO(true), TANK(true), ENGINE(true), WINGS(false), RCS(false), SENSOR(false), LEGS(false),
        HARDPOINT(false);

        public final boolean spine;

        Slot(boolean spine) {
            this.spine = spine;
        }
    }

    private static final Map<String, ShipModule> ALL = new LinkedHashMap<>();

    public static final ShipModule NOSE_FIGHTER = add("nose_fighter", Slot.NOSE, 5.25F, 1.0F);
    public static final ShipModule BODY_FIGHTER = add("body_fighter", Slot.TANK, 3.5F, 1.15F);
    public static final ShipModule ENGINE_TWIN_BOX = add("engine_twin_box", Slot.ENGINE, 2.75F, 0.9F);
    public static final ShipModule WINGS_DELTA = add("wings_delta", Slot.WINGS, 3F, 0.4F);

    private static ShipModule add(String id, Slot slot, float length, float radius) {
        ShipModule m = new ShipModule(id, slot, length, radius);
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
