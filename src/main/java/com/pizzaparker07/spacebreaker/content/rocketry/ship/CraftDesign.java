package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.pizzaparker07.spacebreaker.content.rocketry.station.Berths;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A craft as the garage builds it: its modules (nose, up to {@link #MAX_BODIES} body sections, engine, then the parts
 * that hang on the spine: wings, RCS, sensor, legs, hardpoints) and its paint. Modules of either line mix freely;
 * the assembler puts a collar where two lines meet. Unknown module names (a module dropped from the catalog) are
 * skipped, so an old save still loads.
 *
 * @param parts       module names, kept in that order (nose, bodies tail-ward, engine, hanging parts by slot)
 * @param paint       the paint job
 * @param paintChosen whether the player picked this paint; while not, the paint follows the craft's line (its
 *                    factory paint, {@link ShipPaint#defaultFor}) as modules change. A chosen paint is never replaced.
 */
public record CraftDesign(List<String> parts, ShipPaint paint, boolean paintChosen) {
    /** Most body sections between the nose and the engine. */
    public static final int MAX_BODIES = 3;
    /** The garage's slots, in the order the screen lists them. Bodies are three slots of their own. */
    public enum GarageSlot {
        NOSE, BODY_1, BODY_2, BODY_3, ENGINE, WINGS, RCS, SENSOR, LEGS, HARDPOINT;

        /** Whether the craft can do without this slot. */
        public boolean optional() {
            return this != NOSE && this != BODY_1 && this != ENGINE;
        }

        /** Whether a module fits this slot. */
        public boolean fits(ShipModule m) {
            return switch (this) {
                case NOSE -> m.slot() == ShipModule.Slot.NOSE;
                case BODY_1, BODY_2, BODY_3 -> m.slot() == ShipModule.Slot.TANK || m.slot() == ShipModule.Slot.CARGO || m.slot() == ShipModule.Slot.HAB;
                case ENGINE -> m.slot() == ShipModule.Slot.ENGINE;
                case WINGS -> m.slot() == ShipModule.Slot.WINGS;
                case RCS -> m.slot() == ShipModule.Slot.RCS;
                case SENSOR -> m.slot() == ShipModule.Slot.SENSOR;
                case LEGS -> m.slot() == ShipModule.Slot.LEGS;
                case HARDPOINT -> m.slot() == ShipModule.Slot.HARDPOINT;
            };
        }

        /** The modules that fit, from the whole catalog. */
        public List<ShipModule> choices() {
            return ShipModule.all().stream().filter(this::fits).toList();
        }

        public boolean body() {
            return this == BODY_1 || this == BODY_2 || this == BODY_3;
        }
    }

    /** A first craft for an empty console: the angular fighter. */
    public static final CraftDesign STARTER = fresh(List.of("nose_fighter", "body_fighter", "engine_twin_box", "wings_delta",
            "rcs_quads", "legs_hydraulic"));
    public static final CraftDesign EMPTY = fresh(List.of());

    public static final Codec<CraftDesign> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().fieldOf("parts").forGetter(CraftDesign::parts),
            ShipPaint.CODEC.optionalFieldOf("paint").forGetter(d -> java.util.Optional.of(d.paint())),
            Codec.BOOL.optionalFieldOf("paint_chosen").forGetter(d -> java.util.Optional.of(d.paintChosen()))
    ).apply(i, CraftDesign::load));
    public static final StreamCodec<ByteBuf, CraftDesign> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list(32)), CraftDesign::parts,
            ShipPaint.STREAM_CODEC, CraftDesign::paint,
            ByteBufCodecs.BOOL, CraftDesign::paintChosen,
            CraftDesign::new);

    /** A design with a paint given outright: counted as chosen. */
    public CraftDesign(List<String> parts, ShipPaint paint) {
        this(parts, paint, true);
    }

    /** A new design in its line's factory paint (not chosen, so it follows the line as modules change). */
    public static CraftDesign fresh(List<String> parts) {
        CraftDesign d = new CraftDesign(parts, ShipPaint.MILITARY_DEFAULT, false);
        return new CraftDesign(d.parts(), ShipPaint.defaultFor(d.line()), false);
    }

    /**
     * A saved design. One saved before the flag: a paint other than the first factory paint was the player's; the
     * first factory paint, or none, was never touched and follows the line.
     */
    private static CraftDesign load(List<String> parts, java.util.Optional<ShipPaint> paint, java.util.Optional<Boolean> chosen) {
        boolean picked = chosen.orElseGet(() -> paint.isPresent() && !paint.get().equals(ShipPaint.DEFAULT));
        return picked ? new CraftDesign(parts, paint.orElse(ShipPaint.DEFAULT), true) : fresh(parts);
    }

    /** The craft's line: its nose's, or with no nose its first spine module's (military for an empty design). */
    public ShipModule.Line line() {
        List<ShipModule> mods = modules();
        return mods.stream().filter(m -> m.slot() == ShipModule.Slot.NOSE).findFirst()
                .or(() -> mods.stream().filter(m -> m.slot().spine).findFirst())
                .map(ShipModule::line).orElse(ShipModule.Line.MILITARY);
    }

    /**
     * An older section design (from the first shipyard screen) as modules of the civil line: the cockpit as the
     * capsule, small and large tanks as the cylinder and sphere tanks, the cargo bay as the cargo body, the engines
     * by kind, RCS clusters as RCS pods and solar wings as delta wings. Cabins have no module yet and are left out.
     */
    public static CraftDesign from(ShipDesign old) {
        List<String> out = new ArrayList<>();
        for (ShipPart p : old.stack()) {
            switch (p) {
                case COCKPIT -> out.add("nose_capsule");
                case TANK_SMALL -> out.add("tank_cylinder");
                case TANK_LARGE -> out.add("tank_sphere");
                case CARGO_BAY -> out.add("body_cargo");
                case ENGINE_CHEMICAL -> out.add("engine_single");
                case ENGINE_NUCLEAR -> out.add("engine_nuclear");
                default -> {
                }
            }
        }
        if (old.rcs() > 0) {
            out.add("rcs_pods");
        }
        if (old.solarWings() > 0) {
            out.add("wings_delta");
        }
        return fresh(out);
    }

    public CraftDesign {
        parts = canonical(parts);
    }

    /** Known modules only, one per slot (bodies up to three), in the record's order. */
    private static List<String> canonical(List<String> names) {
        ShipModule nose = null, engine = null;
        List<ShipModule> bodies = new ArrayList<>();
        ShipModule[] hanging = new ShipModule[ShipModule.Slot.values().length];
        for (String n : names) {
            ShipModule m = ShipModule.get(n).orElse(null);
            if (m == null || m.slot() == ShipModule.Slot.ADAPTER) {
                continue;
            }
            switch (m.slot()) {
                case NOSE -> nose = nose == null ? m : nose;
                case ENGINE -> engine = engine == null ? m : engine;
                case TANK, CARGO, HAB -> {
                    if (bodies.size() < MAX_BODIES) {
                        bodies.add(m);
                    }
                }
                default -> {
                    if (hanging[m.slot().ordinal()] == null) {
                        hanging[m.slot().ordinal()] = m;
                    }
                }
            }
        }
        List<String> out = new ArrayList<>();
        if (nose != null) {
            out.add(nose.id());
        }
        bodies.forEach(b -> out.add(b.id()));
        if (engine != null) {
            out.add(engine.id());
        }
        for (ShipModule m : hanging) {
            if (m != null) {
                out.add(m.id());
            }
        }
        return List.copyOf(out);
    }

    /** The modules, nose first (collars not included: the assembler adds them). */
    public List<ShipModule> modules() {
        return parts.stream().map(ShipModule::get).flatMap(Optional::stream).toList();
    }

    /** The craft layout the spacecraft carries and draws ("spacebreaker:ship/&lt;id&gt;", collars included). */
    public List<ResourceLocation> layout() {
        List<ShipModule> mods = modules();
        List<ResourceLocation> out = new ArrayList<>();
        ShipAssembler.spineOf(mods).forEach(m -> out.add(m.layoutId()));
        mods.stream().filter(m -> !m.slot().spine).forEach(m -> out.add(m.layoutId()));
        return out;
    }

    /** The module in a garage slot, if any. */
    public Optional<ShipModule> get(GarageSlot slot) {
        List<ShipModule> mods = modules();
        if (slot.body()) {
            List<ShipModule> bodies = mods.stream().filter(GarageSlot.BODY_1::fits).toList();
            int i = slot.ordinal() - GarageSlot.BODY_1.ordinal();
            return i < bodies.size() ? Optional.of(bodies.get(i)) : Optional.empty();
        }
        return mods.stream().filter(slot::fits).findFirst();
    }

    /**
     * This design with a slot changed; {@code module} empty clears it. A body slot past the last body adds one at
     * the end; clearing a body closes the gap.
     */
    public CraftDesign with(GarageSlot slot, Optional<ShipModule> module) {
        if (module.isPresent() && !slot.fits(module.get())) {
            return this;
        }
        ShipModule nose = get(GarageSlot.NOSE).orElse(null), engine = get(GarageSlot.ENGINE).orElse(null);
        List<ShipModule> bodies = new ArrayList<>(modules().stream().filter(GarageSlot.BODY_1::fits).toList());
        List<ShipModule> hanging = new ArrayList<>(modules().stream().filter(m -> !m.slot().spine).toList());
        switch (slot) {
            case NOSE -> nose = module.orElse(null);
            case ENGINE -> engine = module.orElse(null);
            case BODY_1, BODY_2, BODY_3 -> {
                int i = slot.ordinal() - GarageSlot.BODY_1.ordinal();
                if (module.isEmpty()) {
                    if (i < bodies.size()) {
                        bodies.remove(i);
                    }
                } else if (i < bodies.size()) {
                    bodies.set(i, module.get());
                } else {
                    bodies.add(module.get());
                }
            }
            default -> {
                hanging.removeIf(slot::fits);
                module.ifPresent(hanging::add);
            }
        }
        List<String> out = new ArrayList<>();
        if (nose != null) {
            out.add(nose.id());
        }
        bodies.forEach(b -> out.add(b.id()));
        if (engine != null) {
            out.add(engine.id());
        }
        hanging.forEach(h -> out.add(h.id()));
        // a paint the player never picked follows the craft's line (a new nose can change it)
        return paintChosen ? new CraftDesign(out, paint, true) : fresh(out);
    }

    /** This design in a paint the player picked. */
    public CraftDesign withPaint(ShipPaint p) {
        return new CraftDesign(parts, p, true);
    }

    public ShipStats stats() {
        return ShipStats.of(modules());
    }

    /** Length along the craft in blocks, collars included. */
    public float length() {
        return ShipAssembler.layout(modules()).length();
    }

    /** What keeps the design from being built (translation keys); empty when it can be. */
    public List<String> problems() {
        List<String> out = new ArrayList<>();
        String k = "ship.spacebreaker.problem.";
        if (get(GarageSlot.NOSE).isEmpty()) {
            out.add(k + "nose");
        }
        if (get(GarageSlot.ENGINE).isEmpty()) {
            out.add(k + "engine");
        }
        if (stats().propKg() <= 0) {
            out.add(k + "tank");
        }
        if (get(GarageSlot.RCS).isEmpty()) {
            out.add(k + "rcs_module");
        }
        if (length() > Berths.MAX_LENGTH) {
            out.add(k + "too_long");
        }
        return out;
    }
}
