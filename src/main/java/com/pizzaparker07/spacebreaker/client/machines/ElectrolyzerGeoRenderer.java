package com.pizzaparker07.spacebreaker.client.machines;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pizzaparker07.spacebreaker.content.machines.machine.ElectrolyzerBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Draws the electrolyzer's GeckoLib model with its glow mask (lit lenses and the beacon are full-bright), then the
 * live screen and the flank paint on top ({@link ElectrolyzerRenderer}).
 */
public class ElectrolyzerGeoRenderer extends GeoBlockRenderer<ElectrolyzerBlockEntity> {
    private final ElectrolyzerRenderer canvas;

    public ElectrolyzerGeoRenderer(BlockEntityRendererProvider.Context ctx) {
        super(new ElectrolyzerGeoModel());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        canvas = new ElectrolyzerRenderer(ctx);
    }

    @Override
    public void render(ElectrolyzerBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        super.render(be, partialTick, pose, buffers, light, overlay);
        canvas.render(be, partialTick, pose, buffers, light, overlay);
    }

    @Override
    public AABB getRenderBoundingBox(ElectrolyzerBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(0.25).expandTowards(0, 0.4, 0);
    }
}
