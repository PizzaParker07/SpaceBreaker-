package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipAssembler;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipModule;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.util.GeckoLibUtil;
import software.bernie.geckolib.util.RenderUtil;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws shipyard modules as their GeckoLib models, one renderer per module, and whole crafts laid out by
 * {@link ShipAssembler}. The pose is the craft's: feet at the origin, nose towards +z.
 */
public final class ShipModuleRenderer {
    /** A module as something GeckoLib can draw (no animations yet: the parts are fixed). */
    static final class Part implements GeoAnimatable {
        final ShipModule module;
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

        Part(ShipModule module) {
            this.module = module;
        }

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() {
            return cache;
        }

        @Override
        public double getTick(Object object) {
            return RenderUtil.getCurrentTick();
        }
    }

    static final class PartModel extends GeoModel<Part> {
        @Override
        public ResourceLocation getModelResource(Part part) {
            return Spacebreaker.id("geo/ship/ship_" + part.module.id() + ".geo.json");
        }

        @Override
        public ResourceLocation getTextureResource(Part part) {
            // the craft's paint while one is being drawn, else the module's own texture
            return painted != null ? painted : ShipPaintTextures.base(part.module);
        }

        @Override
        public ResourceLocation getAnimationResource(Part part) {
            return Spacebreaker.id("animations/ship/ship_" + part.module.id() + ".animation.json");
        }

        /** Modules with tinted glass are drawn translucent, so the cockpit's inside shows through its canopy. */
        @Override
        public net.minecraft.client.renderer.RenderType getRenderType(Part part, ResourceLocation texture) {
            if (holo > 0) {
                // a hologram: see-through and self-lit, tinted by the renderer's colour
                return net.minecraft.client.renderer.RenderType.entityTranslucentEmissive(texture);
            }
            return GLASSY.contains(part.module.id()) ? net.minecraft.client.renderer.RenderType.entityTranslucent(texture)
                    : net.minecraft.client.renderer.RenderType.entityCutoutNoCull(texture);
        }
    }

    private static final java.util.Set<String> GLASSY = java.util.Set.of("nose_canopy", "nose_fighter");

    /**
     * GeckoLib's object renderer, without the half-block shift it applies to centre a block-sized object: ours are
     * placed already. (It applies that shift on every pass, so a counter-shift from outside held for the model but
     * left the glow layer's second pass half a block off.)
     */
    static final class ModuleRenderer extends GeoObjectRenderer<Part> {
        ModuleRenderer() {
            super(new PartModel());
        }

        @Override
        public void preRender(PoseStack pose, Part part, software.bernie.geckolib.cache.object.BakedGeoModel model,
                              MultiBufferSource buffers, com.mojang.blaze3d.vertex.VertexConsumer buffer, boolean reRender,
                              float partialTick, int light, int overlay, int colour) {
            this.objectRenderTranslations = new org.joml.Matrix4f(pose.last().pose());
            scaleModelForRender(this.scaleWidth, this.scaleHeight, pose, part, model, reRender, partialTick, light, overlay);
        }

        /** A hologram is drawn in the yard's cyan, as faint as {@link #holo}. */
        @Override
        public software.bernie.geckolib.util.Color getRenderColor(Part part, float partialTick, int light) {
            if (holo > 0) {
                return software.bernie.geckolib.util.Color.ofARGB(Math.round(holo * 255), 110, 225, 255);
            }
            return super.getRenderColor(part, partialTick, light);
        }
    }

    /**
     * GeckoLib's glow layer, drawn only after the module's own faces are in the depth buffer: otherwise a batching
     * buffer can draw the glow first, and glowing faces inside the hull (a thruster's chamber, a lamp behind a panel)
     * show through it.
     */
    static final class DepthSafeGlow extends AutoGlowingGeoLayer<Part> {
        DepthSafeGlow(GeoObjectRenderer<Part> renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, Part part, software.bernie.geckolib.cache.object.BakedGeoModel model,
                           net.minecraft.client.renderer.RenderType renderType, MultiBufferSource buffers,
                           com.mojang.blaze3d.vertex.VertexConsumer buffer, float partialTick, int light, int overlay) {
            if (holo > 0) {
                return;   // a hologram has no lamps of its own
            }
            if (renderType != null && buffers instanceof MultiBufferSource.BufferSource source) {
                source.endBatch(renderType);
            }
            super.render(pose, part, model, renderType, buffers, buffer, partialTick, light, overlay);
        }

        /** The lights are the module's own whatever the paint: the glow mask belongs to its own texture. */
        @Override
        protected net.minecraft.client.renderer.RenderType getRenderType(Part part, MultiBufferSource buffers) {
            return software.bernie.geckolib.cache.texture.AutoGlowingTexture.getRenderType(ShipPaintTextures.base(part.module));
        }
    }

    /** The painted texture of the module being drawn (render thread only); null for the module's own. */
    private static ResourceLocation painted;
    /** Above 0 while a hologram is drawn: its opacity (render thread only). */
    private static float holo;
    /** The cockpit drawn in place of the nose, and its screens' figures, while a crew member looks out (render thread only). */
    private static com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitSpec interior;
    private static com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitData interiorData;
    private static final Map<String, ShipModule> COCKPITS = new HashMap<>();

    /** Draws the crafts that follow seen from a seat: the nose's cockpit (if it has one) in place of the nose. Null: from outside. */
    public static void setInterior(com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitSpec spec,
                                   com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitData data) {
        interior = spec;
        interiorData = data;
    }

    /** The cockpit model of a nose, as a module GeckoLib can draw (its own model, texture and paint mask). */
    static ShipModule cockpitModule(ShipModule nose) {
        return COCKPITS.computeIfAbsent(nose.id(), id -> new ShipModule(
                com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitSpec.modelName(nose), nose.slot(), nose.line(), nose.length(), nose.radius()));
    }

    /** The throttle grip model of a nose's cockpit. */
    static ShipModule throttleModule(ShipModule nose) {
        return COCKPITS.computeIfAbsent(nose.id() + "#throttle", id -> new ShipModule(
                com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitSpec.throttleModelName(nose), nose.slot(), nose.line(), 0.1F, 0.1F));
    }

    /** How far the landing gear is down while a craft is drawn, 0 (up) .. 1 (down); render thread only. */
    private static float gear = 1;

    /** Sets the landing gear for the crafts drawn next (1: down, the default). */
    public static void setGear(float down) {
        gear = Math.max(0, Math.min(1, down));
    }

    private record Entry(Part part, GeoObjectRenderer<Part> renderer) {
    }

    private static final Map<ShipModule, Entry> ENTRIES = new HashMap<>();

    private ShipModuleRenderer() {
    }

    private static Entry entry(ShipModule module) {
        return ENTRIES.computeIfAbsent(module, m -> {
            GeoObjectRenderer<Part> r = new ModuleRenderer();
            // (GeckoLib draws a model black when it is given a glow layer without a glow mask: sbgeo writes none for a
            // module with nothing lit)
            var glow = Spacebreaker.id("textures/ship/ship_" + m.id() + "_glowmask.png");
            if (net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(glow).isPresent()) {
                r.addRenderLayer(new DepthSafeGlow(r));
            }
            return new Entry(new Part(m), r);
        });
    }

    /** One module with its rear ring on the pose's origin and its axis along +z through it. */
    public static void renderModule(ShipModule module, PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
        Entry e = entry(module);
        e.renderer().render(pose, e.part(), buffers, null, null, light, partialTick);
    }

    /** A laid-out craft in the craft's frame. */
    public static void render(ShipAssembler.Layout layout, PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
        render(layout, null, pose, buffers, light, partialTick);
    }

    /** A laid-out craft in a paint job (null: the modules' own colours). */
    public static void render(ShipAssembler.Layout layout, com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipPaint paint, PoseStack pose,
                              MultiBufferSource buffers, int light, float partialTick) {
        render(layout, paint, emblemModule(layout, paint), pose, buffers, light, partialTick);
    }

    /** Which module carries the emblem: the nose's flanks, or where the nose has little paint there, the body behind it. */
    private static ShipModule emblemModule(ShipAssembler.Layout layout, com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipPaint paint) {
        if (paint == null || paint.emblem() == 0) {
            return null;
        }
        ShipModule nose = layout.parts().stream().map(ShipAssembler.Placed::module).filter(m -> m.slot() == ShipModule.Slot.NOSE).findFirst().orElse(null);
        ShipModule body = layout.parts().stream().map(ShipAssembler.Placed::module)
                .filter(m -> m.slot() == ShipModule.Slot.TANK || m.slot() == ShipModule.Slot.CARGO || m.slot() == ShipModule.Slot.HAB)
                .reduce((a, b) -> b).orElse(null);
        return nose != null && (body == null || ShipPaintTextures.flank(nose) >= 1500) ? nose : body;
    }

    private static void render(ShipAssembler.Layout layout, com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipPaint paint, ShipModule emblemOn,
                               PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
        float len = Math.max(0.001F, layout.length());
        try {
            for (ShipAssembler.Placed p : layout.parts()) {
                painted = paint == null ? null
                        : ShipPaintTextures.get(p.module(), paint, (p.z() + len / 2) / len, p.module().length() / len, p.module() == emblemOn);
                pose.pushPose();
                pose.translate(0, p.axisY() + p.lift(), p.z());
                if (interior != null && p.module().slot() == ShipModule.Slot.NOSE) {
                    // seen from a seat: the nose's cockpit in its place, and its screens
                    ShipModule cockpit = cockpitModule(p.module());
                    painted = paint == null ? null
                            : ShipPaintTextures.get(cockpit, paint, (p.z() + len / 2) / len, p.module().length() / len, false);
                    renderModule(cockpit, pose, buffers, light, partialTick);
                    painted = null;
                    if (interior.throttle() != null) {
                        // the throttle grip, slid along its rail with the throttle
                        net.minecraft.world.phys.Vec3 at = interior.throttle().at(interiorData == null ? 0 : interiorData.throttle());
                        pose.pushPose();
                        pose.translate(at.x, at.y, at.z);
                        renderModule(throttleModule(p.module()), pose, buffers, light, partialTick);
                        pose.popPose();
                    }
                    CockpitScreens.render(interior, interiorData, pose, buffers, partialTick);
                    pose.popPose();
                    continue;
                }
                if (p.scale() != 1) {
                    // fitted to a wide body: grown about the axis and its own middle along the craft
                    float mid = p.module().length() / 2;
                    pose.translate(0, 0, mid);
                    pose.scale(p.scale(), p.scale(), p.scale());
                    pose.translate(0, 0, -mid);
                }
                if (p.module().slot() == ShipModule.Slot.LEGS && gear < 1) {
                    // landing gear going up: drawn into the hull's belly, squashed as it folds
                    pose.translate(0, 0.85 * (1 - gear), 0);
                    pose.scale(1, 0.2F + 0.8F * gear, 1);
                }
                renderModule(p.module(), pose, buffers, light, partialTick);
                pose.popPose();
            }
        } finally {
            painted = null;
        }
    }

    /**
     * The craft a layout names (nose first), if it is made of modules; false when it is not (an older layout of
     * whole sections, drawn by {@link ShipHullRenderer}).
     */
    public static boolean render(List<ResourceLocation> layout, PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
        return render(layout, null, pose, buffers, light, partialTick);
    }

    /** As above, in a paint job (null: the modules' own colours). */
    public static boolean render(List<ResourceLocation> layout, com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipPaint paint, PoseStack pose,
                                 MultiBufferSource buffers, int light, float partialTick) {
        List<ShipModule> modules = ShipAssembler.modules(layout);
        if (modules.isEmpty()) {
            return false;
        }
        render(ShipAssembler.layout(modules), paint, pose, buffers, light, partialTick);
        return true;
    }

    /** A craft as a hologram: see-through cyan, at {@code alpha} opacity (0..1). */
    public static void renderHologram(ShipAssembler.Layout layout, PoseStack pose, MultiBufferSource buffers, float alpha, float partialTick) {
        holo = Math.max(0.01F, Math.min(1F, alpha));
        try {
            render(layout, null, pose, buffers, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, partialTick);
        } finally {
            holo = 0;
        }
    }

    /** Seconds one part takes to come down onto the craft, and between one part and the next. */
    public static final float SEAT_TIME = 0.45F, SEAT_GAP = 0.3F;

    /** How long a craft takes to assemble, seconds. */
    public static float assemblyTime(ShipAssembler.Layout layout) {
        return layout.parts().isEmpty() ? 0 : (layout.parts().size() - 1) * SEAT_GAP + SEAT_TIME;
    }

    /**
     * A craft being put together in its berth, {@code t} seconds after the build: parts seat one after another, tail
     * first, each coming down from above onto its place; the parts still to come stand as a hologram where they will
     * go. Returns how many parts have seated (so a caller can play a sound as each one lands).
     */
    public static int renderAssembling(ShipAssembler.Layout layout, com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipPaint paint, float t,
                                       PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
        int seated = 0;
        ShipModule emblemOn = emblemModule(layout, paint);
        List<ShipAssembler.Placed> parts = layout.parts();
        for (int i = 0; i < parts.size(); i++) {
            ShipAssembler.Placed p = parts.get(i);
            float k = (t - i * SEAT_GAP) / SEAT_TIME;
            ShipAssembler.Layout one = new ShipAssembler.Layout(List.of(p), layout.length(), layout.axisY(), layout.radius());
            if (k <= 0) {
                // (no depth written: under a shader pack with our sky it is drawn after the sky)
                com.pizzaparker07.spacebreaker.compat.client.LateEffects.drawOrDefer(pose, buffers,
                        (pp, bb) -> renderHologram(one, pp, bb, 0.35F, partialTick));
                continue;
            }
            float e = k >= 1 ? 1 : 1 - (1 - k) * (1 - k) * (1 - k);   // ease out: fast, then settling
            if (k >= 1) {
                seated++;
            }
            pose.pushPose();
            pose.translate(0, 3.0 * (1 - e), 0);
            render(one, paint, emblemOn, pose, buffers, light, partialTick);
            pose.popPose();
        }
        return seated;
    }
}
