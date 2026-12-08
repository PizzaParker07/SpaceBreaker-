package com.pizzaparker07.spacebreaker.client.spaceflight;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import java.util.List;

/**
 * Draws the spacecraft: the standard GeckoLib hull ({@link ShipGeoModel}) pointing where the pilot looks, or, for a
 * craft built from a shipyard design ({@link ShipEntity#layout()}), whatever hull renderer the shipyard registered.
 */
public class ShipRenderer extends GeoEntityRenderer<ShipEntity> {
    /** Draws a hull from a design's parts, in the craft's frame (feet at the origin, nose towards +z). */
    @FunctionalInterface
    public interface HullRenderer {
        void render(ShipEntity ship, List<ResourceLocation> parts, PoseStack pose, MultiBufferSource buffers, int light, float partialTick);
    }

    @Nullable
    private static volatile HullRenderer hull;

    /** Set by the shipyard's client code to draw designed hulls; null to draw the standard hull for every craft. */
    public static void setHullRenderer(@Nullable HullRenderer renderer) {
        hull = renderer;
    }

    public ShipRenderer(EntityRendererProvider.Context context) {
        super(context, new ShipGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        this.shadowRadius = 1.5F;
    }

    @Override
    public void render(ShipEntity ship, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        List<ResourceLocation> parts = ship.layout();
        HullRenderer h = hull;
        if (h != null && !parts.isEmpty()) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partialTick, ship.yRotO, ship.getYRot())));
            h.render(ship, parts, pose, buffers, light, partialTick);
            plumes(ship, pose, buffers, partialTick);
            pose.popPose();
            return;
        }
        super.render(ship, yaw, partialTick, pose, buffers, light);
    }

    /**
     * Exhaust plumes for a designed hull: one out of each nozzle the shipyard gave ({@link ShipEntity#nozzles()}),
     * pointing back (−z), as long as the throttle, full-bright. The standard hull has its own plume in the model.
     */
    private static void plumes(ShipEntity ship, PoseStack pose, MultiBufferSource buffers, float partialTick) {
        float throttle = ship.throttle(partialTick);
        if (throttle <= 0.01F) {
            return;
        }
        var blocks = net.minecraft.client.Minecraft.getInstance().getBlockRenderer();
        var state = net.minecraft.world.level.block.Blocks.SHROOMLIGHT.defaultBlockState();
        float flicker = 0.9F + 0.15F * (float) Math.sin((ship.tickCount + partialTick) * 2.3);
        for (ShipEntity.Nozzle n : ship.nozzles()) {
            pose.pushPose();
            pose.translate(n.pos().x, n.pos().y, n.pos().z);
            // turn the plume's local -z onto the nozzle's direction
            org.joml.Vector3f from = new org.joml.Vector3f(0, 0, -1);
            org.joml.Vector3f to = new org.joml.Vector3f((float) n.dir().x, (float) n.dir().y, (float) n.dir().z);
            pose.mulPose(new org.joml.Quaternionf().rotationTo(from, to));
            float len = 2.5F * n.scale() * throttle * flicker;
            for (int k = 0; k < 3; k++) {
                float w = (0.9F - 0.25F * k) * n.scale(), l = len * (0.45F + 0.3F * k);
                pose.pushPose();
                pose.translate(-w / 2, -w / 2, -l);
                pose.scale(w, w, l);
                blocks.renderSingleBlock(state, pose, buffers, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                        net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            pose.popPose();
        }
    }

    /**
     * In space, pitch with the pilot's view too (about the hull's middle), so a burn points the engine where it
     * pushes. On a surface the hull stays level on its landing legs' line, whatever the pilot looks at.
     */
    @Override
    protected void applyRotations(ShipEntity ship, PoseStack pose, float ageInTicks, float rotationYaw, float partialTick, float nativeScale) {
        super.applyRotations(ship, pose, ageInTicks, rotationYaw, partialTick, nativeScale);
        if (ship.mode() == ShipEntity.SURFACE) {
            return;
        }
        float pitch = Mth.lerp(partialTick, ship.xRotO, ship.getXRot());
        pose.translate(0, 1.5, 0);
        pose.mulPose(Axis.XP.rotationDegrees(-pitch));
        pose.translate(0, -1.5, 0);
    }
}
