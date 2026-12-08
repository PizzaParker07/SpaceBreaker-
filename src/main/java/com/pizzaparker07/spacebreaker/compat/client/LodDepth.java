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
    private static int readFbo;
    private static int pbo;
    private static boolean pending;
    private static float pendingFar;
    private static boolean glErrorLogged;

    /**
     * Share of the screen (0..1) where DH drew LOD terrain lately: a coarse grid of DH's depth texture, read back
     * asynchronously (the result is a few frames old). Reading only happens while someone keeps asking (this call
     * asks for the next two seconds), so normal play, menus and orbits never read the depth back. For effects that need
     * to know whether LOD ground is in view without DH's data store (whose column queries can hang, see
     * {@link DhCompat#lodUnder}).
     */
    public static float coverage() {
        wantedUntil = System.nanoTime() + 2_000_000_000L;
        return coverage;
    }

    /**
     * Called at AFTER_LEVEL on the render thread. While {@link #coverage()} is being asked for, every 5th frame: maps
     * the grid read the last time (a pixel-pack buffer, so the GPU is not made to wait), then starts the next read.
     */
    static void sample() {
        if (System.nanoTime() > wantedUntil) {
            pending = false; // stale by the time anyone asks again
            return;
        }
        if (++frame % 5 != 0) {
            return;
        }
        int oldRead = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
        int oldTex = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
        int oldPack = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        while (org.lwjgl.opengl.GL11.glGetError() != org.lwjgl.opengl.GL11.GL_NO_ERROR) {
            // errors left by others are not ours to report
        }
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
            start();
        } catch (RuntimeException e) {
            coverage = 0F;
            pending = false;
        } finally {
            org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, oldPack);
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, oldRead);
            org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, oldTex);
            int err = org.lwjgl.opengl.GL11.glGetError();
            if (err != org.lwjgl.opengl.GL11.GL_NO_ERROR) {
                coverage = 0F;
                pending = false;
                if (!glErrorLogged) {
                    glErrorLogged = true;
                    Spacebreaker.LOGGER.debug("Reading Distant Horizons' depth left GL error 0x{}; LOD coverage reads as 0", Integer.toHexString(err));
                }
                while (org.lwjgl.opengl.GL11.glGetError() != org.lwjgl.opengl.GL11.GL_NO_ERROR) {
                    // leave no error behind
                }
            }
        }
    }

    /** Reads the grid queued last time out of the pixel-pack buffer. */
    private static void collect() {
        pending = false;
        java.nio.ByteBuffer data = org.lwjgl.opengl.GL30.glMapBufferRange(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, 0,
                (long) COLS * ROWS * 4, org.lwjgl.opengl.GL30.GL_MAP_READ_BIT);
        if (data == null) {
            return;
        }
        try {
            java.nio.FloatBuffer f = data.order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer();
            int lod = 0;
            for (int i = 0; i < COLS * ROWS; i++) {
                if (Math.abs(f.get(i) - pendingFar) > 1.0e-5F) {
                    lod++;
                }
            }
            coverage = lod / (float) (COLS * ROWS);
        } finally {
            org.lwjgl.opengl.GL15.glUnmapBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER);
        }
    }

    /** Queues the grid read from DH's depth texture into the pixel-pack buffer (no wait here). */
    private static void start() {
        int tex = texture();
        if (tex <= 0) {
            coverage = 0F;
            return;
        }
        org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, tex);
        int w = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_WIDTH);
        int h = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_HEIGHT);
        if (w <= 0 || h <= 0) {
            coverage = 0F;
            return;
        }
        if (readFbo == 0) {
            readFbo = org.lwjgl.opengl.GL30.glGenFramebuffers();
        }
        org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, readFbo);
        org.lwjgl.opengl.GL30.glFramebufferTexture2D(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, org.lwjgl.opengl.GL30.GL_DEPTH_ATTACHMENT,
                org.lwjgl.opengl.GL11.GL_TEXTURE_2D, tex, 0);
        org.lwjgl.opengl.GL11.glReadBuffer(org.lwjgl.opengl.GL11.GL_NONE);
        if (org.lwjgl.opengl.GL30.glCheckFramebufferStatus(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER) != org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_COMPLETE) {
            coverage = 0F; // no usable DH depth right now (resizing, not created yet)
            return;
        }
        for (int j = 0; j < ROWS; j++) {
            for (int i = 0; i < COLS; i++) {
                int x = (int) ((i + 0.5F) / COLS * w), y = (int) ((j + 0.5F) / ROWS * h);
                org.lwjgl.opengl.GL11.glReadPixels(x, y, 1, 1, org.lwjgl.opengl.GL11.GL_DEPTH_COMPONENT, org.lwjgl.opengl.GL11.GL_FLOAT,
                        (long) (j * COLS + i) * 4);
            }
        }
        pendingFar = farDepth();
        pending = true;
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
