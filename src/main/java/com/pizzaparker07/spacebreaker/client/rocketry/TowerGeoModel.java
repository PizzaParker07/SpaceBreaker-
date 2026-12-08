package com.pizzaparker07.spacebreaker.client.rocketry;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.pad.ServiceTowerBlockEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/** The service tower segments (geo/block/service_tower_*.geo.json, built by tools/models/modules/geo_service_tower.py). */
public class TowerGeoModel extends GeoModel<ServiceTowerBlockEntity> {
    private static String name(ServiceTowerBlockEntity be) {
        String seg = be.segment();
        return "service_tower_" + (seg == null ? "middle_1" : seg);
    }

    @Override
    public ResourceLocation getModelResource(ServiceTowerBlockEntity be) {
        return Spacebreaker.id("geo/block/" + name(be) + ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(ServiceTowerBlockEntity be) {
        return Spacebreaker.id("textures/block/" + name(be) + ".png");
    }

    @Override
    public ResourceLocation getAnimationResource(ServiceTowerBlockEntity be) {
        return Spacebreaker.id("animations/block/" + name(be) + ".animation.json");
    }
}
