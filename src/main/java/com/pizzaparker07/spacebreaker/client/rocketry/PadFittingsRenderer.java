package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.pad.LaunchPad;
import com.pizzaparker07.spacebreaker.content.rocketry.pad.TrenchBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * The fittings of a launch pad, drawn on the centre of a complete 3x3 flame trench (nothing to place): the launch
 * mount the rocket stands in, a square deck frame over the trench with four hold-down posts and their clamps round
 * the engines, and the painted markings, a hazard-striped band round the trench and a yellow edge line on the
 * plating.
 */
public class PadFittingsRenderer implements BlockEntityRenderer<TrenchBlockEntity> {
    private static final ResourceLocation MOUNT = Spacebreaker.id("textures/entity/pad_mount.png");
    private static final ResourceLocation MARKING = Spacebreaker.id("textures/entity/pad_marking.png");
    private static final ResourceLocation SCORCH = Spacebreaker.id("textures/entity/pad_scorch.png");

    public PadFittingsRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** Whether this grate is the centre of a whole trench (all eight neighbours are grates too). */
    private static boolean centre(TrenchBlockEntity be) {
        var level = be.getLevel();
        if (level == null) {
            return false;
        }
        BlockPos p = be.getBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx != 0 || dz != 0) && !LaunchPad.isTrench(level.getBlockState(p.offset(dx, 0, dz)))) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public void render(TrenchBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!centre(be)) {
            return;
        }
        // the grate itself is solid: take the light of the air above it
        int lit = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above());
        pose.pushPose();
        pose.translate(0.5, 1.0, 0.5);
        Matrix4f m = pose.last().pose();
        VertexConsumer mount = buffers.getBuffer(RenderType.entityCutout(MOUNT));
        // deck frame round the trench opening
        float o = 1.5F, in = 1.2F, h = 0.14F;
        box(mount, pose, -o, 0, -o, o, h, -in, lit);
        box(mount, pose, -o, 0, in, o, h, o, lit);
        box(mount, pose, -o, 0, -in, -in, h, in, lit);
        box(mount, pose, in, 0, -in, o, h, in, lit);
        // hold-down posts at the corners of the opening, each with a clamp reaching in towards the rocket's skirt
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                float cx = sx * 1.08F, cz = sz * 1.08F;
                box(mount, pose, cx - 0.16F, h, cz - 0.16F, cx + 0.16F, 0.95F, cz + 0.16F, lit);
                float ix = sx * 0.84F, iz = sz * 0.84F;
                box(mount, pose, Math.min(cx, ix) - 0.06F, 0.7F, Math.min(cz, iz) - 0.06F, Math.max(cx, ix) + 0.06F, 0.84F, Math.max(cz, iz) + 0.06F, lit);
            }
        }
        // the heat stain the launches have left round the trench
        VertexConsumer soot = buffers.getBuffer(RenderType.entityTranslucent(SCORCH));
        float e = 4.6F, sy = 0.002F;
        float[][] q = {{-e, -e, 0, 0}, {-e, e, 0, 1}, {e, e, 1, 1}, {e, -e, 1, 0}};
        for (float[] c : q) {
            soot.addVertex(m, c[0], sy, c[1]).setColor(255, 255, 255, 255).setUv(c[2], c[3]).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(lit).setNormal(pose.last(), 0, 1, 0);
        }
        // painted markings on the plating: hazard stripes round the trench, a yellow line at the pad's edge
        VertexConsumer paint = buffers.getBuffer(RenderType.entityCutout(MARKING));
        float y = 0.004F;
        band(paint, m, pose, 1.5F, 1.9F, y, 0F, 0.5F, lit);
        band(paint, m, pose, 2.3F, 2.42F, y, 0.5F, 0.625F, lit);
        pose.popPose();
    }

    /** A square ring on the ground between half sizes a and b, its texture strip v0..v1 repeating along it. */
    private static void band(VertexConsumer vc, Matrix4f m, PoseStack pose, float a, float b, float y, float v0, float v1, int light) {
        for (int side = 0; side < 4; side++) {
            float[][] q = switch (side) {
                case 0 -> new float[][]{{-b, -b}, {b, -b}, {b, -a}, {-b, -a}};
                case 1 -> new float[][]{{-b, a}, {b, a}, {b, b}, {-b, b}};
                case 2 -> new float[][]{{-b, -a}, {-a, -a}, {-a, a}, {-b, a}};
                default -> new float[][]{{a, -a}, {b, -a}, {b, a}, {a, a}};
            };
            float len = side < 2 ? 2 * b : 2 * a;
            float[] u = side < 2 ? new float[]{0, len, len, 0} : new float[]{0, 0, len, len};
            float[] v = side < 2 ? new float[]{v0, v0, v1, v1} : new float[]{v0, v1, v1, v0};
            for (int i = 3; i >= 0; i--) {
                vc.addVertex(m, q[i][0], y, q[i][1]).setColor(255, 255, 255, 255).setUv(u[i], v[i]).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light).setNormal(pose.last(), 0, 1, 0);
            }
        }
    }

    private static void box(VertexConsumer vc, PoseStack pose, float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        Matrix4f m = pose.last().pose();
        // up, down, north, south, west, east (counter-clockwise seen from outside)
        face(vc, m, pose, light, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        face(vc, m, pose, light, 0, -1, 0, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        face(vc, m, pose, light, 0, 0, -1, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        face(vc, m, pose, light, 0, 0, 1, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        face(vc, m, pose, light, -1, 0, 0, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        face(vc, m, pose, light, 1, 0, 0, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void face(VertexConsumer vc, Matrix4f m, PoseStack pose, int light, float nx, float ny, float nz, float... p) {
        float[] u = {0, 0, 1, 1}, v = {1, 0, 0, 1};
        for (int i = 0; i < 4; i++) {
            vc.addVertex(m, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(255, 255, 255, 255).setUv(u[i], v[i])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(), nx, ny, nz);
        }
    }

    @Override
    public AABB getRenderBoundingBox(TrenchBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(5, 2, 5);
    }
}
