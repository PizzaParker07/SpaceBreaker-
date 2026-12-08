package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pizzaparker07.spacebreaker.content.rocketry.base.FloodlightBlock;
import com.pizzaparker07.spacebreaker.content.rocketry.base.FloodlightBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The beam of a floodlight in dusky air: a soft cone of light from the lens, only where there is air to scatter it
 * (none on an airless world) and only as the daylight goes. It fades with distance and is not drawn beyond
 * {@link #VIEW} blocks, so a yard full of floodlights stays cheap. Drawn with the beacon beam render type (translucent,
 * full bright, no depth write), after the shader pack's frame when one is in use.
 */
public class FloodlightBeamRenderer implements BlockEntityRenderer<FloodlightBlockEntity> {
    private static final ResourceLocation BEAM = com.pizzaparker07.spacebreaker.Spacebreaker.id("textures/entity/floodlight_beam.png");
    private static final int VIEW = 96;
    private static final float LENGTH = 11F;
    private static final int SIDES = 16;

    public FloodlightBeamRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(FloodlightBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var level = Minecraft.getInstance().level;
        if (level == null || be.getLevel() != level || level.effects() instanceof com.pizzaparker07.spacebreaker.client.sky.PlanetSkyEffects
                || !level.dimensionType().hasSkyLight()) {
            return;
        }
        // brightest against a dark sky: nothing by day, full at night
        float dusk = Mth.clamp((0.75F - level.getSkyDarken(partialTick)) / 0.45F, 0F, 1F);
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double d = cam.distanceTo(Vec3.atCenterOf(be.getBlockPos()));
        float near = Mth.clamp((float) (VIEW - d) / 32F, 0F, 1F);
        float a = dusk * near;
        if (a <= 0.01F) {
            return;
        }
        Direction facing = be.getBlockState().getValue(FloodlightBlock.FACING);
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(facing.getRotation());
        pose.translate(0, 6 / 16F - 0.5, 0);
        int alpha = (int) (a * 64);
        com.pizzaparker07.spacebreaker.compat.client.LateEffects.drawAfterPack(pose, buffers, (p, b) -> {
            VertexConsumer vc = b.getBuffer(RenderType.beaconBeam(BEAM, true));
            Matrix4f m = p.last().pose();
            float r0 = 0.36F, r1 = 2.6F;
            // the camera in the beam's frame, to soften the strips seen edge-on (the cone's silhouette)
            org.joml.Matrix4f inv = new org.joml.Matrix4f(m).invert();
            org.joml.Vector3f eye = inv.transformPosition(new org.joml.Vector3f(0, 0, 0));
            for (int i = 0; i < SIDES; i++) {
                float a0 = i * Mth.TWO_PI / SIDES, a1 = (i + 1) * Mth.TWO_PI / SIDES, am = (a0 + a1) / 2;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                org.joml.Vector3f mid = new org.joml.Vector3f(Mth.cos(am) * (r0 + r1) / 2, LENGTH / 2, Mth.sin(am) * (r0 + r1) / 2);
                org.joml.Vector3f view = new org.joml.Vector3f(eye).sub(mid).normalize();
                float seen = Math.abs(view.x * Mth.cos(am) + view.z * Mth.sin(am));
                int fa = (int) (alpha * seen * seen);
                if (fa <= 0) {
                    continue;
                }
                // both windings: the beam render type culls back faces
                quad(vc, m, c0 * r0, s0 * r0, c1 * r0, s1 * r0, c1 * r1, s1 * r1, c0 * r1, s0 * r1, fa);
                quad(vc, m, c0 * r1, s0 * r1, c1 * r1, s1 * r1, c1 * r0, s1 * r0, c0 * r0, s0 * r0, -fa);
            }
        });
        pose.popPose();
    }

    /** A strip of the cone: lens edge (0, 1) bright, far edge (2, 3) faded out. A negative alpha marks the far-first winding. */
    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float z0, float x1, float z1, float x2, float z2, float x3, float z3, int alpha) {
        boolean farFirst = alpha < 0;
        int a = Math.abs(alpha);
        float y0 = farFirst ? LENGTH : 0, y2 = farFirst ? 0 : LENGTH;
        int a0 = farFirst ? 0 : a, a2 = farFirst ? a : 0;
        vertex(vc, m, x0, y0, z0, a0, 0, 0);
        vertex(vc, m, x1, y0, z1, a0, 1, 0);
        vertex(vc, m, x2, y2, z2, a2, 1, 1);
        vertex(vc, m, x3, y2, z3, a2, 0, 1);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, float x, float y, float z, int a, float u, float v) {
        vc.addVertex(m, x, y, z).setColor(255, 244, 222, a).setUv(u, v).setOverlay(0).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }

    @Override
    public boolean shouldRenderOffScreen(FloodlightBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return VIEW;
    }

    @Override
    public AABB getRenderBoundingBox(FloodlightBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(LENGTH);
    }
}
