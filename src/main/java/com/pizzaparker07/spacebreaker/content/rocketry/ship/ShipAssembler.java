package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Lays a craft's modules out in the craft's frame: the spine end to end along z from the tail, centred on the
 * craft (z 0 is the middle of its length), the axis high enough that the widest module clears the ground (feet at
 * y 0). One layout serves the garage preview, the bay hologram and the flying craft alike.
 */
public final class ShipAssembler {
    /**
     * A module in place: its rear ring at {@code z} (blocks, craft frame), its axis at {@code axisY}. A part hanging on
     * a round civil body is fitted to it: moved up or down by {@code lift} and grown by {@code scale} about the axis
     * (and its own middle along z), so it stands as far out of the wide body as it was drawn to stand out of a flat one.
     */
    public record Placed(ShipModule module, float z, float axisY, float lift, float scale) {
        public Placed(ShipModule module, float z, float axisY) {
            this(module, z, axisY, 0, 1);
        }
    }

    /** The flat military body the hanging parts were drawn on: its reach below and above the axis, blocks. */
    static final float DRAWN_ON_RADIUS = 1.15F, DRAWN_ON_TOP = 1.45F;
    /** Half the widest a fitted part may grow to (the berth is 13 blocks across). */
    static final float MAX_HALF_WIDTH = 6.4F;

    /** How a hanging part is fitted to the body it hangs on: {lift, scale}. Parts on military bodies are left as drawn. */
    static float[] fit(ShipModule part, ShipModule body) {
        if (body == null || body.line() != ShipModule.Line.CIVIL || part.slot().spine) {
            return new float[]{0, 1};
        }
        float r = Math.max(DRAWN_ON_RADIUS, body.radius()), grow = r - DRAWN_ON_RADIUS;
        float top = Math.max(DRAWN_ON_TOP, CraftSpec.top(body));
        return switch (part.slot()) {
            case SENSOR -> new float[]{top - DRAWN_ON_TOP, 1};
            case LEGS, HARDPOINT -> new float[]{-grow, 1};
            case WINGS, RCS -> {
                float half = CraftSpec.halfWidth(part), reach = Math.max(0.2F, half - DRAWN_ON_RADIUS);
                float scale = Math.min((r + reach) / half, MAX_HALF_WIDTH / half);
                yield new float[]{0, Math.max(1, scale)};
            }
            default -> new float[]{0, 1};
        };
    }

    /** A laid-out craft: its modules, length and the height of its axis above its feet (blocks). */
    public record Layout(List<Placed> parts, float length, float axisY, float radius) {
        public static final Layout EMPTY = new Layout(List.of(), 0, 0, 0);
    }

    private ShipAssembler() {
    }

    /** The modules a craft layout names, nose first (entries that are not modules are left out). */
    public static List<ShipModule> modules(List<ResourceLocation> layout) {
        List<ShipModule> out = new ArrayList<>();
        for (ResourceLocation id : layout) {
            ShipModule.of(id).ifPresent(out::add);
        }
        return out;
    }

    /**
     * The spine with a collar wherever two neighbours are of different lines (a round module next to a flat one):
     * the collar's rear end matches the module behind it, its front end the module ahead.
     */
    public static List<ShipModule> withAdapters(List<ShipModule> spineNoseFirst) {
        List<ShipModule> out = new ArrayList<>();
        for (int i = 0; i < spineNoseFirst.size(); i++) {
            ShipModule m = spineNoseFirst.get(i);
            out.add(m);
            if (i + 1 < spineNoseFirst.size()) {
                ShipModule behind = spineNoseFirst.get(i + 1);
                if (behind.line() != m.line()) {
                    out.add(behind.line() == ShipModule.Line.CIVIL ? ShipModule.ADAPTER_ROUND_FLAT : ShipModule.ADAPTER_FLAT_ROUND);
                }
            }
        }
        return out;
    }

    /**
     * The spine of a design, nose first, with its collars: the spine modules it names (any collars it names are
     * dropped: they are always worked out here) and a collar between each two neighbours of different lines.
     */
    public static List<ShipModule> spineOf(List<ShipModule> noseFirst) {
        return withAdapters(noseFirst.stream().filter(m -> m.slot().spine && m.slot() != ShipModule.Slot.ADAPTER).toList());
    }

    /** Lays out spine modules given nose first. */
    public static Layout layout(List<ShipModule> noseFirst) {
        List<ShipModule> spine = spineOf(noseFirst);
        // (a layout lists the spine nose first, then the modules that hang on it)
        if (spine.isEmpty()) {
            // modules that hang on a spine, shown on their own (a garage preview): centred
            float r = 0;
            List<Placed> out = new ArrayList<>();
            for (ShipModule m : noseFirst) {
                r = Math.max(r, m.radius());
            }
            for (ShipModule m : noseFirst) {
                out.add(new Placed(m, -m.length() / 2, r + 0.1F));
            }
            float len = (float) noseFirst.stream().mapToDouble(ShipModule::length).max().orElse(0);
            return out.isEmpty() ? Layout.EMPTY : new Layout(List.copyOf(out), len, r + 0.1F, r);
        }
        float length = 0, radius = 0;
        for (ShipModule m : spine) {
            length += m.length();
            radius = Math.max(radius, m.radius());
        }
        // the body the hanging parts sit on (the rearmost one), and how far each reaches down once fitted to it
        ShipModule bodyModule = null;
        for (ShipModule m : spine) {
            if (m.slot() == ShipModule.Slot.TANK || m.slot() == ShipModule.Slot.HAB || m.slot() == ShipModule.Slot.CARGO) {
                bodyModule = m;
            }
        }
        for (ShipModule m : noseFirst) {
            if (!m.slot().spine) {
                float[] f = fit(m, bodyModule);
                radius = Math.max(radius, m.radius() * f[1] - f[0]);
            }
        }
        float axis = radius + 0.1F;
        List<Placed> out = new ArrayList<>();
        float z = -length / 2;
        Placed body = null;
        for (int i = spine.size() - 1; i >= 0; i--) {
            ShipModule m = spine.get(i);
            Placed p = new Placed(m, z, axis);
            out.add(p);
            if (body == null && (m.slot() == ShipModule.Slot.TANK || m.slot() == ShipModule.Slot.HAB || m.slot() == ShipModule.Slot.CARGO)) {
                body = p;
            }
            z += m.length();
        }
        // modules that hang on the spine (wings...) sit over the middle of the rearmost body module, or of the craft
        for (ShipModule m : noseFirst) {
            if (!m.slot().spine) {
                float at = body != null ? body.z() + (body.module().length() - m.length()) / 2 : -m.length() / 2;
                float[] f = fit(m, body != null ? body.module() : null);
                out.add(new Placed(m, at, axis, f[0], f[1]));
            }
        }
        return new Layout(List.copyOf(out), length, axis, radius);
    }
}
