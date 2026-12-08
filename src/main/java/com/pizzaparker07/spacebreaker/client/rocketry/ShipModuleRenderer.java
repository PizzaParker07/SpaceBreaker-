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
        float len = Math.max(0.001F, layout.length());
        // the emblem goes on the nose's flanks, or where the nose has little paint there, on the body behind it
        ShipModule nose = layout.parts().stream().map(ShipAssembler.Placed::module).filter(m -> m.slot() == ShipModule.Slot.NOSE).findFirst().orElse(null);
        ShipModule body = layout.parts().stream().map(ShipAssembler.Placed::module)
                .filter(m -> m.slot() == ShipModule.Slot.TANK || m.slot() == ShipModule.Slot.CARGO || m.slot() == ShipModule.Slot.HAB)
                .reduce((a, b) -> b).orElse(null);
        ShipModule emblemOn = paint == null || paint.emblem() == 0 ? null
                : nose != null && (body == null || ShipPaintTextures.flank(nose) >= 1500) ? nose : body;
        try {
            for (ShipAssembler.Placed p : layout.parts()) {
                painted = paint == null ? null
                        : ShipPaintTextures.get(p.module(), paint, (p.z() + len / 2) / len, p.module().length() / len, p.module() == emblemOn);
                pose.pushPose();
                pose.translate(0, p.axisY(), p.z());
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
        List<ShipModule> modules = ShipAssembler.modules(layout);
        if (modules.isEmpty()) {
            return false;
        }
        render(ShipAssembler.layout(modules), pose, buffers, light, partialTick);
        return true;
    }
}
