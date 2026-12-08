package com.pizzaparker07.spacebreaker.testmod.spaceflight;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceScene;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightModule;
import com.pizzaparker07.spacebreaker.core.astro.AstroBody;
import com.pizzaparker07.spacebreaker.core.astro.BodyAdapter;
import com.pizzaparker07.spacebreaker.core.astro.BodySystem;
import com.pizzaparker07.spacebreaker.core.astro.StateVector;
import com.pizzaparker07.spacebreaker.core.astro.Vec3;
import com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Spacebreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpaceflightGameTests {
    /** The scene, or null in a test world made without the mod's dimensions (then the test passes untested, as elsewhere). */
    private static ServerLevel scene(GameTestHelper helper) {
        return helper.getLevel().getServer().getLevel(SpaceScene.EARTH_MOON);
    }

    private static ShipEntity ship(ServerLevel level, double x, double y, double z) {
        ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(level);
        if (ship == null) {
            throw new AssertionError("spacecraft entity type missing");
        }
        ship.moveTo(x, y, z);
        level.setChunkForced(ship.chunkPosition().x, ship.chunkPosition().z, true);
        level.addFreshEntity(ship);
        return ship;
    }

    private static void release(ServerLevel level, ShipEntity ship) {
        level.setChunkForced(ship.chunkPosition().x, ship.chunkPosition().z, false);
    }

    @GameTest(template = "empty")
    public static void sceneLoadsAndKeepsTime(GameTestHelper helper) {
        ServerLevel scene = scene(helper);
        if (scene == null) {
            helper.succeed();
            return;
        }
        // nobody there: the scene clock follows the world clock, and the sky reads it through the clock hook
        double world = BodyAdapter.worldSimTime(scene);
        helper.assertTrue(Math.abs(SpaceScene.time(scene) - world) < 1, "scene clock drifted from the world clock");
        helper.assertTrue(Math.abs(BodyAdapter.simTime(scene) - SpaceScene.time(scene)) < 1e-6, "scene clock not registered");
        helper.assertTrue(SpaceScene.warp(scene) == 1, "warp without anyone in the scene");
        helper.assertTrue(ShipEntity.modeFor(scene) == ShipEntity.SCENE, "scene mode");
        helper.assertTrue(ShipEntity.modeFor(helper.getLevel()) == ShipEntity.SURFACE, "overworld mode");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void craftHoldsItsOrbit(GameTestHelper helper) {
        ServerLevel scene = scene(helper);
        if (scene == null) {
            helper.succeed();
            return;
        }
        BodySystem sys = SpaceScene.system(scene).orElseThrow();
        AstroBody earth = sys.require(SpaceScene.CENTRAL);
        double r0 = earth.radius() + 400_000;
        StateVector start = ShipRules.circular(earth, new Vec3(1, 0, 0), new Vec3(0, 1, 0), r0);
        ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(scene);
        ship.setSceneState(start);
        double t0 = SpaceScene.time(scene);
        helper.onEachTick(ship::tick);
        helper.runAtTickTime(100, () -> {
            StateVector s = ship.sceneState();
            helper.assertTrue(s != null, "left the scene");
            double r = s.position().length();
            double flown = SpaceScene.time(scene) - t0;
            helper.assertTrue(flown > 1000, "scene time did not run (" + flown + " s)");
            helper.assertTrue(Math.abs(r - r0) < 0.02 * r0, "orbit drifted to " + (r - earth.radius()) / 1000 + " km");
            helper.assertTrue(ship.position().length() > SpaceScene.SCALE.radiusBlocks(), "drawn inside Earth");
            helper.succeed();
        });
    }

    /** A craft descending onto the Moon with Δv to spare lands (changes dimension); with empty tanks it swings back out. */
    @GameTest(template = "empty")
    public static void moonLandingNeedsDeltaV(GameTestHelper helper) {
        ServerLevel scene = scene(helper);
        if (scene == null) {
            helper.succeed();
            return;
        }
        BodySystem sys = SpaceScene.system(scene).orElseThrow();
        AstroBody earth = sys.require(SpaceScene.CENTRAL), moon = sys.require("spacebreaker:moon");
        double t = SpaceScene.time(scene);
        Vec3 mp = sys.position(moon, t).sub(sys.position(earth, t));
        Vec3 mv = sys.velocity(moon, t).sub(sys.velocity(earth, t));
        Vec3 up = mp.scale(-1).normalize();
        StateVector approach = new StateVector(mp.add(up.scale(moon.radius() + 1_000)), mv.add(up.scale(-100)));

        var at = SpaceScene.toBlocks(approach.position());
        ShipEntity dry = ship(scene, at.x, at.y, at.z);
        dry.setSceneState(approach);
        dry.setPropellant(0);
        dry.tick();
        dry.tick();
        StateVector after = dry.sceneState();
        helper.assertTrue(!dry.isRemoved() && after != null, "landed without propellant");
        Vec3 rel = after.position().sub(mp), vel = after.velocity().sub(mv);
        helper.assertTrue(rel.dot(vel) > 0, "not pushed back out");
        dry.discard();
        release(scene, dry);

        ShipEntity full = ship(scene, at.x, at.y, at.z);
        full.setSceneState(approach);
        double before = full.propellant();
        full.tick();
        full.tick();
        helper.assertTrue(full.isRemoved() && full.getRemovalReason() == Entity.RemovalReason.CHANGED_DIMENSION, "did not land");
        helper.assertTrue(full.propellant() < before, "landing was free");
        release(scene, full);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void undockingFarFromStationEntersScene(GameTestHelper helper) {
        ServerLevel orbit = helper.getLevel().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, Spacebreaker.id("earth_orbit")));
        if (orbit == null) {
            helper.succeed();
            return;
        }
        ShipEntity near = ship(orbit, 100, 160, 0);
        near.tick();
        helper.assertTrue(!near.isRemoved() && near.mode() == ShipEntity.POCKET, "near the station: should stay in the pocket");
        near.discard();
        release(orbit, near);
        ShipEntity far = ship(orbit, ShipEntity.POCKET_EXIT + 20, 160, 0);
        far.tick();
        helper.assertTrue(far.isRemoved() && far.getRemovalReason() == Entity.RemovalReason.CHANGED_DIMENSION, "did not leave the pocket");
        release(orbit, far);
        helper.succeed();
    }

    /** On a world's surface the craft falls under its gravity and stays a surface craft. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void craftFallsOnASurface(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 40, 1.5));
        ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(level);
        ship.moveTo(at.x, at.y, at.z);
        level.addFreshEntity(ship);
        double y0 = ship.getY();
        helper.runAtTickTime(20, () -> {
            helper.assertTrue(ship.mode() == ShipEntity.SURFACE, "not a surface craft");
            helper.assertTrue(ship.getY() < y0 - 0.5, "did not fall (" + (y0 - ship.getY()) + " blocks)");
            ship.discard();
            helper.succeed();
        });
    }
}
