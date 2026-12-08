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
    private final double reach;

    /** The single electrolyzer. */
    public ElectrolyzerGeoRenderer(BlockEntityRendererProvider.Context ctx) {
        this(ctx, new ElectrolyzerGeoModel(), ElectrolyzerRenderer.ELECTROLYZER, 0.25);
    }

    /** The electrolysis plant: 2 x 2 x 2 from its controller, four cells, twelve lenses, the big screen. */
    public static ElectrolyzerGeoRenderer plant(BlockEntityRendererProvider.Context ctx) {
        return new ElectrolyzerGeoRenderer(ctx, new ElectrolyzerGeoModel("electrolysis_plant",
                new String[]{"water_0", "water_1", "water_2", "water_3"}, 12), ElectrolyzerRenderer.PLANT, 2.5);
    }

    private ElectrolyzerGeoRenderer(BlockEntityRendererProvider.Context ctx, ElectrolyzerGeoModel model,
                                    ElectrolyzerRenderer.Layout layout, double reach) {
        super(model);
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        canvas = new ElectrolyzerRenderer(ctx, layout);
        this.reach = reach;
    }

    @Override
    public void render(ElectrolyzerBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        super.render(be, partialTick, pose, buffers, light, overlay);
        canvas.render(be, partialTick, pose, buffers, light, overlay);
    }

    @Override
    public AABB getRenderBoundingBox(ElectrolyzerBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(reach).expandTowards(0, 0.4, 0);
    }
}
