package com.pizzaparker07.spacebreaker.client.machines;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pizzaparker07.spacebreaker.content.machines.base.ProcessingMachineBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Draws a flagship machine's GeckoLib model with its glow mask (lit lenses and the beacon are full-bright), then the
 * live screen and the flank paint on top ({@link FlagshipCanvas}).
 */
public class FlagshipGeoRenderer extends GeoBlockRenderer<ProcessingMachineBlockEntity> {
    private final FlagshipCanvas canvas;
    private final double reach;

    /** The single electrolyzer. */
    public FlagshipGeoRenderer(BlockEntityRendererProvider.Context ctx) {
        this(ctx, new FlagshipGeoModel(), FlagshipCanvas.ELECTROLYZER, 0.25);
    }

    /** The electrolysis plant: 2 x 2 x 2 from its controller, four cells, twelve lenses, the big screen. */
    public static FlagshipGeoRenderer plant(BlockEntityRendererProvider.Context ctx) {
        return new FlagshipGeoRenderer(ctx, new FlagshipGeoModel("electrolysis_plant",
                new String[]{"water_0", "water_1", "water_2", "water_3"}, 12), FlagshipCanvas.PLANT, 2.5);
    }

    /** The jaw crusher: flywheels, swing jaw, feed and grit; the item screen in the front cabinet. */
    public static FlagshipGeoRenderer crusher(BlockEntityRendererProvider.Context ctx) {
        return new FlagshipGeoRenderer(ctx, new FlagshipGeoModel("crusher", new String[0], 5), FlagshipCanvas.CRUSHER, 0.25);
    }

    /** The arc furnace: three electrodes hunting on their arms, the arcs and the melt glowing while it runs. */
    public static FlagshipGeoRenderer arcFurnace(BlockEntityRendererProvider.Context ctx) {
        return new FlagshipGeoRenderer(ctx, new FlagshipGeoModel("arc_furnace", new String[0], 5), FlagshipCanvas.ARC_FURNACE, 0.25);
    }

    /** The hydraulic press: the ram stroking onto the blank, the screen in the crown. */
    public static FlagshipGeoRenderer press(BlockEntityRendererProvider.Context ctx) {
        return new FlagshipGeoRenderer(ctx, new FlagshipGeoModel("press", new String[0], 6), FlagshipCanvas.PRESS, 0.25);
    }

    private FlagshipGeoRenderer(BlockEntityRendererProvider.Context ctx, FlagshipGeoModel model,
                                    FlagshipCanvas.Layout layout, double reach) {
        super(model);
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
        canvas = new FlagshipCanvas(ctx, layout);
        this.reach = reach;
    }

    @Override
    public void render(ProcessingMachineBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        super.render(be, partialTick, pose, buffers, light, overlay);
        canvas.render(be, partialTick, pose, buffers, light, overlay);
    }

    @Override
    public AABB getRenderBoundingBox(ProcessingMachineBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(reach).expandTowards(0, 0.4, 0);
    }
}
