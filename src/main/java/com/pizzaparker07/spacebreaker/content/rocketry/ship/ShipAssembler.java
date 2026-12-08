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
    /** A module in place: its rear ring at {@code z} (blocks, craft frame), its axis at {@code axisY}. */
    public record Placed(ShipModule module, float z, float axisY) {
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
        for (ShipModule m : noseFirst) {
            if (!m.slot().spine) {
                radius = Math.max(radius, m.radius());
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
                out.add(new Placed(m, at, axis));
            }
        }
        return new Layout(List.copyOf(out), length, axis, radius);
    }
}
