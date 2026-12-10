package com.pizzaparker07.spacebreaker.testmod.showcase;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftDesign;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipModule;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipPaint;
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
            // fighter, explorer, freighter, shuttle
            List.of(ShipModule.NOSE_FIGHTER, ShipModule.BODY_FIGHTER, ShipModule.ENGINE_TWIN_BOX, ShipModule.WINGS_DELTA,
                    ShipModule.RCS_QUADS, ShipModule.SENSOR_DOME, ShipModule.LEGS_HYDRAULIC, ShipModule.HARDPOINTS),
            List.of(ShipModule.NOSE_SENSOR, ShipModule.BODY_EXPLORER, ShipModule.ENGINE_SINGLE_BOX, ShipModule.WINGS_FORWARD,
                    ShipModule.RCS_PODS, ShipModule.SENSOR_DISH, ShipModule.LEGS_SKIDS),
            List.of(ShipModule.NOSE_COMMAND, ShipModule.BODY_CARGO, ShipModule.BODY_CARGO, ShipModule.ENGINE_QUAD_BOX,
                    ShipModule.RCS_QUADS, ShipModule.SENSOR_MAST, ShipModule.LEGS_HYDRAULIC),
            List.of(ShipModule.NOSE_COMMAND, ShipModule.BODY_EXPLORER, ShipModule.ENGINE_BELL_SHROUD, ShipModule.WINGS_DELTA),
            // a hybrid: a military nose and drive on a civil tank, joined by collars
            List.of(ShipModule.NOSE_FIGHTER, ShipModule.TANK_SPHERE, ShipModule.ENGINE_QUAD_BOX));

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
        return view(name, modules, angle, dist, up, along, 2.6);
    }

    /** Looking at the craft's middle at {@code height} blocks above its feet. */
    private static ShowcaseDriver.Shot viewAt(String name, List<ShipModule> modules, double angle, double dist, double up, double height) {
        return view(name, modules, angle, dist, up, 0, height);
    }

    private static ShowcaseDriver.Shot view(String name, List<ShipModule> modules, double angle, double dist, double up, double along, double height) {
        Vec3 centre = SHIP.add(0, height, along);
        double a = Math.toRadians(angle);
        Vec3 eye = centre.add(Math.sin(a) * dist, up, Math.cos(a) * dist);
        Vec3 d = centre.subtract(eye).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.asin(-d.y));
        return new ShowcaseDriver.Shot(name, 6000, eye.x, eye.y, eye.z, yaw, pitch, true, CameraType.FIRST_PERSON, 40,
                p -> park(p, modules), null);
    }

    @Override
    public List<ShowcaseDriver.Shot> shots() {
        List<ShowcaseDriver.Shot> s = new ArrayList<>();
        for (ShipModule m : ShipModule.all()) {
            // framed by the module's own size: its longest side fills about two thirds of the picture
            var one = com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipAssembler.layout(List.of(m));
            float[] size = com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftSpec.size(one);
            double span = Math.max(size[0], Math.max(size[1], size[2]));
            double d = Math.max(2.4, 0.95 * span + 0.6);
            double aim = one.axisY() + (m.slot() == ShipModule.Slot.SENSOR ? 1.5 : 0);   // the module's axis (a sensor stands above it)
            s.add(m.slot() == ShipModule.Slot.WINGS ? viewAt("ship_module_" + m.id(), List.of(m), 25, d, 0.35 * d, aim)
                    : viewAt("ship_module_" + m.id(), List.of(m), 70, d, 0.3 * d, aim));
        }
        for (int i = 0; i < CRAFTS.size(); i++) {
            List<ShipModule> c = CRAFTS.get(i);
            double d = 0.5 * com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipAssembler.layout(c).length() + 1.5;
            s.add(view(String.format(Locale.ROOT, "ship_craft_%d_front", i + 1), c, 35, d, 0.25 * d));
            // from the side the near wing tip is the closest part: stand off at least half the span and a margin
            double halfSpan = c.stream().anyMatch(m -> m.slot() == ShipModule.Slot.WINGS) ? 5.6 : 3.5;
            double side = Math.max(d, halfSpan + 4.5);
            s.add(view(String.format(Locale.ROOT, "ship_craft_%d_side", i + 1), c, 95, side, 0.12 * side));
            s.add(view(String.format(Locale.ROOT, "ship_craft_%d_rear", i + 1), c, 150, d, 0.3 * d));
            s.add(view(String.format(Locale.ROOT, "ship_craft_%d_top", i + 1), c, 0.1, 0.2, 1.05 * d));
        }
        s.add(view("ship_closeup_nose", CRAFTS.get(0), 40, 7, 3, 3));
        s.add(view("ship_closeup_engines", CRAFTS.get(0), 150, 7, 2, -3.5));
        for (int c = 0; c < 3; c++) {
            for (int k = 0; k < 12; k++) {
                s.add(view(String.format(Locale.ROOT, "ship_turntable_%d_%02d", c + 1, k), CRAFTS.get(c), k * 30, 16, 4));
            }
        }
        // the garage screen itself (in Turkish, as the owner plays it)
        s.add(garage("garage_1_slots", FIGHTER, "MILITARY", null, null, -32, 16, 1));
        s.add(garage("garage_2_engine_preview", FIGHTER, "MILITARY", CraftDesign.GarageSlot.ENGINE,
                FIGHTER.with(CraftDesign.GarageSlot.ENGINE, java.util.Optional.of(ShipModule.ENGINE_QUAD_BOX)), -150, 14, 1));
        s.add(garage("garage_3_civil", SHUTTLE, "CIVIL", CraftDesign.GarageSlot.BODY_2,
                SHUTTLE.with(CraftDesign.GarageSlot.BODY_2, java.util.Optional.of(ShipModule.TANK_CONFORMAL)), -40, 18, 1));
        s.add(garage("garage_4_paint", FIGHTER.withPaint(new ShipPaint(13, 3, 11, 1, 1, 1)), "PAINT", null, null, -28, 22, 1.1F));
        s.add(garage("garage_5_paint_camo", EXPLORER.withPaint(new ShipPaint(5, 6, 4, 5, 2, 2)), "PAINT", null, null, 35, 14, 1));
        s.add(garage("garage_6_paint_stripes", HYBRID.withPaint(new ShipPaint(7, 0, 12, 2, 3, 0)), "PAINT", null, null, -55, 20, 1));
        s.add(garage("garage_7_emblem_close", FIGHTER.withPaint(new ShipPaint(13, 3, 11, 1, 1, 1)), "PAINT", null, null, -90, 4, 2.4F));
        s.add(garage("garage_8_emblem_hybrid", HYBRID.withPaint(new ShipPaint(7, 0, 12, 2, 3, 0)), "PAINT", null, null, -75, 10, 1.3F));
        // proof that a garage design builds: the fighter put in a shipyard berth by the real build step
        s.add(built("garage_build_berth", 12, 6, 17));
        s.add(built("garage_build_berth_close", 3, 3, 9));
        // first person from the fighter's seat, in the station pocket looking at a station; then with the fuel running out
        s.add(cockpit("cockpit_fighter_pocket", FIGHTER.withPaint(new ShipPaint(13, 3, 11, 1, 1, 1)), 1.0, 0F));
        s.add(cockpit("cockpit_fighter_lowfuel", FIGHTER.withPaint(new ShipPaint(13, 3, 11, 1, 1, 1)), 0.07, 0F));
        // looking round from the seat (the craft turns with the pilot's view; the head tilts freely)
        float[][] look = {{-90, 0}, {-90, -20}, {-75, -30}, {-60, -15}, {-60, 10}, {-75, 30}, {-90, 40}, {-105, 30}, {-120, 10}, {-120, -15},
                {-105, -30}, {-90, -20}};
        s.add(cockpit("cockpit_look_00", FIGHTER.withPaint(new ShipPaint(13, 3, 11, 1, 1, 1)), 0.6, 0F));
        for (int k = 1; k < look.length; k++) {
            final float yaw = look[k][0], pitch = look[k][1];
            s.add(ShowcaseDriver.Shot.stay(String.format(Locale.ROOT, "cockpit_look_%02d", k), 6000, true, CameraType.FIRST_PERSON, 12, null, () -> {
                var mc = net.minecraft.client.Minecraft.getInstance();
                if (mc.player != null) {
                    mc.player.setYRot(yaw);
                    mc.player.setXRot(pitch);
                }
            }));
        }
        s.add(cockpit("cockpit_fighter_up", FIGHTER.withPaint(new ShipPaint(13, 3, 11, 1, 1, 1)), 0.6, -30F));
        s.add(cockpit("cockpit_fighter_down", FIGHTER.withPaint(new ShipPaint(13, 3, 11, 1, 1, 1)), 0.6, 35F));
        // parked on the ground (the hull keeps still when the pilot looks down): the controls below, straight down at
        // the stick, throttle and seat, and up at the canopy and its night lights
        float[][] inside = {{0, 0}, {0, 55}, {0, 85}, {0, -50}};
        String[] names = {"ahead", "down", "steep", "up"};
        for (int k = 0; k < inside.length; k++) {
            s.add(cockpitGround("cockpit_inside_" + names[k], FIGHTER.withPaint(new ShipPaint(13, 3, 11, 1, 1, 1)), 0.6, inside[k][0], inside[k][1]));
        }
        // the garage at the yard's console with the docked craft a third full and the depot dry: its fuel bar
        s.add(berthFuel("garage_berth_fuel"));
        // the design as a hologram in the berth, then the build: parts seat one by one (frames a few ticks apart)
        s.add(yard("garage_holo", 3, 3, 9, 300, false));
        s.add(yard("garage_assemble_00", 3, 3, 9, 6, true));
        for (int k = 1; k < 10; k++) {
            s.add(ShowcaseDriver.Shot.stay(String.format(Locale.ROOT, "garage_assemble_%02d", k), 6000, true, CameraType.FIRST_PERSON, 7, null, null));
        }
        // hanging parts on a round civil body (wide) and on a flat military one (narrow), for the radial fit
        List<ShipModule> civilKit = List.of(ShipModule.NOSE_CAPSULE, ShipModule.TANK_CYLINDER, ShipModule.ENGINE_SINGLE, ShipModule.WINGS_DELTA,
                ShipModule.RCS_QUADS, ShipModule.SENSOR_MAST, ShipModule.LEGS_HYDRAULIC, ShipModule.HARDPOINTS);
        s.add(view("radial_civil_front", civilKit, 35, 12, 3));
        s.add(view("radial_civil_side", civilKit, 90, 13, 0.5));
        s.add(view("radial_civil_below", civilKit, 120, 11, -4));
        // camouflage on a short craft and a long one (olive and tan, orange stripe colour that camouflage leaves out)
        ShipPaint camo = new ShipPaint(5, 6, 12, 5, 0, 0);
        s.add(flight("camo_fighter", FIGHTER.withPaint(camo), 140, 13, 4));
        s.add(flight("camo_freighter", FREIGHTER.withPaint(camo), 140, 17, 5));
        // each line's factory paint (fresh designs: the paint follows the line)
        s.add(flight("default_military", CraftDesign.fresh(FIGHTER.parts()), 140, 13, 4));
        s.add(flight("default_military_freighter", CraftDesign.fresh(FREIGHTER.parts()), 140, 17, 5));
        s.add(flight("default_civil", CraftDesign.fresh(List.of("nose_capsule", "tank_cylinder", "tank_sphere", "engine_quad", "rcs_pods", "sensor_dish")),
                140, 16, 5));
        // driven from the keyboard alone: down to the engine slot, open it, one module down (previewed); paint by keys
        int down = org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN, enter = org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, tab = org.lwjgl.glfw.GLFW.GLFW_KEY_TAB,
                right = org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT;
        s.add(keyed("garage_keys_engine", FIGHTER, down, down, down, down, enter, down));
        s.add(keyed("garage_keys_paint", FIGHTER, tab, tab, down, down, down, down, right, right, down, right));
        // in flight: painted from the design tag, legs folded up, plumes out of every nozzle
        CraftDesign redFighter = FIGHTER.withPaint(new ShipPaint(13, 3, 11, 1, 1, 1));
        CraftDesign blueExplorer = EXPLORER.withPaint(new ShipPaint(7, 0, 12, 2, 3, 2));
        s.add(flight("garage_flight_fighter", redFighter, 140, 13, 4));
        s.add(flight("garage_flight_fighter_side", redFighter, 95, 13, 2));
        s.add(flight("garage_flight_explorer", blueExplorer, 145, 14, 4));
        s.add(flight("garage_flight_hybrid", HYBRID.withPaint(new ShipPaint(14, 4, 9, 3, 5, 1)), 150, 14, 4));
        for (int k = 0; k < 12; k++) {
            s.add(flight(String.format(Locale.ROOT, "garage_flight_spin_%02d", k), redFighter, k * 30, 15, 4));
        }
        for (int k = 0; k < 8; k++) {
            s.add(garage(String.format(Locale.ROOT, "garage_spin_%02d", k), FIGHTER.withPaint(new ShipPaint(13, 3, 11, 1, 1, 1)), "PAINT", null, null,
                    -28 + k * 45, 18, 1.1F));
        }
        return s;
    }

    /** The garage on a design, then these keys pressed in order (as a player at the keyboard would). */
    private static ShowcaseDriver.Shot keyed(String name, CraftDesign design, int... keys) {
        return new ShowcaseDriver.Shot(name, 6000, SHIP.x, SHIP.y + 40, SHIP.z, 0F, 0F, false, CameraType.FIRST_PERSON, 300, p -> {
        }, () -> {
            RocketryShowcaseClient.turkish();
            var mc = net.minecraft.client.Minecraft.getInstance();
            var screen = new com.pizzaparker07.spacebreaker.client.rocketry.GarageScreen(net.minecraft.core.BlockPos.ZERO, design);
            mc.setScreen(screen);
            screen.camera(-32, 16, 1);
            for (int k : keys) {
                screen.keyPressed(k, 0, 0);
            }
            mc.getToasts().clear();
        });
    }

    /**
     * The player in the pilot's seat of a design, in first person, a station ahead (east); the tanks {@code fuel}
     * full; looking {@code pitch} degrees down.
     */
    private static ShowcaseDriver.Shot cockpit(String name, CraftDesign design, double fuel, float pitch) {
        net.minecraft.core.Direction east = net.minecraft.core.Direction.EAST;
        Vec3 at = Vec3.atCenterOf(POCKET_YARD).add(-22, -3, 0.5);
        return new ShowcaseDriver.Shot(name, 6000, at.x, at.y + 3, at.z, -90F, pitch, true, CameraType.FIRST_PERSON, 300, p -> {
            ServerLevel level = p.server.getLevel(ORBIT);
            for (ShipEntity old : level.getEntitiesOfClass(ShipEntity.class, new AABB(Vec3.atCenterOf(POCKET_YARD), Vec3.atCenterOf(POCKET_YARD)).inflate(80))) {
                old.discard();
            }
            com.pizzaparker07.spacebreaker.content.rocketry.station.StationModule.buildCore(level, POCKET_YARD, east, "PizzaParker07");
            com.pizzaparker07.spacebreaker.content.rocketry.station.StationModule.SHIPYARD.attach(level, POCKET_YARD.relative(east, 3).above(2), "PizzaParker07");
            ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(level);
            ship.moveTo(at.x, at.y, at.z, -90F, 0F);
            com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftSpec.apply(ship, design);
            ship.setPropellant(com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftSpec.capacity(ship) * fuel);
            level.addFreshEntity(ship);
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);   // (creative beside a berth would refuel it)
            p.setYRot(-90F);
            p.setXRot(pitch);
            p.startRiding(ship, true);
        }, () -> {
            RocketryShowcaseClient.turkish();
            var mc = net.minecraft.client.Minecraft.getInstance();
            mc.setScreen(null);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        });
    }

    /**
     * The player in the pilot's seat of a design parked on open ground (where the hull does not pitch with the pilot's
     * view), looking {@code yaw} degrees off the nose and {@code pitch} degrees down.
     */
    private static ShowcaseDriver.Shot cockpitGround(String name, CraftDesign design, double fuel, float yaw, float pitch) {
        return new ShowcaseDriver.Shot(name, 6000, GROUND_X + 0.5, 120, GROUND_Z + 0.5, -90F + yaw, pitch, true, CameraType.FIRST_PERSON, 200, p -> {
            ServerLevel level = p.server.overworld();
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, GROUND_X, GROUND_Z);
            for (ShipEntity old : level.getEntitiesOfClass(ShipEntity.class, new AABB(GROUND_X - 40, y - 40, GROUND_Z - 40, GROUND_X + 40, y + 40, GROUND_Z + 40))) {
                old.discard();
            }
            ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(level);
            ship.moveTo(GROUND_X + 0.5, y + 0.2, GROUND_Z + 0.5, -90F, 0F);
            com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftSpec.apply(ship, design);
            ship.setPropellant(com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftSpec.capacity(ship) * fuel);
            level.addFreshEntity(ship);
            p.teleportTo(level, GROUND_X + 0.5, y + 3, GROUND_Z + 0.5, -90F + yaw, pitch);
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            p.startRiding(ship, true);
            p.setYRot(-90F + yaw);
            p.setXRot(pitch);
        }, () -> {
            RocketryShowcaseClient.turkish();
            var mc = net.minecraft.client.Minecraft.getInstance();
            mc.setScreen(null);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (mc.player != null) {
                mc.player.setYRot(-90F + yaw);
                mc.player.setXRot(pitch);
            }
        });
    }

    /** Where {@link #cockpitGround} parks its craft (overworld, open ground near spawn). */
    private static final int GROUND_X = 40, GROUND_Z = -40;

    private static ShowcaseDriver.Shot berthFuel(String name) {
        ShowcaseDriver.Shot built = yard(name, 3, 3, 9, 200, true);
        net.minecraft.core.Direction east = net.minecraft.core.Direction.EAST;
        net.minecraft.core.BlockPos mouth = YARD.relative(east, 3).above(2);
        net.minecraft.core.BlockPos console = mouth.relative(east).below().relative(east.getClockWise(), -2);
        return new ShowcaseDriver.Shot(name, built.time(), built.x(), built.y(), built.z(), built.yaw(), built.pitch(), false, built.camera(), 200, p -> {
            built.serverSetup().accept(p);
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);   // (a creative player beside it would fill it at once)
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            ServerLevel level = p.server.getLevel(ORBIT);
            for (ShipEntity ship : level.getEntitiesOfClass(ShipEntity.class, new AABB(Vec3.atCenterOf(YARD), Vec3.atCenterOf(YARD)).inflate(80))) {
                ship.setPropellant(com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftSpec.capacity(ship) * 0.3);
            }
        }, () -> {
            RocketryShowcaseClient.turkish();
            var mc = net.minecraft.client.Minecraft.getInstance();
            var screen = new com.pizzaparker07.spacebreaker.client.rocketry.GarageScreen(console, FIGHTER);
            screen.camera(-32, 16, 1);
            mc.setScreen(screen);
            mc.getToasts().clear();
        });
    }

    /** A station well inside the orbit pocket (the pocket keeps crafts within a couple of hundred blocks of its middle). */
    private static final net.minecraft.core.BlockPos POCKET_YARD = new net.minecraft.core.BlockPos(90, 150, 60);

    /** True while the parked crafts are shown burning (set on the client). */
    private static volatile boolean firing;
    private static boolean listening;

    /**
     * A garage design parked in orbit as the spacecraft it builds (its design applied as the build step does), seen
     * from {@code angle} degrees round it at {@code dist} blocks, its engines firing.
     */
    private static ShowcaseDriver.Shot flight(String name, CraftDesign design, double angle, double dist, double up) {
        Vec3 centre = SHIP.add(0, 2.6, 0);
        double a = Math.toRadians(angle);
        Vec3 eye = centre.add(Math.sin(a) * dist, up, Math.cos(a) * dist);
        Vec3 d = centre.subtract(eye).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.asin(-d.y));
        return new ShowcaseDriver.Shot(name, 6000, eye.x, eye.y, eye.z, yaw, pitch, true, CameraType.FIRST_PERSON, 60, p -> {
            ServerLevel level = p.server.getLevel(ORBIT);
            for (ShipEntity old : level.getEntitiesOfClass(ShipEntity.class, new AABB(SHIP, SHIP).inflate(64))) {
                old.discard();
            }
            ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(level);
            ship.moveTo(SHIP.x, SHIP.y, SHIP.z, 0F, 0F);
            com.pizzaparker07.spacebreaker.content.rocketry.ship.CraftSpec.apply(ship, design);
            level.addFreshEntity(ship);
        }, () -> {
            net.minecraft.client.Minecraft.getInstance().setScreen(null);
            firing = true;
            if (!listening) {
                listening = true;
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientTickEvent.Post e) -> burn());
            }
        });
    }

    /** Client side: every craft in view at full throttle (the server leaves the value alone while nobody flies them). */
    private static void burn() {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (!firing || level == null) {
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

    /** A station with a shipyard, far from the parked crafts; the berth runs east from the core's mouth. */
    private static final net.minecraft.core.BlockPos YARD = new net.minecraft.core.BlockPos(400, 150, 0);

    /**
     * The fighter built at the yard's console by {@link com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipBuild}
     * (creative: no bill), seen from {@code dx, dy, dz} off the berth's middle.
     */
    private static ShowcaseDriver.Shot built(String name, double dx, double dy, double dz) {
        return yard(name, dx, dy, dz, 300, true);
    }

    /**
     * The yard seen from {@code dx, dy, dz} off the berth's middle: the station, the shipyard, the fighter's design on
     * the console, and with {@code build} the fighter built (creative: no bill).
     */
    private static ShowcaseDriver.Shot yard(String name, double dx, double dy, double dz, int wait, boolean build) {
        net.minecraft.core.Direction east = net.minecraft.core.Direction.EAST;
        net.minecraft.core.BlockPos mouth = YARD.relative(east, 3).above(2);
        Vec3 berth = Vec3.atCenterOf(mouth).add(9, -1, 0);   // the craft docks nose-first at the port in the mouth
        Vec3 eye = berth.add(dx, dy, dz);
        Vec3 d = berth.subtract(eye).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.asin(-d.y));
        return new ShowcaseDriver.Shot(name, 6000, eye.x, eye.y, eye.z, yaw, pitch, true, CameraType.FIRST_PERSON, wait, p -> {
            ServerLevel level = p.server.getLevel(ORBIT);
            for (ShipEntity old : level.getEntitiesOfClass(ShipEntity.class, new AABB(Vec3.atCenterOf(YARD), Vec3.atCenterOf(YARD)).inflate(80))) {
                old.discard();
            }
            com.pizzaparker07.spacebreaker.content.rocketry.station.StationModule.buildCore(level, YARD, east, "PizzaParker07");
            com.pizzaparker07.spacebreaker.content.rocketry.station.StationModule.SHIPYARD.attach(level, mouth, "PizzaParker07");
            net.minecraft.core.BlockPos console = mouth.relative(east).below().relative(east.getClockWise(), -2);
            p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            if (level.getBlockEntity(console) instanceof com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipyardConsoleBlockEntity be) {
                be.setCraft(FIGHTER);   // the design saved in the garage: shown in the berth as a hologram
            }
            if (!build) {
                return;
            }
            var result = com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipBuild.build(p, console, FIGHTER);
            ShowcaseDriver.log("garage build: " + result);
            var yard = com.pizzaparker07.spacebreaker.content.rocketry.station.Berths.find(level, console).orElseThrow();
            for (ShipEntity ship : level.getEntitiesOfClass(ShipEntity.class, yard.bounds().inflate(4))) {
                ShowcaseDriver.log("garage build: craft at " + ship.position() + " yaw " + ship.getYRot() + ", port " + yard.portPos()
                        + " facing " + yard.portFacing() + ", berth " + yard.bounds());
            }
        }, () -> net.minecraft.client.Minecraft.getInstance().setScreen(null));
    }

    private static final CraftDesign FIGHTER = new CraftDesign(List.of("nose_fighter", "body_fighter", "engine_twin_box", "wings_delta", "rcs_quads",
            "sensor_dome", "legs_hydraulic", "hardpoints"), ShipPaint.DEFAULT);
    private static final CraftDesign EXPLORER = new CraftDesign(List.of("nose_sensor", "body_explorer", "engine_single_box", "wings_forward", "rcs_pods",
            "sensor_dish", "legs_skids"), ShipPaint.DEFAULT);
    private static final CraftDesign SHUTTLE = new CraftDesign(List.of("nose_capsule", "tank_cylinder", "engine_quad", "rcs_pods", "sensor_dish"),
            new ShipPaint(0, 2, 8, 4, 1, 0));
    private static final CraftDesign FREIGHTER = new CraftDesign(List.of("nose_command", "body_cargo", "body_cargo", "engine_quad_box", "rcs_quads",
            "sensor_mast", "legs_hydraulic"), ShipPaint.DEFAULT);
    private static final CraftDesign HYBRID = new CraftDesign(List.of("nose_fighter", "tank_sphere", "engine_quad_box", "rcs_quads"), ShipPaint.DEFAULT);

    /** The garage screen open on a design: a tab, a slot's list (null: the slots), a pointed-at preview, the camera. */
    private static ShowcaseDriver.Shot garage(String name, CraftDesign design, String tab, CraftDesign.GarageSlot slot, CraftDesign preview,
                                              float yaw, float pitch, float zoom) {
        // long enough to wait out the switch to Turkish (a resource reload) whichever shot comes first
        int wait = name.startsWith("garage_spin") ? 40 : 300;
        return new ShowcaseDriver.Shot(name, 6000, SHIP.x, SHIP.y + 40, SHIP.z, 0F, 0F, false, CameraType.FIRST_PERSON, wait, p -> {
            ServerLevel level = p.server.getLevel(ORBIT);
            for (ShipEntity old : level.getEntitiesOfClass(ShipEntity.class, new AABB(SHIP, SHIP).inflate(64))) {
                old.discard();
            }
        }, () -> {
            RocketryShowcaseClient.turkish();
            var mc = net.minecraft.client.Minecraft.getInstance();
            var screen = new com.pizzaparker07.spacebreaker.client.rocketry.GarageScreen(net.minecraft.core.BlockPos.ZERO, design);
            screen.show(tab, slot);
            screen.forcePreview(preview);
            screen.camera(yaw, pitch, zoom);
            mc.setScreen(screen);
            mc.getToasts().clear();
        });
    }
}
