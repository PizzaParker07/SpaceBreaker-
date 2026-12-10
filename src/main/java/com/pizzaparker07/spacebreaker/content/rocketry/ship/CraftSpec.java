package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What a garage craft tells the spacecraft it becomes: the design tag (every part in place and the paint, for the
 * drawing), the hull's size, where the engine bells end (the plumes come out there) and where the crew sit. All in the
 * craft's frame: feet at the origin, nose towards +z, blocks.
 */
public final class CraftSpec {
    /** The design tag's version; a newer client still reads the fields it knows. */
    public static final int VERSION = 1;

    /** How far a module reaches across (half width) and up from its axis, blocks, measured on its model. */
    private record Extent(float halfWidth, float top) {
    }

    private static final Map<String, Extent> EXTENTS = Map.ofEntries(
            Map.entry("nose_capsule", new Extent(2.66F, 2.56F)), Map.entry("nose_canopy", new Extent(2.66F, 2.97F)),
            Map.entry("nose_bridge", new Extent(3.25F, 3.14F)), Map.entry("tank_cylinder", new Extent(2.72F, 2.76F)),
            Map.entry("tank_sphere", new Extent(2.5F, 2.64F)), Map.entry("tank_conformal", new Extent(3.69F, 3.33F)),
            Map.entry("engine_single", new Extent(2.5F, 2.5F)), Map.entry("engine_twin", new Extent(2.5F, 2.5F)),
            Map.entry("engine_quad", new Extent(2.5F, 2.5F)), Map.entry("engine_nuclear", new Extent(3.75F, 3.25F)),
            Map.entry("nose_fighter", new Extent(2.2F, 1.48F)), Map.entry("nose_sensor", new Extent(2.0F, 1.64F)),
            Map.entry("nose_command", new Extent(2.47F, 2.2F)), Map.entry("body_fighter", new Extent(2.69F, 1.45F)),
            Map.entry("body_explorer", new Extent(3.12F, 2.0F)), Map.entry("body_cargo", new Extent(3.22F, 1.75F)),
            Map.entry("engine_twin_box", new Extent(2.02F, 0.9F)), Map.entry("engine_quad_box", new Extent(2.34F, 1.27F)),
            Map.entry("engine_single_box", new Extent(2.0F, 0.88F)), Map.entry("engine_bell_shroud", new Extent(2.0F, 0.88F)),
            Map.entry("wings_delta", new Extent(5.5F, 0.88F)), Map.entry("wings_forward", new Extent(5.12F, 0.25F)),
            Map.entry("rcs_quads", new Extent(2.22F, 1.09F)), Map.entry("rcs_pods", new Extent(2.94F, 0.31F)),
            Map.entry("sensor_dish", new Extent(0.88F, 2.38F)), Map.entry("sensor_dome", new Extent(0.62F, 1.75F)),
            Map.entry("sensor_mast", new Extent(0.69F, 3.34F)), Map.entry("legs_hydraulic", new Extent(1.88F, -0.88F)),
            Map.entry("legs_skids", new Extent(1.56F, -0.88F)), Map.entry("hardpoints", new Extent(0.62F, 1.22F)),
            Map.entry("adapter_round_flat", new Extent(2.54F, 2.54F)), Map.entry("adapter_flat_round", new Extent(2.54F, 2.54F)));

    /** An engine bell's mouth in its module (x and y from the axis, z from the module's rear ring; blocks) and its size. */
    private record Bell(float x, float y, float z, float scale) {
    }

    private static final Map<String, List<Bell>> BELLS = Map.of(
            "engine_single", List.of(new Bell(0, 0, 0.125F, 2.1F)),
            "engine_twin", List.of(new Bell(-1.25F, 0, 0.125F, 1.2F), new Bell(1.25F, 0, 0.125F, 1.2F)),
            "engine_quad", List.of(new Bell(-1.125F, -1.125F, 0.125F, 0.9F), new Bell(1.125F, -1.125F, 0.125F, 0.9F),
                    new Bell(-1.125F, 1.125F, 0.125F, 0.9F), new Bell(1.125F, 1.125F, 0.125F, 0.9F)),
            "engine_nuclear", List.of(new Bell(0, 0, 0.125F, 1.3F)),
            "engine_twin_box", List.of(new Bell(-0.94F, 0, 0, 0.75F), new Bell(0.94F, 0, 0, 0.75F)),
            "engine_quad_box", List.of(new Bell(-1.06F, -0.6F, 0, 0.6F), new Bell(1.06F, -0.6F, 0, 0.6F),
                    new Bell(-1.06F, 0.6F, 0, 0.6F), new Bell(1.06F, 0.6F, 0, 0.6F)),
            "engine_single_box", List.of(new Bell(0, 0, 0, 1.0F)),
            "engine_bell_shroud", List.of(new Bell(0, 0, -0.125F, 0.8F)));

    private CraftSpec() {
    }

    private static Extent extent(ShipModule m) {
        return EXTENTS.getOrDefault(m.id(), new Extent(m.radius(), m.radius()));
    }

    /** How far a module reaches across from its axis, blocks (as drawn). */
    static float halfWidth(ShipModule m) {
        return extent(m).halfWidth();
    }

    /** How far a module reaches up from its axis, blocks (as drawn). */
    static float top(ShipModule m) {
        return extent(m).top();
    }

    /** Gives a freshly built craft everything about its design: its figures (tanks full), shape, paint, size, nozzles and seats. */
    public static void apply(ShipEntity ship, CraftDesign design) {
        ShipAssembler.Layout layout = ShipAssembler.layout(design.modules());
        ShipStats stats = design.stats();
        ship.setSpec(stats.dryKg(), stats.propKg(), stats.thrustKn() * 1000.0, stats.isp());   // (fills the tanks)
        ship.setLayout(design.layout());
        ship.setDesignTag(tag(design, layout));
        float[] size = size(layout);
        ship.setHullSize(size[0], size[1], size[2]);
        ship.setNozzles(nozzles(layout));
        ship.setSeats(seats(layout, design.stats().seats()));
    }

    /** The design tag: version, every part in place (craft frame) and the paint. */
    public static CompoundTag tag(CraftDesign design, ShipAssembler.Layout layout) {
        CompoundTag t = new CompoundTag();
        t.putInt("version", VERSION);
        ListTag parts = new ListTag();
        for (ShipAssembler.Placed p : layout.parts()) {
            CompoundTag c = new CompoundTag();
            c.putString("part", p.module().id());
            c.putString("slot", p.module().slot().name().toLowerCase(java.util.Locale.ROOT));
            c.putFloat("x", 0);
            c.putFloat("y", p.axisY());
            c.putFloat("z", p.z());
            c.putFloat("rot", 0);
            c.putBoolean("mirror", false);
            parts.add(c);
        }
        t.put("parts", parts);
        ShipPaint.CODEC.encodeStart(NbtOps.INSTANCE, design.paint()).result().ifPresent(p -> t.put("paint", p));
        return t;
    }

    /** The paint a design tag carries (null when it has none). */
    public static ShipPaint paint(CompoundTag designTag) {
        if (designTag == null || !designTag.contains("paint")) {
            return null;
        }
        return ShipPaint.CODEC.parse(NbtOps.INSTANCE, designTag.get("paint")).result().orElse(null);
    }

    /** Length, width and height of the hull, blocks (wings and masts included, legs not). */
    public static float[] size(ShipAssembler.Layout layout) {
        float half = 0, top = 0;
        for (ShipAssembler.Placed p : layout.parts()) {
            Extent e = extent(p.module());
            half = Math.max(half, e.halfWidth() * p.scale());
            top = Math.max(top, e.top() * p.scale() + p.lift());
        }
        return new float[]{layout.length(), 2 * half, layout.axisY() + top};
    }

    /** Every engine bell's mouth, pointing back (−z). */
    public static List<ShipEntity.Nozzle> nozzles(ShipAssembler.Layout layout) {
        List<ShipEntity.Nozzle> out = new ArrayList<>();
        for (ShipAssembler.Placed p : layout.parts()) {
            for (Bell b : BELLS.getOrDefault(p.module().id(), List.of())) {
                out.add(new ShipEntity.Nozzle(new Vec3(b.x(), p.axisY() + b.y(), p.z() + b.z()), new Vec3(0, 0, -1), b.scale()));
            }
        }
        return out;
    }

    /** The crew seats: the nose's cockpit's, else side by side in the nose, a little ahead of its middle, low in the cabin. */
    public static List<Vec3> seats(ShipAssembler.Layout layout, int count) {
        ShipAssembler.Placed nose = layout.parts().stream().filter(p -> p.module().slot() == ShipModule.Slot.NOSE).findFirst().orElse(null);
        List<Vec3> out = new ArrayList<>();
        if (nose == null) {
            return out;
        }
        // a nose with a cockpit: its own seats, where the crew sit in it
        var cockpit = CockpitSpec.of(nose.module());
        if (cockpit.isPresent()) {
            for (Vec3 s : cockpit.get().seats()) {
                out.add(new Vec3(s.x, nose.axisY() + nose.lift() + s.y, nose.z() + s.z));
            }
            return out;
        }
        int n = Math.max(1, count);
        double z = nose.z() + nose.module().length() * 0.45, y = nose.axisY() - 0.6;
        for (int i = 0; i < n; i++) {
            out.add(new Vec3((i - (n - 1) / 2.0) * 0.8, y, z));
        }
        return out;
    }

    /**
     * A garage craft built before the design hooks (its module layout set, its design tag empty) gets everything else
     * now, in its line's factory paint: the tag, the hull's size, its nozzles and seats. The layout itself is kept as it is.
     * Does nothing for any other craft, nor a second time. Returns whether it changed the craft.
     */
    public static boolean upgrade(ShipEntity ship) {
        if (!ship.designTag().isEmpty()) {
            return false;
        }
        List<ShipModule> modules = ShipAssembler.modules(ship.layout());
        if (modules.isEmpty()) {
            return false;
        }
        CraftDesign design = CraftDesign.fresh(modules.stream().map(ShipModule::id).toList());   // its line's factory paint
        ShipAssembler.Layout layout = ShipAssembler.layout(design.modules());
        ship.setDesignTag(tag(design, layout));
        float[] size = size(layout);
        ship.setHullSize(size[0], size[1], size[2]);
        ship.setNozzles(nozzles(layout));
        ship.setSeats(seats(layout, design.stats().seats()));
        return true;
    }

    /** What a craft's engines burn: liquid hydrogen for a nuclear engine, else methane and oxygen. */
    public static com.pizzaparker07.spacebreaker.content.rocketry.part.Propellant propellantOf(ShipEntity ship) {
        boolean nuclear = ShipAssembler.modules(ship.layout()).contains(ShipModule.ENGINE_NUCLEAR);
        return nuclear ? com.pizzaparker07.spacebreaker.content.rocketry.part.Propellant.NUCLEAR
                : com.pizzaparker07.spacebreaker.content.rocketry.part.Propellant.METHALOX;
    }

    /**
     * How much propellant a craft's tanks hold, kg. (The craft keeps its full load to itself; setting more than that
     * is held at it, so it is read back that way and the load put back.)
     */
    public static double capacity(ShipEntity ship) {
        double now = ship.propellant();
        ship.setPropellant(Double.MAX_VALUE);
        double full = ship.propellant();
        ship.setPropellant(now);
        return full;
    }

    /**
     * Puts a garage craft's seats where its nose's cockpit has them (crafts built before the cockpits sat elsewhere).
     * Does nothing when they are there already, or for a craft without a module layout. Returns whether it moved them.
     */
    public static boolean fitSeats(ShipEntity ship) {
        List<ShipModule> modules = ShipAssembler.modules(ship.layout());
        if (modules.isEmpty()) {
            return false;
        }
        List<Vec3> want = seats(ShipAssembler.layout(modules), ShipStats.of(modules).seats());
        List<Vec3> have = ship.seats();
        boolean same = want.size() == have.size();
        for (int i = 0; same && i < want.size(); i++) {
            same = want.get(i).distanceToSqr(have.get(i)) < 1e-4;
        }
        if (same || want.isEmpty()) {
            return false;
        }
        ship.setSeats(want);
        return true;
    }
}
