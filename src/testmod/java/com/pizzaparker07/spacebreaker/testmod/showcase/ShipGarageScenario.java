package com.pizzaparker07.spacebreaker.testmod.showcase;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipModule;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightModule;
import net.minecraft.client.CameraType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shipyard modules, parked in the Earth-orbit pocket: each module alone, a few crafts put together from them from
 * three sides, and one craft turned all the way round (turntable frames).
 */
final class ShipGarageScenario implements ShowcaseScenario {
    private static final ResourceKey<Level> ORBIT = ResourceKey.create(Registries.DIMENSION, Spacebreaker.id("earth_orbit"));
    private static final Vec3 SHIP = new Vec3(0.5, 160, 0.5);

    /** Crafts to show, nose first. */
    private static final List<List<ShipModule>> CRAFTS = List.of(
            List.of(ShipModule.NOSE_CAPSULE, ShipModule.TANK_CYLINDER, ShipModule.ENGINE_SINGLE),
            List.of(ShipModule.NOSE_CANOPY, ShipModule.TANK_CONFORMAL, ShipModule.ENGINE_TWIN),
            List.of(ShipModule.NOSE_BRIDGE, ShipModule.TANK_SPHERE, ShipModule.ENGINE_NUCLEAR),
            List.of(ShipModule.NOSE_CANOPY, ShipModule.TANK_CYLINDER, ShipModule.TANK_CYLINDER, ShipModule.ENGINE_QUAD));

    @Override
    public ResourceKey<Level> dimension() {
        return ORBIT;
    }

    @Override
    public void build(ServerLevel level) {
    }

    private static void park(ServerPlayer p, List<ShipModule> modules) {
        ServerLevel level = p.server.getLevel(ORBIT);
        for (ShipEntity old : level.getEntitiesOfClass(ShipEntity.class, new AABB(SHIP, SHIP).inflate(64))) {
            old.discard();
        }
        ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(level);
        ship.moveTo(SHIP.x, SHIP.y, SHIP.z, 0F, 0F);
        ship.setLayout(modules.stream().map(ShipModule::layoutId).toList());
        level.addFreshEntity(ship);
    }

    /** A camera {@code dist} blocks from the craft's middle, at {@code angle} degrees round it from the nose, looking at it. */
    private static ShowcaseDriver.Shot view(String name, List<ShipModule> modules, double angle, double dist, double up) {
        return view(name, modules, angle, dist, up, 0);
    }

    /** As above, looking at a point {@code along} blocks forward of the craft's middle (negative: toward the tail). */
    private static ShowcaseDriver.Shot view(String name, List<ShipModule> modules, double angle, double dist, double up, double along) {
        Vec3 centre = SHIP.add(0, 2.6, along);
        double a = Math.toRadians(angle);
        Vec3 eye = centre.add(Math.sin(a) * dist, up, Math.cos(a) * dist);
        Vec3 d = centre.subtract(eye).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.asin(-d.y));
        return new ShowcaseDriver.Shot(name, 6000, eye.x, eye.y - 1.62, eye.z, yaw, pitch, true, CameraType.FIRST_PERSON, 40,
                p -> park(p, modules), null);
    }

    @Override
    public List<ShowcaseDriver.Shot> shots() {
        List<ShowcaseDriver.Shot> s = new ArrayList<>();
        for (ShipModule m : ShipModule.all()) {
            s.add(view("ship_module_" + m.id(), List.of(m), 70, 10, 3));
        }
        for (int i = 0; i < CRAFTS.size(); i++) {
            List<ShipModule> c = CRAFTS.get(i);
            s.add(view(String.format(Locale.ROOT, "ship_craft_%d_front", i + 1), c, 35, 15, 4));
            s.add(view(String.format(Locale.ROOT, "ship_craft_%d_side", i + 1), c, 95, 15, 2));
            s.add(view(String.format(Locale.ROOT, "ship_craft_%d_rear", i + 1), c, 150, 15, 5));
        }
        s.add(view("ship_closeup_canopy", CRAFTS.get(1), 40, 10, 5, 4));
        s.add(view("ship_closeup_bridge", CRAFTS.get(2), 35, 11, 3, 5));
        s.add(view("ship_closeup_engines", CRAFTS.get(3), 145, 10, 3, -6));
        s.add(view("ship_closeup_spheres", CRAFTS.get(2), 80, 10, 4, 0));
        for (int k = 0; k < 12; k++) {
            s.add(view(String.format(Locale.ROOT, "ship_turntable_%02d", k), CRAFTS.get(2), k * 30, 16, 4));
        }
        return s;
    }
}
