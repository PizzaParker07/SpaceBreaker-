package com.pizzaparker07.spacebreaker.compat.client;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.compat.Compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Distant Horizons' depth texture, read through its public API by reflection (DH stays optional). LOD terrain is not
 * in Minecraft's depth buffer, so our passes also test this texture: a pixel is sky only when both depths are at
 * their far value. Iris attaches the same texture to its DH framebuffers, so it holds the LOD depth with and without
 * a shader pack. Voxy has no such API: with Voxy the passes stay off in AUTO mode.
 */
public final class LodDepth {
    private static final String DH = "distanthorizons";
    private static boolean resolved;
    private static Field renderProxy;
    private static Method depthTexture;
    private static Method depthDirection;
    private static boolean warned;

    private LodDepth() {
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        if (!Compat.isInstalled(DH)) {
            return;
        }
        try {
            Class<?> delayed = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed");
            renderProxy = delayed.getField("renderProxy");
            Class<?> proxy = Class.forName("com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderProxy");
            depthTexture = proxy.getMethod("getDhDepthTextureId");
            depthDirection = proxy.getMethod("getDepthDirection");
        } catch (ReflectiveOperationException | LinkageError e) {
            renderProxy = null;
            Spacebreaker.LOGGER.warn("Distant Horizons is installed but its render API could not be reached; space skies stay off with it", e);
        }
    }

    /** True when DH is installed and its LOD depth texture can be read this frame. */
    public static boolean available() {
        return texture() > 0;
    }

    /** GL id of DH's depth texture, or 0. */
    public static int texture() {
        resolve();
        if (renderProxy == null) {
            return 0;
        }
        try {
            Object proxy = renderProxy.get(null);
            if (proxy == null) {
                return 0;
            }
            Object result = depthTexture.invoke(proxy);
            if (!result.getClass().getField("success").getBoolean(result)) {
                return 0;
            }
            Object payload = result.getClass().getField("payload").get(result);
            return payload instanceof Integer id ? id : 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) {
                warned = true;
                Spacebreaker.LOGGER.warn("Could not read Distant Horizons' depth texture", e);
            }
            return 0;
        }
    }

    private static final int COLS = 16, ROWS = 9;
    private static volatile float coverage;
    private static volatile long wantedUntil;
    private static int frame;
    private static int pbo;
    private static boolean pending;
    private static com.mojang.blaze3d.pipeline.TextureTarget probeTarget;
    private static net.minecraft.client.renderer.ShaderInstance probeShader;
    private static int samples;
    private static long lastReport;
    private static String lastSetup = "";

    static void setProbeShader(net.minecraft.client.renderer.ShaderInstance shader) {
        probeShader = shader;
    }

    /**
     * Share of the screen (0..1) where DH drew LOD terrain lately: a 16×9 grid over DH's depth texture, drawn by a small
     * shader that samples that texture (the way our sky composite does) into colour and read back asynchronously
     * through a pixel-pack buffer, a few frames late. Reading only happens while someone keeps asking (this call asks
     * for the next two seconds), so normal play, menus and orbits never read anything back. For effects that need to
     * know whether LOD ground is in view without DH's data store (whose column queries can hang, see
     * {@link DhCompat#lodUnder}).
     */
    public static float coverage() {
        wantedUntil = System.nanoTime() + 2_000_000_000L;
        return coverage;
    }

    /**
     * Called at AFTER_LEVEL on the render thread. While {@link #coverage()} is being asked for, every 5th frame: reads
     * the grid drawn the last time out of the pixel-pack buffer, then draws and queues the next one.
     */
    static void sample() {
        if (System.nanoTime() > wantedUntil) {
            pending = false;
            return;
        }
        if (++frame % 5 != 0 || probeShader == null) {
            return;
        }
        com.mojang.blaze3d.pipeline.RenderTarget main = net.minecraft.client.Minecraft.getInstance().getMainRenderTarget();
        int oldPack = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        int oldRead = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
        while (org.lwjgl.opengl.GL11.glGetError() != org.lwjgl.opengl.GL11.GL_NO_ERROR) {
            // errors left by others are not ours to report
        }
        String setup = "";
        try {
            if (pbo == 0) {
                pbo = org.lwjgl.opengl.GL15.glGenBuffers();
                org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, pbo);
                org.lwjgl.opengl.GL15.glBufferData(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, (long) COLS * ROWS * 4, org.lwjgl.opengl.GL15.GL_STREAM_READ);
            }
            org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, pbo);
            if (pending) {
                collect();
            }
            setup = draw();
            lastSetup = setup;
        } catch (RuntimeException e) {
            coverage = 0F;
            pending = false;
            lastSetup = "exception " + e;
        } finally {
            org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, oldPack);
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, oldRead);
            main.bindWrite(true);
            int err = org.lwjgl.opengl.GL11.glGetError();
            if (err != org.lwjgl.opengl.GL11.GL_NO_ERROR) {
                coverage = 0F;
                pending = false;
                lastSetup = lastSetup + ", GL error 0x" + Integer.toHexString(err);
                while (org.lwjgl.opengl.GL11.glGetError() != org.lwjgl.opengl.GL11.GL_NO_ERROR) {
                    // leave no error behind
                }
            }
        }
    }

    /** Reads the grid queued last time out of the pixel-pack buffer; reports it now and then while it finds nothing. */
    private static void collect() {
        pending = false;
        java.nio.ByteBuffer data = org.lwjgl.opengl.GL30.glMapBufferRange(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, 0,
                (long) COLS * ROWS * 4, org.lwjgl.opengl.GL30.GL_MAP_READ_BIT);
        if (data == null) {
            report(-1, 0, 0, "buffer not mapped");
            return;
        }
        int lod = 0, min = 255, max = 0;
        try {
            for (int i = 0; i < COLS * ROWS; i++) {
                int r = data.get(i * 4) & 255, g = data.get(i * 4 + 1) & 255;
                if (r > 127) {
                    lod++;
                }
                min = Math.min(min, g);
                max = Math.max(max, g);
            }
            coverage = lod / (float) (COLS * ROWS);
        } finally {
            org.lwjgl.opengl.GL15.glUnmapBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER);
        }
        report(lod, min, max, "mapped");
    }

    private static void report(int lod, int min, int max, String buffer) {
        samples++;
        long now = System.nanoTime();
        if (samples <= 3 || (lod <= 0 && now - lastReport > 10_000_000_000L)) {
            lastReport = now;
            Spacebreaker.LOGGER.info("DH state: LOD coverage: {} of {} grid points show LOD terrain, raw depth {}..{} of 255, buffer {}, {}",
                    lod, COLS * ROWS, min, max, buffer, lastSetup);
        }
    }

    /** Draws the grid into a tiny target and queues its read into the pixel-pack buffer (no wait here). */
    private static String draw() {
        int tex = texture();
        if (tex <= 0) {
            coverage = 0F;
            return "no DH depth texture";
        }
        if (probeTarget == null) {
            probeTarget = new com.mojang.blaze3d.pipeline.TextureTarget(COLS, ROWS, false, net.minecraft.client.Minecraft.ON_OSX);
            probeTarget.setFilterMode(org.lwjgl.opengl.GL11.GL_NEAREST);
        }
        float far = farDepth();
        org.joml.Matrix4f oldProjection = new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix());
        com.mojang.blaze3d.vertex.VertexSorting oldSorting = com.mojang.blaze3d.systems.RenderSystem.getVertexSorting();
        org.joml.Matrix4fStack modelView = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(new org.joml.Matrix4f(), com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
        try {
            probeTarget.bindWrite(true); // also sets the 16×9 viewport
            com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
            com.mojang.blaze3d.systems.RenderSystem.depthMask(false);
            com.mojang.blaze3d.systems.RenderSystem.setShader(() -> probeShader);
            com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, tex);
            probeShader.safeGetUniform("LodFar").set(far);
            com.mojang.blaze3d.vertex.BufferBuilder b = com.mojang.blaze3d.vertex.Tesselator.getInstance()
                    .begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION);
            b.addVertex(-1F, -1F, 0F);
            b.addVertex(1F, -1F, 0F);
            b.addVertex(1F, 1F, 0F);
            b.addVertex(-1F, 1F, 0F);
            com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(b.buildOrThrow());
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, probeTarget.frameBufferId);
            org.lwjgl.opengl.GL11.glReadBuffer(org.lwjgl.opengl.GL30.GL_COLOR_ATTACHMENT0);
            org.lwjgl.opengl.GL11.glReadPixels(0, 0, COLS, ROWS, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, 0L);
            pending = true;
        } finally {
            com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
            com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
            com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            modelView.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
        return "texture " + tex + ", far " + far;
    }

    /** Depth value of "nothing drawn" in DH's buffer (1 for forward Z, 0 for reversed Z). */
    public static float farDepth() {
        resolve();
        try {
            Object proxy = renderProxy == null ? null : renderProxy.get(null);
            if (proxy == null) {
                return 1F;
            }
            Object dir = depthDirection.invoke(proxy);
            return dir.getClass().getField("farDepth").getFloat(dir);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 1F;
        }
    }
}
