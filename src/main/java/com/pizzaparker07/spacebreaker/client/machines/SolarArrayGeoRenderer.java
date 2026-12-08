package com.pizzaparker07.spacebreaker.client.machines;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.machines.SolarPanelBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * The station solar array as a GeckoLib model (tools/models/modules/geo_solar_array.py): the wing bone turns about
 * the torque tube to the tracker's tilt (the same slewing as before), and the settled dust film is laid over the
 * cells as on the single tracker.
 */
public class SolarArrayGeoRenderer extends GeoBlockRenderer<SolarPanelBlockEntity> {
    private final SolarPanelRenderer dust;

    public SolarArrayGeoRenderer(BlockEntityRendererProvider.Context ctx) {
        super(new Model());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        dust = SolarPanelRenderer.array(ctx);
    }

    @Override
    public void render(SolarPanelBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        super.render(be, partialTick, pose, buffers, light, overlay);
        dust.renderDustFilm(be, partialTick, pose, buffers, light);
    }

    @Override
    public AABB getRenderBoundingBox(SolarPanelBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(1.5);
    }

    static final class Model extends DefaultedBlockGeoModel<SolarPanelBlockEntity> {
        Model() {
            super(Spacebreaker.id("solar_array"));
        }

        @Override
        public void setCustomAnimations(SolarPanelBlockEntity be, long instanceId, AnimationState<SolarPanelBlockEntity> state) {
            super.setCustomAnimations(be, instanceId, state);
            // tilt > 0 lifts the east edge, as the single tracker's Axis.ZP rotation does (checked side by side in
            // the flagship showcase: both face the morning sun in the east)
            float tilt = be.getTilt(state.getPartialTick());
            getBone("wing").ifPresent(b -> b.setRotZ(tilt));
        }
    }
}
