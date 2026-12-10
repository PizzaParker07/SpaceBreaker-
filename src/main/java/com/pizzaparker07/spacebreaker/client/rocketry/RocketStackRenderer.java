package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.design.RocketGeometry;
import com.pizzaparker07.spacebreaker.content.rocketry.design.RocketLayout;
import com.pizzaparker07.spacebreaker.content.rocketry.part.PartType;
import com.pizzaparker07.spacebreaker.content.rocketry.part.RocketPart;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws a rocket (or part of one) from its parts' 3D item models, stacked as {@link RocketGeometry} says.
 * Used by the rocket entity, spent stages and the assembler preview. Origin = centre of the bottom.
 */
public final class RocketStackRenderer {
    public static final ResourceLocation PLUME = Spacebreaker.id("textures/entity/rocket_plume.png");
    public static final ResourceLocation PLUME_NUCLEAR = Spacebreaker.id("textures/entity/rocket_plume_nuclear.png");
    private static final Map<ResourceLocation, ItemStack> STACKS = new HashMap<>();

    private RocketStackRenderer() {
    }

    private static ItemStack stackFor(ResourceLocation model) {
        return STACKS.computeIfAbsent(model, id -> new ItemStack(BuiltInRegistries.ITEM.get(id)));
    }

    /**
     * @param legs 0 = stowed, 1 = deployed landing legs
     */
    public static void render(RocketLayout layout, RocketGeometry geometry, PoseStack pose, MultiBufferSource buffers,
                              int light, float legs) {
        render(layout, geometry, pose, buffers, light, legs, Integer.MAX_VALUE);
    }

    /** Draws the parts below index {@code skipFrom} (the cockpit view leaves out the capsule around the camera). */
    public static void render(RocketLayout layout, RocketGeometry geometry, PoseStack pose, MultiBufferSource buffers,
                              int light, float legs, int skipFrom) {
        ItemRenderer items = Minecraft.getInstance().getItemRenderer();
        for (RocketGeometry.Placement p : geometry.placements()) {
            if (p.part() >= skipFrom) {
                continue;
            }
            RocketPart part = layout.parts().get(p.part());
            ItemStack stack = stackFor(part.model());
            if (stack.isEmpty()) {
                continue;
            }
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(p.yaw()));
            pose.translate(0, p.y() / 16.0, 0);
            if (part.type() == PartType.LANDING_LEGS && legs > 0) {
                // swing out around the hinge at the top of the leg and slide the inner strut down
                double hingeY = 20 / 16.0, hingeZ = -9 / 16.0;
                pose.translate(0, -legs * 10 / 16.0, 0);
                pose.translate(0, hingeY, hingeZ);
                pose.mulPose(Axis.XP.rotationDegrees(-28F * legs));
                pose.translate(0, -hingeY, -hingeZ);
            }
            // item models are drawn around (0.5, 0.5, 0.5): shift so model (8, 0, 8) sits on our origin
            pose.translate(0, 0.5, 0);
            BakedModel model = items.getModel(stack, null, null, 0);
            items.render(stack, ItemDisplayContext.NONE, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, model);
            pose.popPose();
        }
    }

    /** Exhaust plume under every engine of the lowest stage (vacuum plumes are wider and paler). */
    public static void renderPlume(RocketLayout layout, RocketGeometry geometry, int activeStage, PoseStack pose,
                                   MultiBufferSource buffers, float time, float strength, boolean vacuum) {
        renderPlume(layout, geometry, activeStage, pose, buffers, time, strength, vacuum, Float.MAX_VALUE);
    }

    /** As above, the flame stopping a block into the ground {@code ground} blocks below the rocket's base (the trench). */
    public static void renderPlume(RocketLayout layout, RocketGeometry geometry, int activeStage, PoseStack pose,
                                   MultiBufferSource buffers, float time, float strength, boolean vacuum, float ground) {
        if (activeStage >= layout.stages().size() || strength <= 0) {
            return;
        }
        RocketLayout.Stage stage = layout.stages().get(activeStage);
        for (RocketGeometry.Placement p : geometry.placements()) {
            if (p.part() < stage.firstPart() || p.part() > stage.lastPart()) {
                continue;
            }
            RocketPart part = layout.parts().get(p.part());
            if (!part.isEngine()) {
                continue;
            }
            float r = part.nozzle() / 16F;
            float flicker = 0.9F + 0.1F * Mth.sin(time * 2.3F) + 0.05F * Mth.sin(time * 7.1F);
            boolean nuclear = part.propellant() == com.pizzaparker07.spacebreaker.content.rocketry.part.Propellant.NUCLEAR;
            float length = (vacuum ? 3.2F : 8.5F) * strength * flicker;
            float width = r * (vacuum ? 2.2F : 1.45F);
            length = Math.max(0.5F, Math.min(length, ground + (float) p.y() / 16F + 1F));
            pose.pushPose();
            pose.translate(0, p.y() / 16.0, 0);
            if (nuclear) {
                // hot hydrogen is nearly invisible: a thin, faint blue-violet glow, then a dull red glow at the nozzle lip
                // (one buffer at a time: asking for the next one ends the previous)
                VertexConsumer hydrogen = buffers.getBuffer(RenderType.entityTranslucentEmissive(PLUME_NUCLEAR));
                for (int k = 0; k < 4; k++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(k * 45F + time * 3F));
                    plane(hydrogen, pose.last().pose(), pose.last(), r * 0.85F, r * 1.25F, length, 0.8F, 255, 255, 255);
                    pose.popPose();
                }
                VertexConsumer lip = buffers.getBuffer(RenderType.entityTranslucentEmissive(PLUME));
                for (int k = 0; k < 4; k++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(k * 45F));
                    plane(lip, pose.last().pose(), pose.last(), r * 0.98F, r * 0.92F, 0.2F, 0.5F, 255, 110, 80);
                    pose.popPose();
                }
                pose.popPose();
                continue;
            }
            if (vacuum) {
                // in vacuum the same plume as the spacecraft's: glowing cones that spread wide and fade, no texture
                // (in air the textured flame stays: an added glow would vanish against a bright day sky)
                com.pizzaparker07.spacebreaker.client.spaceflight.PlumeRenderer.render(pose, buffers, net.minecraft.world.phys.Vec3.ZERO,
                        new net.minecraft.world.phys.Vec3(0, -1, 0), r / com.pizzaparker07.spacebreaker.client.spaceflight.PlumeRenderer.RADIUS,
                        strength, true, time);
                pose.popPose();
                continue;
            }
            VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(PLUME));
            for (int k = 0; k < 4; k++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(k * 45F + time * 3F));
                plane(vc, pose.last().pose(), pose.last(), r * 0.95F, width, length, vacuum ? 0.75F : 1F, 255, 255, 255);
                pose.popPose();
            }
            if (!vacuum) {
                // the glowing envelope of a sea-level flame: long, wide and added on top, a bright exhaust column
                // (blended, not added: an added glow vanishes against a bright day sky)
                VertexConsumer glow = buffers.getBuffer(RenderType.entityTranslucentEmissive(PLUME));
                for (int k = 0; k < 4; k++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(k * 45F + 22.5F - time * 2F));
                    plane(glow, pose.last().pose(), pose.last(), r * 1.1F, r * 2.3F, length * 1.35F, 0.6F * strength, 255, 150, 60);
                    pose.popPose();
                }
                // the white-hot core: short, narrow and added on top, so it glows even at night
                VertexConsumer core = buffers.getBuffer(RenderType.eyes(PLUME));
                for (int k = 0; k < 3; k++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(k * 60F + time * 5F));
                    plane(core, pose.last().pose(), pose.last(), r * 0.8F, r * 0.45F, length * 0.75F, strength, 255, 235, 200);
                    pose.popPose();
                }
            }
            pose.popPose();
        }
    }

    private static void plane(VertexConsumer vc, Matrix4f m, PoseStack.Pose last, float top, float bottom, float length, float alpha,
                              int r, int g, int b) {
        int a = (int) (alpha * 255);
        // a tapered quad: nozzle width at the top, wider (or narrower) at the bottom; the colour tints the texture
        vertex(vc, m, last, -top, 0, 0, 0, a, r, g, b);
        vertex(vc, m, last, top, 0, 1, 0, a, r, g, b);
        vertex(vc, m, last, bottom, -length, 1, 1, a, r, g, b);
        vertex(vc, m, last, -bottom, -length, 0, 1, a, r, g, b);
        // back face
        vertex(vc, m, last, -bottom, -length, 0, 1, a, r, g, b);
        vertex(vc, m, last, bottom, -length, 1, 1, a, r, g, b);
        vertex(vc, m, last, top, 0, 1, 0, a, r, g, b);
        vertex(vc, m, last, -top, 0, 0, 0, a, r, g, b);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, PoseStack.Pose last, float x, float y, float u, float v, int a, int r, int g, int b) {
        vc.addVertex(m, x, y, 0).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0).setNormal(last, 0, 0, 1);
    }
}
