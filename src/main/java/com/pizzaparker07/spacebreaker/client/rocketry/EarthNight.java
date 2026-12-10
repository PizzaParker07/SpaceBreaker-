package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.pizzaparker07.spacebreaker.client.sky.BlockyBodyRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The Earth's night side seen from above, so it reads as a planet in the dark and not as a hole: the lights of towns
 * scattered over the land (thicker along the coasts), and a thin band of sunset orange along the line between day and
 * night. Both are added light over the body, drawn after it; nothing here changes how the day side looks.
 */
final class EarthNight {
    /** Grid the land is sampled on for towns (longitude x latitude cells). */
    private static final int LON = 256, LAT = 128;
    /** Points spread evenly over the ball for the sunset band, and the angle between neighbours (radians). */
    private static final int BAND_POINTS = 40000;
    private static final float BAND_SPACING = (float) Math.sqrt(4 * Math.PI / BAND_POINTS);
    @Nullable
    private static float[] band;
    private static final int TOWN_RGB = 0xFFC870, SUNSET_RGB = 0xFF7A2E;

    @Nullable
    private static List<Vector3f> towns;
    private static int tries;

    private EarthNight() {
    }

    /** A Fibonacci sphere: {@link #BAND_POINTS} unit directions spread evenly over the ball (x, y, z packed). */
    private static float[] band() {
        if (band == null) {
            float[] out = new float[BAND_POINTS * 3];
            double golden = Math.PI * (3 - Math.sqrt(5));
            for (int i = 0; i < BAND_POINTS; i++) {
                double y = 1 - (i + 0.5) * 2.0 / BAND_POINTS, r = Math.sqrt(1 - y * y), a = i * golden;
                out[i * 3] = (float) (Math.cos(a) * r);
                out[i * 3 + 1] = (float) y;
                out[i * 3 + 2] = (float) (Math.sin(a) * r);
            }
            band = out;
        }
        return band;
    }

    /** Body-space direction (pole +Y, longitude 0 +Z, 90 E +X) of a longitude and latitude. */
    private static Vector3f dir(double lon, double lat) {
        double c = Math.cos(lat);
        return new Vector3f((float) (Math.sin(lon) * c), (float) Math.sin(lat), (float) (Math.cos(lon) * c));
    }

    private static boolean land(int argb) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        boolean ocean = b > r && b > g;
        boolean ice = r > 190 && g > 190 && b > 190;
        return !ocean && !ice;
    }

    /** A steady pseudo-random number in [0, 1) for a grid cell. */
    private static float hash(int i, int j) {
        int h = i * 73856093 ^ j * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    /** The towns, built once the Earth map's pixels are in (null until then). */
    @Nullable
    private static List<Vector3f> towns() {
        if (towns != null || tries > 600) {
            return towns;
        }
        tries++;
        BlockyBodyRenderer.ColorMap map = BlockyBodyRenderer.texture(OrbitSkyEffects.EARTH);
        // the map answers plain grey until its texture is read: wait for real colours
        if (map.argb(0, 0) == 0xFF808080 && map.argb(1, 0.3) == 0xFF808080) {
            return null;
        }
        boolean[][] isLand = new boolean[LON][LAT];
        for (int i = 0; i < LON; i++) {
            for (int j = 0; j < LAT; j++) {
                double lon = (i + 0.5) / LON * Mth.TWO_PI - Math.PI, lat = ((j + 0.5) / LAT - 0.5) * Math.PI;
                isLand[i][j] = land(map.argb(lon, lat));
            }
        }
        List<Vector3f> out = new ArrayList<>();
        for (int i = 0; i < LON; i++) {
            for (int j = 0; j < LAT; j++) {
                double lat = ((j + 0.5) / LAT - 0.5) * Math.PI;
                if (!isLand[i][j] || Math.abs(lat) > Math.toRadians(62)) {
                    continue;
                }
                boolean coast = !isLand[(i + 1) % LON][j] || !isLand[(i + LON - 1) % LON][j]
                        || j + 1 < LAT && !isLand[i][j + 1] || j > 0 && !isLand[i][j - 1];
                if (hash(i, j) < (coast ? 0.22F : 0.06F)) {
                    // a little off the cell's centre, so the towns do not line up on the grid
                    double lon = (i + 0.2 + 0.6 * hash(j, i)) / LON * Mth.TWO_PI - Math.PI;
                    double la = ((j + 0.2 + 0.6 * hash(i + 7, j + 3)) / LAT - 0.5) * Math.PI;
                    out.add(dir(lon, la));
                    // a town is seldom alone: a few smaller lights round it, so the land shows clusters, not scattered stars
                    int around = (int) (hash(i + 11, j + 5) * (coast ? 4 : 3));
                    for (int k = 0; k < around; k++) {
                        double off = 0.35 + 0.5 * hash(i * 3 + k, j * 7 + k);
                        double ang = Mth.TWO_PI * hash(j * 5 + k, i * 13 + k);
                        out.add(dir(lon + Math.cos(ang) * off / LON * Mth.TWO_PI, la + Math.sin(ang) * off / LAT * Math.PI));
                    }
                }
            }
        }
        towns = out;
        return towns;
    }

    /** Body-space to drawing-frame rotation, as {@link BlockyBodyRenderer.Pose} turns a ball. */
    private static Matrix3f rotation(BlockyBodyRenderer.Pose pose) {
        Vector3f y = new Vector3f(pose.pole()).normalize();
        Vector3f z = new Vector3f(pose.facing()).sub(new Vector3f(y).mul(y.dot(pose.facing())));
        if (z.lengthSquared() < 1e-8F) {
            z = Math.abs(y.x) < 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 0, 1);
            z.sub(new Vector3f(y).mul(y.dot(z)));
        }
        z.normalize();
        Vector3f x = new Vector3f(y).cross(z).normalize();
        return new Matrix3f(x, y, z).mul(new Matrix3f().rotationY(-pose.spin()));
    }

    /**
     * After the Earth is drawn at {@code pose} (camera at the origin): its town lights on the night side and the sunset
     * band, added over it at {@code alpha}.
     */
    static void draw(Matrix4f modelView, BlockyBodyRenderer.Pose pose, Vector3f sun, float alpha) {
        if (alpha < 0.01F) {
            return;
        }
        Matrix3f rot = rotation(pose);
        Vector3f center = pose.center();
        float radius = pose.radius();
        Vector3f s = new Vector3f(sun).normalize();
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int quads = 0;
        Vector3f n = new Vector3f(), p = new Vector3f(), right = new Vector3f(), up = new Vector3f();

        // the sunset band: small squares lying on the ball, spread evenly over it (no grid lines to fan out toward the
        // poles), lit only right on the line between day and night
        Vector3f sBody = new Matrix3f(rot).transpose().transform(new Vector3f(s));
        float[] pts = band();
        float half = radius * 1.003F * BAND_SPACING * 1.2F; // wide and faint, so many overlap into a smooth glow
        Vector3f bn = new Vector3f(), t1 = new Vector3f(), t2 = new Vector3f();
        for (int i = 0; i < pts.length; i += 3) {
            // centred on the renderer's own twilight step (sun just under the horizon)
            float day = pts[i] * sBody.x + pts[i + 1] * sBody.y + pts[i + 2] * sBody.z + 0.015F;
            if (Math.abs(day) > 0.07F) {
                continue;
            }
            rot.transform(bn.set(pts[i], pts[i + 1], pts[i + 2]), n);
            p.set(n).mul(radius * 1.003F).add(center);
            if (n.dot(p) >= 0) {
                continue; // turned away from the camera
            }
            t1.set(n).cross(Math.abs(n.y) < 0.9F ? 0 : 1, Math.abs(n.y) < 0.9F ? 1 : 0, 0).normalize(half);
            t2.set(n).cross(t1).normalize(half);
            float a = (1F - Math.abs(day) / 0.07F) * 0.045F * alpha;
            quad(bb, modelView, p, t1, t2, SUNSET_RGB, a);
            quads++;
        }

        // town lights on the night side
        List<Vector3f> list = towns();
        if (list != null) {
            for (Vector3f t : list) {
                rot.transform(t, n);
                float night = Mth.clamp((-n.dot(s) - 0.03F) / 0.12F, 0F, 1F);
                if (night <= 0) {
                    continue;
                }
                p.set(n).mul(radius * 1.004F).add(center);
                if (n.dot(p) >= 0) {
                    continue;
                }
                // a square facing the camera
                right.set(p).cross(0, 1, 0);
                if (right.lengthSquared() < 1e-6F) {
                    right.set(1, 0, 0);
                }
                // a fixed size on screen (a few pixels), however close the ground is
                float size = p.length() * 0.0042F;
                right.normalize(size);
                up.set(right).cross(p).normalize(size);
                quad(bb, modelView, p, right, up, TOWN_RGB, night * 0.9F * alpha);
                quads++;
            }
        }
        MeshData mesh = bb.build();
        if (mesh == null || quads == 0) {
            if (mesh != null) {
                mesh.close();
            }
            return;
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** A quad centred on {@code c} with half-extents {@code a} and {@code b}. */
    private static void quad(BufferBuilder bb, Matrix4f m, Vector3f c, Vector3f a, Vector3f b, int rgb, float alpha) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, bl = rgb & 255, al = (int) (Mth.clamp(alpha, 0, 1) * 255);
        bb.addVertex(m, c.x - a.x - b.x, c.y - a.y - b.y, c.z - a.z - b.z).setColor(r, g, bl, al);
        bb.addVertex(m, c.x + a.x - b.x, c.y + a.y - b.y, c.z + a.z - b.z).setColor(r, g, bl, al);
        bb.addVertex(m, c.x + a.x + b.x, c.y + a.y + b.y, c.z + a.z + b.z).setColor(r, g, bl, al);
        bb.addVertex(m, c.x - a.x + b.x, c.y - a.y + b.y, c.z - a.z + b.z).setColor(r, g, bl, al);
    }
}
