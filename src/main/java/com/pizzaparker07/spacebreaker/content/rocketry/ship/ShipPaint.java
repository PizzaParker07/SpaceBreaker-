package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A craft's paint job, picked in the garage: three colours from one shared palette (the hull, the trim, the stripe),
 * how they are laid over the hull, an emblem on the flanks and how worn the paint is. Every module carries a paint
 * mask (zone, place along the hull, angle round it), so the same paint fits any mix of the two lines.
 *
 * @param primary   palette index of the hull colour
 * @param secondary palette index of the trim colour
 * @param stripe    palette index of the stripe colour
 * @param pattern   how the colours are laid out ({@link #PATTERNS})
 * @param emblem    the flank emblem ({@link #EMBLEMS}; 0 none)
 * @param wear      0 factory fresh, 1 chipped edges, 2 chipped and sooty
 */
public record ShipPaint(int primary, int secondary, int stripe, int pattern, int emblem, int wear) {
    /**
     * The palette: muted service colours first, then the bright ones. The same for both lines. (Kept to sixteen so a
     * paint job reads at a glance.)
     */
    public static final int[] PALETTE = {
            0xE8EAEC, // white
            0xB9BEC4, // light grey
            0x6E757D, // gunmetal
            0x2A2E34, // graphite
            0x14161A, // black
            0x5B6B4A, // olive
            0x7A6A52, // desert tan
            0x2F4A6B, // navy
            0x2F7BE0, // bright blue
            0x22B8C8, // cyan
            0x3BC45A, // green
            0xF2D13A, // yellow
            0xF28A1E, // orange
            0xD8322E, // red
            0xC23C9A, // magenta
            0x7A4BD8, // violet
    };
    /** Pattern names (translation suffixes), in order. */
    public static final String[] PATTERNS = {"solid", "split", "stripes", "chevron", "band", "camo"};
    /** Emblem names (translation suffixes), in order; the first is none. */
    public static final String[] EMBLEMS = {"none", "star", "arrow", "circle", "wing", "bolt"};
    /** Wear names (translation suffixes), in order. */
    public static final String[] WEARS = {"fresh", "chipped", "sooty"};

    /** The first factory paint (white hull, graphite trim, orange stripe): what a design saved without paint loads with. */
    public static final ShipPaint DEFAULT = new ShipPaint(0, 3, 12, 1, 0, 1);
    /** Each line's factory paint (change them here). Military: gunmetal over light grey, orange stripe, dark belly. */
    public static final ShipPaint MILITARY_DEFAULT = new ShipPaint(2, 1, 12, 1, 0, 0);
    /** Civil / science: white over light grey, blue stripe, a band round the middle. */
    public static final ShipPaint CIVIL_DEFAULT = new ShipPaint(0, 1, 8, 4, 0, 0);

    /** The factory paint of a line. */
    public static ShipPaint defaultFor(ShipModule.Line line) {
        return line == ShipModule.Line.CIVIL ? CIVIL_DEFAULT : MILITARY_DEFAULT;
    }

    public static final Codec<ShipPaint> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("primary", DEFAULT.primary).forGetter(ShipPaint::primary),
            Codec.INT.optionalFieldOf("secondary", DEFAULT.secondary).forGetter(ShipPaint::secondary),
            Codec.INT.optionalFieldOf("stripe", DEFAULT.stripe).forGetter(ShipPaint::stripe),
            Codec.INT.optionalFieldOf("pattern", DEFAULT.pattern).forGetter(ShipPaint::pattern),
            Codec.INT.optionalFieldOf("emblem", DEFAULT.emblem).forGetter(ShipPaint::emblem),
            Codec.INT.optionalFieldOf("wear", DEFAULT.wear).forGetter(ShipPaint::wear)
    ).apply(i, ShipPaint::new));
    public static final StreamCodec<ByteBuf, ShipPaint> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShipPaint::primary,
            ByteBufCodecs.VAR_INT, ShipPaint::secondary,
            ByteBufCodecs.VAR_INT, ShipPaint::stripe,
            ByteBufCodecs.VAR_INT, ShipPaint::pattern,
            ByteBufCodecs.VAR_INT, ShipPaint::emblem,
            ByteBufCodecs.VAR_INT, ShipPaint::wear,
            ShipPaint::new);

    /** Out-of-range values (an old save, a bad packet) fall back into range. */
    public ShipPaint {
        primary = Math.floorMod(primary, PALETTE.length);
        secondary = Math.floorMod(secondary, PALETTE.length);
        stripe = Math.floorMod(stripe, PALETTE.length);
        pattern = Math.floorMod(pattern, PATTERNS.length);
        emblem = Math.floorMod(emblem, EMBLEMS.length);
        wear = Math.floorMod(wear, WEARS.length);
    }

    public ShipPaint withPrimary(int c) {
        return new ShipPaint(c, secondary, stripe, pattern, emblem, wear);
    }

    public ShipPaint withSecondary(int c) {
        return new ShipPaint(primary, c, stripe, pattern, emblem, wear);
    }

    public ShipPaint withStripe(int c) {
        return new ShipPaint(primary, secondary, c, pattern, emblem, wear);
    }

    public ShipPaint withPattern(int p) {
        return new ShipPaint(primary, secondary, stripe, p, emblem, wear);
    }

    public ShipPaint withEmblem(int e) {
        return new ShipPaint(primary, secondary, stripe, pattern, e, wear);
    }

    public ShipPaint withWear(int w) {
        return new ShipPaint(primary, secondary, stripe, pattern, emblem, w);
    }

    /** RGB of a palette entry. */
    public static int rgb(int index) {
        return PALETTE[Math.floorMod(index, PALETTE.length)];
    }

    /**
     * Which of the three colours a painted texel takes, from its mask: its zone (1 hull, 2 trim, 3 stripe), its place
     * along the hull (0..1, tail to nose) and its angle round the axis (0..1). Returns 0, 1 or 2 (primary, secondary,
     * stripe). Pure arithmetic, so the server and any test agree with what the client draws.
     */
    public int colourSlot(int zone, double along, double around) {
        return colourSlot(zone, along, around, 12);
    }

    /**
     * As above for a craft {@code length} blocks long (the camouflage's blots are sized by it). Camouflage uses only
     * the hull and trim colours, on the stripe zone too.
     */
    public int colourSlot(int zone, double along, double around, double length) {
        if ("camo".equals(PATTERNS[pattern])) {
            return zone == 2 ? 1 : camo(along * length, around, camoCell(length)) ? 1 : 0;
        }
        if (zone == 3) {
            return 2;
        }
        if (zone == 2) {
            return 1;
        }
        // the hull zone: the pattern decides
        double up = Math.sin(around * Math.PI * 2);   // +1 on top, -1 underneath
        return switch (PATTERNS[pattern]) {
            case "split" -> up < -0.15 ? 1 : 0;                                   // dark belly
            case "stripes" -> Math.abs(Math.sin(around * Math.PI * 2 * 2)) < 0.22 ? 2 : 0;   // racing stripes along the hull
            case "chevron" -> Math.floorMod((int) Math.floor((along * 6 + Math.abs(up) * 1.5)), 2) == 0 ? 0 : 1;
            case "band" -> along > 0.42 && along < 0.58 ? 2 : 0;                  // one wide band round the middle
            default -> 0;
        };
    }

    /**
     * The size of a camouflage blot on a craft this long, blocks: it grows with the craft, but more slowly, so a short
     * craft wears a few big blots and a long one more of them (a fixed number would look like noise on a small hull).
     */
    public static double camoCell(double length) {
        return 1.5 * Math.sqrt(Math.max(4, length));
    }

    /** Whether a point {@code blocks} along the hull and {@code around} (0..1) its axis is in a blot. */
    private static boolean camo(double blocks, double around, double cell) {
        // round the hull, about nine blocks of skin for a craft of these sizes
        double u = blocks / cell, v = around * 9.0 / cell;
        double w = Math.sin(u * 2.1 + v * 1.3) + Math.sin(u * 1.2 - v * 2.4 + 1.7) + 0.6 * Math.sin(u * 3.3 + v * 0.7 + 0.4);
        return w > 0.35;
    }
}
