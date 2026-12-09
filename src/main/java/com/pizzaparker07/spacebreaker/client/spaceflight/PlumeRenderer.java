package com.pizzaparker07.spacebreaker.client.spaceflight;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A rocket exhaust drawn as glowing light, not as blocks: nested, tapering cones of vertex colour, blended additively
 * (they brighten what is behind them and never darken it) and not writing depth, so the shells show through each
 * other. Inside, a short white-blue hot core; around it an orange body; outside, a long red sheath that fades to
 * nothing at the tip. In vacuum the plume spreads wide and faint (nothing holds it in); in air it stays narrow and
 * long. Everything is computed here: no texture.
 */
public final class PlumeRenderer {
    /** Additive, colour-only, both sides, no depth writes (as lightning, but in the translucent pass). */
    public static final RenderType PLUME = RenderType.create("spacebreaker_plume", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setOutputState(RenderStateShard.TRANSLUCENT_TARGET)
                    .createCompositeState(false));

    /** Segments around the plume and rings along it. */
    private static final int SIDES = 14, RINGS = 7;
    /** Plume length at full throttle and scale 1, blocks. */
    public static final float LENGTH = 3.2F;
    /** Nozzle exit radius at scale 1, blocks. */
    public static final float RADIUS = 0.42F;

    /**
     * One shell: radius at the exit and at the far end (as a share of the exit radius), length (share of the plume),
     * colour and opacity at the exit.
     */
    private record Shell(float r0, float r1Vacuum, float r1Air, float length, float red, float green, float blue, float alpha) {
    }

    private static final Shell[] SHELLS = {
            // outer sheath: long, red, faint
            new Shell(1.0F, 2.6F, 0.25F, 1.0F, 1.0F, 0.32F, 0.12F, 0.30F),
            // body: orange
            new Shell(0.85F, 1.7F, 0.35F, 0.72F, 1.0F, 0.66F, 0.25F, 0.50F),
            // hot core: short, white-blue
            new Shell(0.55F, 0.6F, 0.15F, 0.36F, 0.80F, 0.90F, 1.0F, 0.85F),
    };

    private PlumeRenderer() {
    }

    /**
     * Draws one plume.
     *
     * @param pos      nozzle exit, in the current pose's frame (blocks)
     * @param dir      where the exhaust goes (unit)
     * @param scale    nozzle size (1 = a small engine)
     * @param throttle 0..1
     * @param vacuum   in space or on an airless world
     * @param time     ticks with partial tick, for the flicker
     */
    public static void render(PoseStack pose, MultiBufferSource buffers, Vec3 pos, Vec3 dir, float scale, float throttle,
                              boolean vacuum, float time) {
        if (throttle <= 0.01F) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(PLUME);
        pose.pushPose();
        pose.translate(pos.x, pos.y, pos.z);
        Vector3f to = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z);
        if (to.lengthSquared() < 1e-6F) {
            to.set(0, 0, -1);
        }
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), to.normalize()));
        Matrix4f m = pose.last().pose();
        float flicker = 0.92F + 0.08F * (float) Math.sin(time * 1.9F) + 0.05F * (float) Math.sin(time * 5.3F + 1.1F);
        float length = LENGTH * scale * (0.35F + 0.65F * throttle) * (vacuum ? 1.15F : 1.0F) * flicker;
        float radius = RADIUS * scale;
        float fade = vacuum ? 0.7F : 1.0F;
        for (Shell s : SHELLS) {
            shell(vc, m, s, radius, length * s.length(), vacuum ? s.r1Vacuum() : s.r1Air(), s.alpha() * fade * (0.5F + 0.5F * throttle));
        }
        pose.popPose();
    }

    private static void shell(VertexConsumer vc, Matrix4f m, Shell s, float radius, float length, float r1, float alpha) {
        for (int k = 0; k < RINGS; k++) {
            float t0 = k / (float) RINGS, t1 = (k + 1) / (float) RINGS;
            float ra = ringRadius(s, radius, r1, t0), rb = ringRadius(s, radius, r1, t1);
            float aa = alpha * falloff(t0), ab = alpha * falloff(t1);
            for (int i = 0; i < SIDES; i++) {
                double p0 = i * Math.PI * 2 / SIDES, p1 = (i + 1) * Math.PI * 2 / SIDES;
                float c0 = (float) Math.cos(p0), s0 = (float) Math.sin(p0), c1 = (float) Math.cos(p1), s1 = (float) Math.sin(p1);
                vertex(vc, m, c0 * ra, s0 * ra, t0 * length, s, aa);
                vertex(vc, m, c1 * ra, s1 * ra, t0 * length, s, aa);
                vertex(vc, m, c1 * rb, s1 * rb, t1 * length, s, ab);
                vertex(vc, m, c0 * rb, s0 * rb, t1 * length, s, ab);
            }
        }
    }

    /** The shell's radius along it: from the exit radius towards r1, pinching to a point at the very end. */
    private static float ringRadius(Shell s, float radius, float r1, float t) {
        float body = s.r0() + (r1 - s.r0()) * (float) Math.sqrt(t);
        float tip = t > 0.8F ? 1 - (t - 0.8F) / 0.2F : 1;
        return radius * body * Math.max(0.05F, tip);
    }

    /** Bright at the exit, gone at the tip. */
    private static float falloff(float t) {
        float u = 1 - t;
        return u * u;
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, float x, float y, float z, Shell s, float alpha) {
        vc.addVertex(m, x, y, z).setColor(s.red(), s.green(), s.blue(), Math.max(0, Math.min(1, alpha)));
    }
}
