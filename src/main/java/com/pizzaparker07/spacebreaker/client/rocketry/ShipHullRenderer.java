package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipPart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Draws a shipyard-built craft from its design: each section is the matching rocket part's detailed model, scaled up
 * to the section's size and laid along the craft, tail to nose (+z, the craft's forward), centred on the entity.
 * RCS clusters sit round the cockpit, solar wings round the middle. The parts list is the craft's layout
 * ("spacebreaker:ship/&lt;part&gt;", nose first, then the radial parts).
 */
public final class ShipHullRenderer {
    /** The rocket part model each section borrows, and that model's height in model px (its axis). */
    private record Look(ResourceLocation item, float heightPx) {
    }

    private static final Map<ShipPart, Look> LOOKS = new EnumMap<>(ShipPart.class);
    private static final Map<ResourceLocation, ItemStack> STACKS = new java.util.HashMap<>();

    static {
        LOOKS.put(ShipPart.COCKPIT, new Look(Spacebreaker.id("crew_capsule_large"), 32));
        LOOKS.put(ShipPart.CABIN, new Look(Spacebreaker.id("habitation_module"), 30));
        LOOKS.put(ShipPart.CARGO_BAY, new Look(Spacebreaker.id("cargo_module"), 22));
        LOOKS.put(ShipPart.TANK_SMALL, new Look(Spacebreaker.id("fuel_tank_medium"), 24));
        LOOKS.put(ShipPart.TANK_LARGE, new Look(Spacebreaker.id("fuel_tank_large"), 32));
        LOOKS.put(ShipPart.ENGINE_CHEMICAL, new Look(Spacebreaker.id("methalox_vacuum_engine"), 30));
        LOOKS.put(ShipPart.ENGINE_NUCLEAR, new Look(Spacebreaker.id("nuclear_thermal_engine"), 32));
        LOOKS.put(ShipPart.RCS, new Look(Spacebreaker.id("rcs_thrusters"), 6));
        LOOKS.put(ShipPart.SOLAR_WINGS, new Look(Spacebreaker.id("solar_wings"), 18));
    }

    private ShipHullRenderer() {
    }

    /** The layout entry of a part, as the shipyard writes it. */
    public static ResourceLocation id(ShipPart part) {
        return Spacebreaker.id("ship/" + part.getSerializedName());
    }

    private static ShipPart part(ResourceLocation id) {
        String name = id.getPath().startsWith("ship/") ? id.getPath().substring(5) : id.getPath();
        for (ShipPart p : ShipPart.values()) {
            if (p.getSerializedName().equals(name)) {
                return p;
            }
        }
        return null;
    }

    private static ItemStack stack(ResourceLocation item) {
        return STACKS.computeIfAbsent(item, i -> new ItemStack(BuiltInRegistries.ITEM.get(i)));
    }

    /** Draws the craft; the pose is the entity's (feet at the origin, turned to its yaw, nose towards +z). */
    public static void render(List<ResourceLocation> layout, PoseStack pose, MultiBufferSource buffers, int light) {
        List<ShipPart> stack = new ArrayList<>();
        int rcs = 0, wings = 0;
        for (ResourceLocation id : layout) {
            ShipPart p = part(id);
            if (p == ShipPart.RCS) {
                rcs++;
            } else if (p == ShipPart.SOLAR_WINGS) {
                wings++;
            } else if (p != null) {
                stack.add(p);
            }
        }
        if (stack.isEmpty()) {
            return;
        }
        float total = 0, tallest = 0;
        for (ShipPart p : stack) {
            total += p.length;
            tallest = Math.max(tallest, p.height);
        }
        float axisY = tallest / 2F;
        // tail first, from the back of the craft forwards
        float z = -total / 2F, cockpitZ = 0, midZ = 0, along = 0;
        for (int i = stack.size() - 1; i >= 0; i--) {
            ShipPart p = stack.get(i);
            section(p, pose, buffers, light, axisY, z, p.length, p.width / 2F);
            if (p == ShipPart.COCKPIT) {
                cockpitZ = z + p.length * 0.3F;
            }
            along += p.length;
            if (midZ == 0 && along >= total / 2F) {
                midZ = z + p.length / 2F;
            }
            z += p.length;
        }
        float radius = stack.get(0).width / 2F;
        for (int k = 0; k < rcs; k++) {
            radial(LOOKS.get(ShipPart.RCS), pose, buffers, light, axisY, cockpitZ, radius, k * 360F / Math.max(1, rcs) + 45F, 3F);
        }
        float hullR = 0;
        for (ShipPart p : stack) {
            hullR = Math.max(hullR, p.width / 2F);
        }
        for (int k = 0; k < wings; k++) {
            float dz = (k - (wings - 1) / 2F) * 3.2F;
            radial(LOOKS.get(ShipPart.SOLAR_WINGS), pose, buffers, light, axisY, midZ + dz, 0, 90F, 3.4F);
        }
    }

    /** One section: its part model scaled to `length` along the craft and `radius` across. */
    private static void section(ShipPart p, PoseStack pose, MultiBufferSource buffers, int light, float axisY, float z, float length, float radius) {
        Look look = LOOKS.get(p);
        pose.pushPose();
        pose.translate(0, axisY, z);
        pose.mulPose(Axis.XP.rotationDegrees(90F));   // the model's up runs along the craft
        pose.scale(radius, length * 16F / look.heightPx(), radius);
        draw(look, pose, buffers, light);
        pose.popPose();
    }

    /** A radial part at `zAt` along the craft, turned `angle` degrees round it, `radius` out from the axis. */
    private static void radial(Look look, PoseStack pose, MultiBufferSource buffers, int light, float axisY, float zAt, float radius, float angle, float scale) {
        pose.pushPose();
        pose.translate(0, axisY, zAt);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        pose.translate(0, radius, 0);
        pose.scale(scale, scale, scale);
        draw(look, pose, buffers, light);
        pose.popPose();
    }

    private static void draw(Look look, PoseStack pose, MultiBufferSource buffers, int light) {
        ItemStack s = stack(look.item());
        if (s.isEmpty()) {
            return;
        }
        ItemRenderer items = Minecraft.getInstance().getItemRenderer();
        // item models are drawn around (0.5, 0.5, 0.5): shift so model (8, 0, 8) sits on the origin
        pose.translate(0, 0.5, 0);
        items.render(s, ItemDisplayContext.NONE, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, items.getModel(s, null, null, 0));
    }
}
