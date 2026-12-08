package com.pizzaparker07.spacebreaker.content.spaceflight;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.worldgen.SpaceSceneLayout;
import com.pizzaparker07.spacebreaker.core.astro.BodyAdapter;
import com.pizzaparker07.spacebreaker.core.astro.Vec3;
import com.pizzaparker07.spacebreaker.core.astro.flight.SceneScale;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.joml.Vector3d;

import java.util.List;

/**
 * The Earth–Moon travel scene: a dimension centred on Earth where distances are compressed by {@link SceneScale} and
 * time runs on its own clock, so a pilot can fly in real time and warp through long coasts.
 */
public final class SpaceScene {
    public static final ResourceKey<Level> EARTH_MOON = ResourceKey.create(Registries.DIMENSION, Spacebreaker.id("space_earth_moon"));
    public static final SceneScale SCALE = SceneScale.EARTH_MOON;
    public static final String CENTRAL = "spacebreaker:earth";
    public static final List<String> BODIES = List.of("spacebreaker:earth", "spacebreaker:moon");
    /** Simulated seconds per tick at warp 1 (real time). */
    public static final double TICK_SECONDS = 0.05;
    /** Furthest a craft is drawn from the ecliptic plane, blocks (the dimension spans −1024..1024). */
    public static final double MAX_Y = 1000;

    private SpaceScene() {
    }

    private static final java.util.Map<Object, com.pizzaparker07.spacebreaker.core.astro.BodySystem> SYSTEMS =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** The body system of a level's registries, built once per registry (data packs reload into a new one). */
    public static java.util.Optional<com.pizzaparker07.spacebreaker.core.astro.BodySystem> system(Level level) {
        return com.pizzaparker07.spacebreaker.core.body.Bodies.registry(level.registryAccess())
                .map(reg -> SYSTEMS.computeIfAbsent(reg, r -> BodyAdapter.system(reg)));
    }

    public static boolean isScene(Level level) {
        return level.dimension() == EARTH_MOON || level.dimension().equals(EARTH_MOON);
    }

    /** Block position of a point given relative to the central body (ecliptic, m). */
    public static net.minecraft.world.phys.Vec3 toBlocks(Vec3 relMetres) {
        Vector3d v = SpaceSceneLayout.toScene(SCALE.toBlocks(relMetres)).add(SpaceSceneLayout.ORIGIN);
        return new net.minecraft.world.phys.Vec3(v.x, Math.max(-MAX_Y, Math.min(MAX_Y, v.y)), v.z);
    }

    /** Direction (or any vector) in the Minecraft scene frame as an ecliptic vector. */
    public static Vec3 toEcliptic(net.minecraft.world.phys.Vec3 v) {
        return SpaceSceneLayout.fromScene(new Vector3d(v.x, v.y, v.z));
    }

    /** Ecliptic vector in the Minecraft scene frame. */
    public static net.minecraft.world.phys.Vec3 toWorld(Vec3 v) {
        Vector3d s = SpaceSceneLayout.toScene(v);
        return new net.minecraft.world.phys.Vec3(s.x, s.y, s.z);
    }

    // ---------------------------------------------------------------- clock

    /**
     * The scene clock: simulated time {@code time} at game tick {@code tick}, advancing {@code warp} simulated seconds
     * per real second from there.
     */
    public record Anchor(long tick, double time, int warp) {
        public double at(long gameTick) {
            return time + (gameTick - tick) * TICK_SECONDS * warp;
        }
    }

    /** Clock on the client, set by {@link SpaceflightNet.ClockPayload}. */
    static volatile Anchor clientAnchor;

    public static void registerClock() {
        BodyAdapter.registerClock(EARTH_MOON, SpaceScene::time);
    }

    /** Simulated time in the scene (s from J2000). */
    public static double time(Level level) {
        if (level instanceof ServerLevel server) {
            return Clock.of(server).anchor(server).at(server.getGameTime());
        }
        Anchor a = clientAnchor;
        return a == null ? BodyAdapter.worldSimTime(level) : a.at(level.getGameTime());
    }

    public static int warp(Level level) {
        if (level instanceof ServerLevel server) {
            return Clock.of(server).anchor(server).warp();
        }
        Anchor a = clientAnchor;
        return a == null ? 1 : a.warp();
    }

    /** Changes the scene's warp from now on, keeping time continuous, and tells the clients there. */
    public static void setWarp(ServerLevel scene, int warp) {
        Clock c = Clock.of(scene);
        Anchor now = c.anchor(scene);
        long tick = scene.getGameTime();
        c.anchor = new Anchor(tick, now.at(tick), warp);
        c.setDirty();
        SpaceflightNet.sendClock(scene, c.anchor);
    }

    /** The scene's saved clock. While nobody is in the scene it re-joins the world clock at warp 1. */
    public static final class Clock extends SavedData {
        private Anchor anchor;

        static Clock of(ServerLevel scene) {
            return scene.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Clock::new, Clock::load), "spacebreaker_scene_clock");
        }

        Anchor anchor(ServerLevel scene) {
            // nobody here: the scene follows the world clock, so it is never behind when someone arrives
            if (anchor == null || scene.players().isEmpty()) {
                Anchor world = new Anchor(scene.getGameTime(), BodyAdapter.worldSimTime(scene), 1);
                if (anchor == null || Math.abs(anchor.at(world.tick()) - world.time()) > 1 || anchor.warp() != 1) {
                    anchor = world;
                    setDirty();
                }
            }
            return anchor;
        }

        static Clock load(CompoundTag tag, HolderLookup.Provider registries) {
            Clock c = new Clock();
            if (tag.contains("time")) {
                c.anchor = new Anchor(tag.getLong("tick"), tag.getDouble("time"), Math.max(1, tag.getInt("warp")));
            }
            return c;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            if (anchor != null) {
                tag.putLong("tick", anchor.tick());
                tag.putDouble("time", anchor.time());
                tag.putInt("warp", anchor.warp());
            }
            return tag;
        }
    }
}
