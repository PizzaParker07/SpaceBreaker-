package com.pizzaparker07.spacebreaker.testmod.showcase;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightModule;
import net.minecraft.client.CameraType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The spacecraft's hull from four sides, parked in the Earth-orbit pocket. */
final class SpacecraftModelScenario implements ShowcaseScenario {
    private static final ResourceKey<Level> ORBIT = ResourceKey.create(Registries.DIMENSION, Spacebreaker.id("earth_orbit"));
    private static final Vec3 SHIP = new Vec3(0.5, 160, 0.5);
    private static final Vec3 CENTRE = SHIP.add(0, 1.5, 0);

    @Override
    public ResourceKey<Level> dimension() {
        return ORBIT;
    }

    @Override
    public void build(ServerLevel level) {
        ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(level);
        ship.moveTo(SHIP.x, SHIP.y, SHIP.z, 0F, 0F);
        level.addFreshEntity(ship);
    }

    private static ShowcaseDriver.Shot from(String name, double x, double y, double z) {
        Vec3 d = CENTRE.subtract(x, y + 1.62, z).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.asin(-d.y));
        return new ShowcaseDriver.Shot(name, 6000, x, y, z, yaw, pitch, true, CameraType.FIRST_PERSON, 80, p -> {
        }, null);
    }

    @Override
    public List<ShowcaseDriver.Shot> shots() {
        return List.of(
                from("spacecraft_01_front", -9, 162, 15),
                from("spacecraft_02_side", -15, 160.5, 0.5),
                from("spacecraft_03_rear", 9, 162.5, -16),
                from("spacecraft_04_above", 6, 170, 6));
    }
}
