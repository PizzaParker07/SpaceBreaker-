package com.pizzaparker07.spacebreaker.client.spaceflight;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

/**
 * The standard spacecraft hull (geo/block/spacecraft.geo.json, atlas and glow mask built by
 * tools/models/modules/geo_spacecraft.py): capsule, service module with RCS quads and solar wings, engine bell. The
 * exhaust plume and the RCS puffs show only while the engine fires.
 */
public class ShipGeoModel extends GeoModel<ShipEntity> {
    private static final ResourceLocation MODEL = Spacebreaker.id("geo/block/spacecraft.geo.json");
    private static final ResourceLocation TEXTURE = Spacebreaker.id("textures/block/spacecraft.png");
    private static final ResourceLocation ANIMATIONS = Spacebreaker.id("animations/block/spacecraft.animation.json");

    @Override
    public ResourceLocation getModelResource(ShipEntity ship) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(ShipEntity ship) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(ShipEntity ship) {
        return ANIMATIONS;
    }

    @Override
    public void setCustomAnimations(ShipEntity ship, long instanceId, AnimationState<ShipEntity> state) {
        super.setCustomAnimations(ship, instanceId, state);
        boolean burning = ship.burning();
        getBone("flame").ifPresent(b -> {
            b.setHidden(!burning);
            // a flickering plume
            float f = 0.9F + 0.15F * (float) Math.sin((ship.tickCount + state.getPartialTick()) * 2.3);
            b.setScaleZ(f);
        });
        getBone("rcs_glow").ifPresent(b -> b.setHidden(!burning));
    }
}
