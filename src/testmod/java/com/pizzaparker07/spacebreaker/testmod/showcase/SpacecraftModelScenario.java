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

    private static boolean firing;

    private static ShowcaseDriver.Shot burning(ShowcaseDriver.Shot shot) {
        return new ShowcaseDriver.Shot(shot.name(), shot.time(), shot.x(), shot.y(), shot.z(), shot.yaw(), shot.pitch(), shot.hideGui(),
                shot.camera(), shot.minTicks(), shot.serverSetup(), () -> {
            if (!firing) {
                firing = true;
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                        (net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> fullThrottle());
            }
        });
    }

    /** Client side: every craft in view at full throttle. */
    private static void fullThrottle() {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        try {
            var f = ShipEntity.class.getDeclaredField("THROTTLE");
            f.setAccessible(true);
            @SuppressWarnings("unchecked")
            var key = (net.minecraft.network.syncher.EntityDataAccessor<Float>) f.get(null);
            for (var e : level.entitiesForRendering()) {
                if (e instanceof ShipEntity ship) {
                    ship.getEntityData().set(key, 1F);
                }
            }
        } catch (ReflectiveOperationException ex) {
            firing = false;
        }
    }

    /** Aboard in first person, looking where the hull points (it swings round to the view). */
    private static ShowcaseDriver.Shot aboard(String name, float yaw, float pitch) {
        return aboard(name, yaw, pitch, CameraType.FIRST_PERSON);
    }

    private static ShowcaseDriver.Shot aboard(String name, float yaw, float pitch, CameraType camera) {
        return new ShowcaseDriver.Shot(name, 6000, SHIP.x, SHIP.y + 3, SHIP.z, yaw, pitch, true, camera, 120, p -> {
            var ships = p.serverLevel().getEntitiesOfClass(ShipEntity.class, p.getBoundingBox().inflate(16));
            if (!ships.isEmpty() && p.getVehicle() != ships.get(0)) {
                p.startRiding(ships.get(0), true);
            }
        }, null);
    }

    @Override
    public List<ShowcaseDriver.Shot> shots() {
        return List.of(
                from("spacecraft_01_front", -9, 162, 15),
                from("spacecraft_02_side", -15, 160.5, 0.5),
                from("spacecraft_03_rear", 9, 162.5, -16),
                from("spacecraft_04_above", 6, 170, 6),
                // the engine at full throttle (set on the client: nobody flies it), from behind and from the side
                burning(from("spacecraft_05_burn_rear", 7, 162, -18)),
                burning(from("spacecraft_06_burn_side", -16, 161, -4)),
                // the cockpit view: the nose is left out around the eyes, which turn with the hull
                aboard("spacecraft_07_cockpit_ahead", 0, 10),
                aboard("spacecraft_08_cockpit_up", 30, -45),
                aboard("spacecraft_09_aboard_outside", 30, -45, CameraType.THIRD_PERSON_BACK));
    }
}
