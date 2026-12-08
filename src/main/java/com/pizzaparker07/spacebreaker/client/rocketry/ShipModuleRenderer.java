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
            return Spacebreaker.id("textures/ship/ship_" + part.module.id() + ".png");
        }

        @Override
        public ResourceLocation getAnimationResource(Part part) {
            return Spacebreaker.id("animations/ship/ship_" + part.module.id() + ".animation.json");
        }

        /** Modules with tinted glass are drawn translucent, so the cockpit's inside shows through its canopy. */
        @Override
        public net.minecraft.client.renderer.RenderType getRenderType(Part part, ResourceLocation texture) {
            return GLASSY.contains(part.module.id()) ? net.minecraft.client.renderer.RenderType.entityTranslucent(texture)
                    : super.getRenderType(part, texture);
        }
    }

    private static final java.util.Set<String> GLASSY = java.util.Set.of("nose_canopy");

    private record Entry(Part part, GeoObjectRenderer<Part> renderer) {
    }

    private static final Map<ShipModule, Entry> ENTRIES = new HashMap<>();

    private ShipModuleRenderer() {
    }

    private static Entry entry(ShipModule module) {
        return ENTRIES.computeIfAbsent(module, m -> {
            GeoObjectRenderer<Part> r = new GeoObjectRenderer<>(new PartModel());
            r.addRenderLayer(new AutoGlowingGeoLayer<>(r));
            return new Entry(new Part(m), r);
        });
    }

    /** One module with its rear ring on the pose's origin and its axis along +z through it. */
    public static void renderModule(ShipModule module, PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
        Entry e = entry(module);
        pose.pushPose();
        // GeoObjectRenderer centres a block-sized object on its own; ours are already placed
        pose.translate(-0.5F, -0.51F, -0.5F);
        e.renderer().render(pose, e.part(), buffers, null, null, light, partialTick);
        pose.popPose();
    }

    /** A laid-out craft in the craft's frame. */
    public static void render(ShipAssembler.Layout layout, PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
        for (ShipAssembler.Placed p : layout.parts()) {
            pose.pushPose();
            pose.translate(0, p.axisY(), p.z());
            renderModule(p.module(), pose, buffers, light, partialTick);
            pose.popPose();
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
