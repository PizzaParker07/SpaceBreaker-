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

    /** How far behind the eyes the hull is still drawn for a first-person crew member, blocks. */
    static final double EYE_CLEARANCE = 0.25;

    /** While drawing the standard hull around a first-person crew member: cubes reaching past this z are left out. */
    private double hideBeyond = Double.NaN;

    /**
     * True while this client's camera is a first-person crew member of the craft. A hull renderer should then leave
     * out what is around and ahead of {@link #cameraEye the eyes} (the nose, the cockpit's walls), so the view is clear.
     */
    public static boolean cameraInside(ShipEntity ship) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        var camera = mc.getCameraEntity();
        return mc.options.getCameraType().isFirstPerson() && camera != null && camera.getVehicle() == ship;
    }

    /** The first-person crew member's eyes in the craft frame (blocks, nose +z), or null when the camera is outside. */
    @Nullable
    public static net.minecraft.world.phys.Vec3 cameraEye(ShipEntity ship) {
        return cameraInside(ship) ? ship.eyeOf(net.minecraft.client.Minecraft.getInstance().getCameraEntity()) : null;
    }

    /** How far forward (craft frame z, blocks) a cube of the standard model reaches. */
    static double front(software.bernie.geckolib.cache.object.GeoCube cube) {
        double z = Double.NEGATIVE_INFINITY;
        for (var quad : cube.quads()) {
            if (quad == null) {
                continue;   // a face the model leaves out
            }
            for (var v : quad.vertices()) {
                // the model's z runs from the nose backwards
                z = Math.max(z, -v.position().z());
            }
        }
        return z;
    }

    @Override
    public void renderCube(PoseStack pose, software.bernie.geckolib.cache.object.GeoCube cube, com.mojang.blaze3d.vertex.VertexConsumer buffer,
                           int light, int overlay, int colour) {
        if (!Double.isNaN(hideBeyond) && front(cube) > hideBeyond) {
            return;   // around or ahead of a first-person crew member's eyes
        }
        super.renderCube(pose, cube, buffer, light, overlay, colour);
    }

    @Override
    public void render(ShipEntity ship, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        net.minecraft.world.phys.Vec3 eye = cameraEye(ship);
        hideBeyond = eye == null ? Double.NaN : eye.z - EYE_CLEARANCE;
        try {
            draw(ship, yaw, partialTick, pose, buffers, light);
        } finally {
            hideBeyond = Double.NaN;
        }
    }

    private void draw(ShipEntity ship, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        List<ResourceLocation> parts = ship.layout();
        HullRenderer h = hull;
        if (h != null && !parts.isEmpty()) {
            pose.pushPose();
            hullFrame(ship, pose, partialTick);
            h.render(ship, parts, pose, buffers, light, partialTick);
            plumes(ship, pose, buffers, partialTick, false);
            pose.popPose();
            return;
        }
        super.render(ship, yaw, partialTick, pose, buffers, light);
        // the standard hull's plume, in the same frame as the model (yaw, then pitch in space)
        pose.pushPose();
        hullFrame(ship, pose, partialTick);
        plumes(ship, pose, buffers, partialTick, true);
        pose.popPose();
    }

    /**
     * Turns a pose into the craft frame as the hull is drawn: yaw, then in space pitch about the hull's middle (the
     * same turn {@link ShipEntity#toWorld} gives the crew's eyes).
     */
    public static void hullFrame(ShipEntity ship, PoseStack pose, float partialTick) {
        pose.mulPose(Axis.YP.rotationDegrees(-ship.hullYaw(partialTick)));
        float pitch = ship.hullPitch(partialTick);
        if (pitch != 0) {
            float pivot = (float) ship.pitchPivot();
            pose.translate(0, pivot, 0);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.translate(0, -pivot, 0);
        }
    }

    /** Where the standard hull's bell ends, craft frame (feet at the origin, nose +z), and its plume size. */
    static final net.minecraft.world.phys.Vec3 STANDARD_NOZZLE = new net.minecraft.world.phys.Vec3(0, 1.5, -3.25);
    static final float STANDARD_NOZZLE_SCALE = 1.35F;

    /**
     * Exhaust plumes ({@link PlumeRenderer}): out of each nozzle the shipyard gave a designed hull
     * ({@link ShipEntity#nozzles()}), or out of the standard hull's bell. The pose is the craft's frame turned by yaw.
     */
    private static void plumes(ShipEntity ship, PoseStack pose, MultiBufferSource buffers, float partialTick, boolean standard) {
        float throttle = ship.throttle(partialTick);
        if (throttle <= 0.01F) {
            return;
        }
        boolean vacuum = com.pizzaparker07.spacebreaker.core.env.Environment.isVacuum(ship.level());
        float time = ship.tickCount + partialTick;
        if (standard) {
            PlumeRenderer.render(pose, buffers, STANDARD_NOZZLE, new net.minecraft.world.phys.Vec3(0, 0, -1), STANDARD_NOZZLE_SCALE,
                    throttle, vacuum, time);
            return;
        }
        for (ShipEntity.Nozzle n : ship.nozzles()) {
            PlumeRenderer.render(pose, buffers, n.pos(), n.dir(), n.scale(), throttle, vacuum, time);
        }
    }

    /**
     * In space, pitch with the hull (about its middle), so a burn points the engine where it
     * pushes. On a surface the hull stays level on its landing legs' line, whatever the pilot looks at.
     */
    @Override
    protected void applyRotations(ShipEntity ship, PoseStack pose, float ageInTicks, float rotationYaw, float partialTick, float nativeScale) {
        super.applyRotations(ship, pose, ageInTicks, rotationYaw, partialTick, nativeScale);
        float pitch = ship.hullPitch(partialTick);
        if (pitch == 0) {
            return;
        }
        float pivot = (float) ship.pitchPivot();
        pose.translate(0, pivot, 0);
        pose.mulPose(Axis.XP.rotationDegrees(-pitch));
        pose.translate(0, -pivot, 0);
    }
}
