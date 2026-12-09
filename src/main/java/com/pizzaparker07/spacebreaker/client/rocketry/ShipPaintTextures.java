package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.platform.NativeImage;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipModule;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipPaint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A module's texture in a craft's paint: the module's own texture with every texel its paint mask marks recoloured
 * (keeping the texture's shading, panel lines and wear), the pattern laid along the whole craft rather than each
 * module, an emblem on the first body's flanks, and the chosen wear on top. Built once per module, paint and place
 * on the craft, kept while in use (a few dozen at most).
 */
final class ShipPaintTextures {
    private record Key(String module, ShipPaint paint, int along0, int span, boolean emblem, int length) {
    }

    /** A module's source images and the mean brightness of each paint zone in them. */
    private record Source(NativeImage base, NativeImage mask, float[] zoneLight, int flank) {
    }

    private static final int KEEP = 96;
    private static final Map<Key, ResourceLocation> TEXTURES = new LinkedHashMap<>(32, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, ResourceLocation> eldest) {
            if (size() > KEEP) {
                Minecraft.getInstance().getTextureManager().release(eldest.getValue());
                return true;
            }
            return false;
        }
    };
    private static final Map<String, Source> SOURCES = new HashMap<>();
    /** Marker for a module without a paint mask (drawn in its own texture). */
    private static final Source NONE = new Source(null, null, null, 0);
    private static int serial;

    private ShipPaintTextures() {
    }

    static ResourceLocation base(ShipModule module) {
        return Spacebreaker.id("textures/ship/ship_" + module.id() + ".png");
    }

    /**
     * The painted texture of a module.
     *
     * @param along0 where the module's tail sits along the craft (0 tail .. 1 nose)
     * @param span   the module's share of the craft's length
     * @param emblem whether this module carries the emblem
     */
    static ResourceLocation get(ShipModule module, ShipPaint paint, float along0, float span, boolean emblem) {
        Key key = new Key(module.id(), paint, Math.round(along0 * 256), Math.round(span * 256), emblem && paint.emblem() != 0,
                Math.round(span > 0 ? module.length() / span : module.length()));
        ResourceLocation rl = TEXTURES.get(key);
        if (rl != null) {
            return rl;
        }
        Source src = SOURCES.computeIfAbsent(module.id(), id -> load(module));
        if (src == NONE) {
            return base(module);
        }
        NativeImage out = paint(src, paint, key.along0 / 256F, key.span / 256F, key.emblem, module.length(), key.length);
        rl = Spacebreaker.id("ship_paint/" + module.id() + "_" + (serial++));
        Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(out));
        TEXTURES.put(key, rl);
        return rl;
    }

    /** Drops every painted texture and source image (resources reloaded). */
    static void clear() {
        var tm = Minecraft.getInstance().getTextureManager();
        TEXTURES.values().forEach(tm::release);
        TEXTURES.clear();
        SOURCES.values().forEach(s -> {
            if (s != NONE) {
                s.base.close();
                s.mask.close();
            }
        });
        SOURCES.clear();
    }

    /** How many painted texels a module has on its flanks, mid-length: where an emblem would show. */
    static int flank(ShipModule module) {
        return SOURCES.computeIfAbsent(module.id(), id -> load(module)).flank;
    }

    private static Source load(ShipModule module) {
        var rm = Minecraft.getInstance().getResourceManager();
        var maskRl = Spacebreaker.id("textures/ship/ship_" + module.id() + "_paint.png");
        var baseRes = rm.getResource(base(module));
        var maskRes = rm.getResource(maskRl);
        if (baseRes.isEmpty() || maskRes.isEmpty()) {
            return NONE;
        }
        try (InputStream b = baseRes.get().open(); InputStream m = maskRes.get().open()) {
            NativeImage base = NativeImage.read(b), mask = NativeImage.read(m);
            if (base.getWidth() != mask.getWidth() || base.getHeight() != mask.getHeight()) {
                base.close();
                mask.close();
                return NONE;
            }
            double[] sum = new double[4];
            int[] n = new int[4];
            int flank = 0;
            for (int y = 0; y < mask.getHeight(); y++) {
                for (int x = 0; x < mask.getWidth(); x++) {
                    int mp = mask.getPixelRGBA(x, y);
                    int zone = mp & 0xFF;
                    if ((mp >>> 24) == 0 || zone < 1 || zone > 3) {
                        continue;
                    }
                    sum[zone] += light(base.getPixelRGBA(x, y));
                    n[zone]++;
                    double local = ((mp >> 8) & 0xFF) / 255.0, a = ((mp >> 16) & 0xFF) / 255.0 * Math.PI * 2;
                    if (zone == 1 && Math.abs(Math.cos(a)) > 0.8 && local > 0.3 && local < 0.7) {
                        flank++;
                    }
                }
            }
            float[] zl = new float[4];
            for (int z = 1; z < 4; z++) {
                zl[z] = n[z] > 0 ? (float) Math.max(0.05, sum[z] / n[z]) : 1F;
            }
            return new Source(base, mask, zl, flank);
        } catch (Exception e) {
            Spacebreaker.LOGGER.warn("Could not load the paint mask of ship module {}", module.id(), e);
            return NONE;
        }
    }

    /** Brightness of an ABGR texel, 0..1. */
    private static float light(int abgr) {
        int r = abgr & 0xFF, g = (abgr >> 8) & 0xFF, b = (abgr >> 16) & 0xFF;
        return (0.2126F * r + 0.7152F * g + 0.0722F * b) / 255F;
    }

    private static NativeImage paint(Source src, ShipPaint paint, float along0, float span, boolean emblem, float length, float craftLength) {
        int w = src.base.getWidth(), h = src.base.getHeight();
        NativeImage out = new NativeImage(w, h, false);
        out.copyFrom(src.base);
        int[] colours = {ShipPaint.rgb(paint.primary()), ShipPaint.rgb(paint.secondary()), ShipPaint.rgb(paint.stripe())};
        int emblemColour = paint.stripe() != paint.primary() ? colours[2] : colours[1];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int mp = src.mask.getPixelRGBA(x, y);
                int zone = mp & 0xFF;
                if ((mp >>> 24) == 0 || zone < 1 || zone > 3) {
                    continue;
                }
                double local = ((mp >> 8) & 0xFF) / 255.0, around = ((mp >> 16) & 0xFF) / 255.0;
                double along = along0 + local * span;
                int px = src.base.getPixelRGBA(x, y);
                float shade = Math.max(0.35F, Math.min(1.35F, light(px) / src.zoneLight[zone]));
                int rgb = colours[paint.colourSlot(zone, along, around, craftLength)];
                if (emblem && zone == 1 && emblemAt(paint.emblem(), local, around, length)) {
                    rgb = emblemColour;
                }
                float r = ((rgb >> 16) & 0xFF) * shade, g = ((rgb >> 8) & 0xFF) * shade, b = (rgb & 0xFF) * shade;
                if (paint.wear() >= 1) {
                    // chips: small clusters of bare metal
                    float n = noise(x >> 1, y >> 1);
                    if (n > (paint.wear() == 2 ? 0.95F : 0.975F)) {
                        float m = 168 * shade;
                        r = m;
                        g = m + 4;
                        b = m + 10;
                    }
                }
                if (paint.wear() == 2) {
                    // soot: heavier towards the tail, in streaks along the hull
                    double tail = Math.max(0, 1 - along / 0.45);
                    double streak = 0.55 + 0.45 * noise(x >> 2, 7);
                    float k = (float) (1 - 0.6 * tail * streak) * (0.92F + 0.08F * noise(x, y));
                    r *= k;
                    g *= k;
                    b *= k;
                }
                out.setPixelRGBA(x, y, (px & 0xFF000000) | (clamp(b) << 16) | (clamp(g) << 8) | clamp(r));
            }
        }
        return out;
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    /** A steady hash of a texel, 0..1. */
    private static float noise(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFF) / 65535F;
    }

    /**
     * Whether a texel of the emblem's module is part of the emblem: on both flanks, in the middle of the module's
     * length, about a block across and as tall as the flank's middle (half a radian either side of level).
     */
    private static boolean emblemAt(int emblem, double local, double around, float length) {
        double a = around * Math.PI * 2;
        double side = Math.cos(a), up = Math.sin(a);
        if (Math.abs(side) < 0.75) {
            return false;
        }
        double u = 0.5 + (local - 0.5) * length / 1.2;     // along the hull, 1.2 blocks across
        double v = 0.5 + Math.asin(up);                    // up the flank
        if (u < 0 || u > 1 || v < 0 || v > 1) {
            return false;
        }
        double cx = u - 0.5, cy = v - 0.5, r = Math.sqrt(cx * cx + cy * cy), t = Math.atan2(cy, cx);
        return switch (ShipPaint.EMBLEMS[emblem]) {
            case "star" -> r < 0.2 + 0.25 * Math.pow(Math.abs(Math.cos(2.5 * t)), 4);
            case "arrow" -> {
                // a chevron pointing at the nose
                double d = u - 0.25 - Math.abs(cy) * 1.1;
                yield d > 0 && d < 0.28 && Math.abs(cy) < 0.42;
            }
            case "circle" -> r > 0.3 && r < 0.44 || r < 0.14;
            case "wing" -> {
                // two swept bars meeting at a point
                double d = Math.abs(cy) - (0.7 - u) * 0.75;
                yield u > 0.15 && u < 0.85 && Math.abs(d) < 0.07;
            }
            case "bolt" -> {
                // a zig-zag down the flank
                double zig = 0.5 + 0.18 * Math.signum(Math.sin(v * Math.PI * 3));
                yield Math.abs(u - zig - (v - 0.5) * 0.3) < 0.09 && v > 0.08 && v < 0.92;
            }
            default -> false;
        };
    }
}
