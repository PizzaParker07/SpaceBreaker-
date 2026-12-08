package com.pizzaparker07.spacebreaker.client.rocketry;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/**
 * A tower attachment drawn as its GeckoLib model (crew access arm, fuel umbilical; built by
 * tools/models/modules/geo_pad_arms.py), turned to the block's facing. These have no lamps, so no glow layer (GeckoLib
 * draws a model with an all-dark glow mask black). The box reaches out to the rocket the parts swing towards.
 */
public class PadPartGeoRenderer<T extends BlockEntity & GeoAnimatable> extends GeoBlockRenderer<T> {
    private final double reach;

    public PadPartGeoRenderer(String model, double reach) {
        super(new DefaultedBlockGeoModel<>(Spacebreaker.id(model)));
        this.reach = reach;
    }

    public static <T extends BlockEntity & GeoAnimatable> PadPartGeoRenderer<T> arm(BlockEntityRendererProvider.Context ctx) {
        return new PadPartGeoRenderer<>("crew_access_arm", 2.5);
    }

    public static <T extends BlockEntity & GeoAnimatable> PadPartGeoRenderer<T> umbilical(BlockEntityRendererProvider.Context ctx) {
        return new PadPartGeoRenderer<>("fuel_umbilical", 1.5);
    }

    @Override
    public AABB getRenderBoundingBox(T be) {
        return new AABB(be.getBlockPos()).inflate(reach);
    }
}
