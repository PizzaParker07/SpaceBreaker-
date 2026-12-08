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

    private static volatile float coverage;
    private static int frame;
    private static int readFbo;

    /**
     * Share of the screen (0..1) where DH drew LOD terrain in the last sampled frame: a coarse grid of DH's depth
     * texture read back on the render thread every few frames. For effects that need to know whether LOD ground is
     * in view without asking DH's data store (whose column queries can hang, see {@link DhCompat#lodUnder}).
     */
    public static float coverage() {
        return coverage;
    }

    /** Called at AFTER_LEVEL on the render thread: samples DH's depth every 5th frame while DH draws. */
    static void sample() {
        if (++frame % 5 != 0) {
            return;
        }
        int tex = texture();
        if (tex <= 0) {
            coverage = 0F;
            return;
        }
        int oldRead = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
        int oldTex = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
        try {
            org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, tex);
            int w = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_WIDTH);
            int h = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_HEIGHT);
            if (w <= 0 || h <= 0) {
                return;
            }
            if (readFbo == 0) {
                readFbo = org.lwjgl.opengl.GL30.glGenFramebuffers();
            }
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, readFbo);
            org.lwjgl.opengl.GL30.glFramebufferTexture2D(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, org.lwjgl.opengl.GL30.GL_DEPTH_ATTACHMENT,
                    org.lwjgl.opengl.GL11.GL_TEXTURE_2D, tex, 0);
            org.lwjgl.opengl.GL11.glReadBuffer(org.lwjgl.opengl.GL11.GL_NONE);
            float far = farDepth();
            int cols = 16, rows = 9, lod = 0;
            float[] px = new float[1];
            for (int j = 0; j < rows; j++) {
                for (int i = 0; i < cols; i++) {
                    int x = (int) ((i + 0.5F) / cols * w), y = (int) ((j + 0.5F) / rows * h);
                    org.lwjgl.opengl.GL11.glReadPixels(x, y, 1, 1, org.lwjgl.opengl.GL11.GL_DEPTH_COMPONENT, org.lwjgl.opengl.GL11.GL_FLOAT, px);
                    if (Math.abs(px[0] - far) > 1.0e-5F) {
                        lod++;
                    }
                }
            }
            coverage = lod / (float) (cols * rows);
        } catch (RuntimeException e) {
            coverage = 0F;
        } finally {
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, oldRead);
            org.lwjgl.opengl.GL11.glBindTexture(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, oldTex);
        }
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
