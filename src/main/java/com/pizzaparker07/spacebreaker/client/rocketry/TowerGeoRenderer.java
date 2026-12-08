package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pizzaparker07.spacebreaker.content.rocketry.pad.ServiceTowerBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Draws a service tower segment from the block that carries it (see {@link ServiceTowerBlockEntity#segment()}); the
 * other blocks of the tower draw nothing. The lamps glow (glow mask).
 */
public class TowerGeoRenderer extends GeoBlockRenderer<ServiceTowerBlockEntity> {
    public TowerGeoRenderer(BlockEntityRendererProvider.Context ctx) {
        super(new TowerGeoModel());
        // only the top has lamps: GeckoLib refuses (and draws black) a glow mask with no lit texel, so the other
        // segments go without the layer
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            public void render(PoseStack pose, ServiceTowerBlockEntity be, software.bernie.geckolib.cache.object.BakedGeoModel model,
                               net.minecraft.client.renderer.RenderType type, MultiBufferSource buffers,
                               com.mojang.blaze3d.vertex.VertexConsumer buffer, float partialTick, int light, int overlay) {
                String seg = be.segment();
                if (seg != null && seg.startsWith("top")) {
                    super.render(pose, be, model, type, buffers, buffer, partialTick, light, overlay);
                }
            }
        });
    }

    @Override
    public void render(ServiceTowerBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be.segment() != null) {
            super.render(be, partialTick, pose, buffers, around(be), overlay);
        }
    }

    /**
     * The light round the segment, not inside it: the tower's own blocks (and lamps or platforms on top of it) can
     * shade the column's inside, while the open lattice stands in the light around it.
     */
    private static int around(ServiceTowerBlockEntity be) {
        var level = be.getLevel();
        net.minecraft.core.BlockPos p = be.getBlockPos();
        int sky = 0, block = 0;
        for (net.minecraft.core.BlockPos q : new net.minecraft.core.BlockPos[]{p, p.west(), p.north(), p.east(2), p.south(2),
                p.above().west(), p.above().east(2)}) {
            int c = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, q);
            sky = Math.max(sky, net.minecraft.client.renderer.LightTexture.sky(c));
            block = Math.max(block, net.minecraft.client.renderer.LightTexture.block(c));
        }
        return net.minecraft.client.renderer.LightTexture.pack(block, sky);
    }

    @Override
    public AABB getRenderBoundingBox(ServiceTowerBlockEntity be) {
        // the segment reaches over the neighbouring columns and up two blocks (the top's mast further)
        return new AABB(be.getBlockPos()).expandTowards(1, 4, 1).inflate(0.2);
    }
}
