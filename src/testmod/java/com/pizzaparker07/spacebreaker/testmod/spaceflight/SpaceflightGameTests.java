package com.pizzaparker07.spacebreaker.testmod.spaceflight;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipPart;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightModule;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The spacecraft in a running world. The travel scene's flight itself (orbits, warp clock, assist, meeting the Moon,
 * station orbit) is tested without a server in ShipFlightTest, since the GameTest world has only the overworld.
 */
@GameTestHolder(Spacebreaker.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpaceflightGameTests {
    private static ShipEntity place(GameTestHelper helper, Vec3 relative) {
        ServerLevel level = helper.getLevel();
        Vec3 at = helper.absoluteVec(relative);
        ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(level);
        if (ship == null) {
            throw new AssertionError("spacecraft entity type missing");
        }
        ship.moveTo(at.x, at.y, at.z);
        level.addFreshEntity(ship);
        return ship;
    }

    /** On a world's surface the craft falls under its gravity and stays a surface craft. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void craftFallsOnASurface(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(1.5, 40, 1.5));
        helper.assertTrue(ShipEntity.modeFor(helper.getLevel()) == ShipEntity.SURFACE, "overworld is a surface");
        double y0 = ship.getY();
        helper.runAtTickTime(20, () -> {
            helper.assertTrue(ship.mode() == ShipEntity.SURFACE, "not a surface craft");
            helper.assertTrue(ship.getY() < y0 - 0.5, "did not fall (" + (y0 - ship.getY()) + " blocks)");
            ship.discard();
            helper.succeed();
        });
    }

    /**
     * Earth's climb to orbit (≈ 9.4 km/s) is more than the default craft carries: climbing past the top of the world it
     * is held at the ceiling, its tanks untouched.
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void craftCannotClimbOutOfEarth(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        double top = level.getMaxBuildHeight() + ShipEntity.TAKEOFF_HEIGHT;
        ShipEntity ship = place(helper, new Vec3(1.5, 0, 1.5));
        ship.moveTo(ship.getX(), top + 2, ship.getZ());
        ship.setDeltaMovement(0, 1, 0);
        double fuel = ship.propellant();
        ship.tick();
        helper.assertTrue(!ship.isRemoved() && ship.level() == level, "left the world");
        helper.assertTrue(ship.getY() <= top + 1e-6, "not held at the ceiling: " + ship.getY());
        helper.assertTrue(ship.getDeltaMovement().y <= 0, "still climbing");
        helper.assertTrue(ship.propellant() == fuel, "charged for a climb it did not make");
        ship.discard();
        helper.succeed();
    }

    /**
     * A long, slow descent must not hurt the crew: Minecraft counts every block a vehicle drops as fall distance and
     * would hand it to the riders on touchdown (found in the Moon-landing showcase, where it killed the pilot).
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void slowDescentDoesNotHurtTheCrew(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(1.5, 60, 1.5));
        var crew = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        crew.moveTo(ship.getX(), ship.getY() + 1, ship.getZ());
        helper.assertTrue(crew.startRiding(ship, true), "crew not seated");
        float health = crew.getHealth();
        helper.succeedWhen(() -> {
            helper.assertTrue(ship.onGround(), "still descending");
            helper.assertTrue(crew.getVehicle() == ship, "crew thrown out");
            helper.assertTrue(crew.getHealth() >= health, "crew hurt by a parachute descent: " + crew.getHealth());
            ship.discard();
        });
    }

    /** A craft held at a berth stays put (no fall, no turning) without input and lets go when the pilot fires. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void dockedCraftHoldsUntilThrust(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(1.5, 20, 1.5));
        var berth = new com.pizzaparker07.spacebreaker.content.rocketry.station.Berths.Berth(
                new net.minecraft.world.phys.AABB(ship.blockPosition()).inflate(4), ship.blockPosition().north(3),
                net.minecraft.core.Direction.SOUTH, java.util.UUID.randomUUID());
        com.pizzaparker07.spacebreaker.content.rocketry.station.Berths.dock(ship, berth);
        var pilot = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        pilot.moveTo(ship.getX(), ship.getY() + 1, ship.getZ());
        helper.assertTrue(pilot.startRiding(ship, true), "pilot not seated");
        double y0 = ship.getY();
        float yaw0 = ship.getYRot();
        pilot.setYRot(yaw0 + 90);
        helper.runAtTickTime(20, () -> {
            helper.assertTrue(ship.docked(), "let go without input");
            helper.assertTrue(Math.abs(ship.getY() - y0) < 1e-6, "fell while docked");
            helper.assertTrue(Math.abs(ship.getYRot() - yaw0) < 1e-3, "turned while docked");
            pilot.zza = 1;
        });
        helper.runAtTickTime(30, () -> {
            helper.assertTrue(!ship.docked(), "still docked after firing");
            ship.discard();
            helper.succeed();
        });
    }

    /** The shipyard's hooks: design data, hull size (clamped, sets the hitbox), nozzles, throttle and gear. */
    @GameTest(template = "empty")
    public static void shipyardHooksSetTheHull(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(1.5, 2, 1.5));
        net.minecraft.nbt.CompoundTag design = new net.minecraft.nbt.CompoundTag();
        design.putString("paint", "white_orange");
        ship.setDesignTag(design);
        helper.assertTrue("white_orange".equals(ship.designTag().getString("paint")), "design tag lost");
        ship.setHullSize(40, 7, 5);
        helper.assertTrue(ship.hullLength() == ShipEntity.MAX_LENGTH, "length not clamped: " + ship.hullLength());
        helper.assertTrue(Math.abs(ship.getBbWidth() - 7) < 1e-4 && Math.abs(ship.getBbHeight() - 5) < 1e-4,
                "hitbox not resized: " + ship.getBbWidth() + " x " + ship.getBbHeight());
        ship.setNozzles(java.util.List.of(new ShipEntity.Nozzle(new Vec3(-1, 2, -10)),
                new ShipEntity.Nozzle(new Vec3(1, 2, -10), new Vec3(0, -1, 0), 1.5F)));
        helper.assertTrue(ship.nozzles().size() == 2 && ship.nozzles().get(1).pos().x == 1 && ship.nozzles().get(1).dir().y == -1
                && ship.nozzles().get(1).scale() == 1.5F, "nozzles lost");
        helper.assertTrue(ship.seats().size() == 2, "standard seats");
        ship.setSeats(java.util.List.of(new Vec3(0, 1, 5), new Vec3(1, 1, 5), new Vec3(-1, 1, 5)));
        helper.assertTrue(ship.seats().size() == 3 && ship.seats().get(0).z == 5, "seats lost");
        helper.assertTrue(ship.throttle() == 0F, "throttle without a pilot");
        helper.assertTrue(ship.gearDown(), "gear up near the ground");
        // saved and loaded
        net.minecraft.nbt.CompoundTag saved = new net.minecraft.nbt.CompoundTag();
        ship.saveWithoutId(saved);
        ShipEntity copy = SpaceflightModule.SPACECRAFT.get().create(helper.getLevel());
        copy.load(saved);
        helper.assertTrue(copy.hullWidth() == 7 && copy.nozzles().size() == 2 && "white_orange".equals(copy.designTag().getString("paint")),
                "hull not saved");
        ship.discard();
        helper.succeed();
    }

    /**
     * A craft parked in a trench walled on both sides: the crew steps out at an open end of the trench, on its floor,
     * never into a wall or onto the roof.
     */
    @GameTest(template = "rover_strip", timeoutTicks = 60)
    public static void crewStepsOutOfATrench(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var floor = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        // inside the 10 x 34 template: floor at y=0, walls 6 high either side of a 5-wide trench (x 3..7)
        for (int x = 0; x <= 9; x++) {
            for (int z = 0; z <= 33; z++) {
                helper.setBlock(x, 0, z, floor);
                for (int y = 1; y <= 6; y++) {
                    helper.setBlock(x, y, z, x < 3 || x > 7 ? floor : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
                }
            }
        }
        ShipEntity ship = place(helper, new Vec3(5.5, 1, 17.5));
        ship.setYRot(0);
        var crew = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        crew.moveTo(ship.getX(), ship.getY() + 1, ship.getZ());
        helper.assertTrue(crew.startRiding(ship, true), "crew not seated");
        helper.runAtTickTime(5, () -> {
            Vec3 out = ship.getDismountLocationForPassenger(crew);
            Vec3 rel = out.subtract(helper.absoluteVec(Vec3.ZERO));
            helper.assertTrue(rel.x > 3 && rel.x < 8, "stepped into a wall: " + rel);
            helper.assertTrue(Math.abs(rel.y - 1) < 0.01, "not on the trench floor: y " + rel.y);
            helper.assertTrue(Math.abs(out.z - ship.getZ()) > ship.getBbWidth() / 2, "still under the hull: z " + rel.z);
            helper.assertTrue(level.noCollision(crew, crew.getBoundingBox().move(out.subtract(crew.position()))), "inside a block");
            ship.discard();
            helper.succeed();
        });
    }

    /** The pilot's state reaches the client whole, the station-pocket flag included (it drives the HUD hint). */
    @GameTest(template = "empty")
    public static void pilotStateCarriesThePocketFlag(GameTestHelper helper) {
        var sent = new com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightNet.StatePayload(7, ShipEntity.SCENE, 1, 2, 3, 4, 5, 6,
                1e8, 5000F, 8800F, true, 100, 7600F, 400e3F, "spacebreaker:earth", true, true, 12, true,
                0.25F, 0.75F, true, ShipEntity.TARGET_PORT, 0.6F, 0F, 0.8F, 1234F, -5F, 640F);
        var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightNet.StatePayload.STREAM_CODEC.encode(buf, sent);
        var got = com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightNet.StatePayload.STREAM_CODEC.decode(buf);
        helper.assertTrue(got.equals(sent), "state changed on the way: " + got);
        helper.assertTrue(got.pocketReady() && got.landingAssist() && got.emergencyTicks() == 12 && got.pocketEdge(), "flags lost");
        helper.assertTrue(got.fuel() == 0.25F && got.throttle() == 0.75F && got.gear(), "cockpit gauges lost");
        helper.assertTrue(got.targetKind() == ShipEntity.TARGET_PORT && got.targetDistance() == 1234F && got.targetClosing() == -5F
                && got.targetDz() == 0.8F && got.engineTemp() == 640F, "target or engine temperature lost");
        helper.succeed();
    }

    /**
     * A 29-block hull 5 wide: segments cover its length, and pushed slowly nose-first at a wall, the nose stops at the
     * wall instead of passing through it (the craft's own box alone would let 12 blocks of nose through).
     */
    @GameTest(template = "rover_strip", timeoutTicks = 200)
    public static void longHullNoseStopsAtAWall(GameTestHelper helper) {
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        for (int x = 0; x <= 9; x++) {
            for (int z = 0; z <= 33; z++) {
                helper.setBlock(x, 0, z, stone);
            }
            for (int y = 1; y <= 6; y++) {
                helper.setBlock(x, y, 33, stone);
            }
        }
        ShipEntity ship = place(helper, new Vec3(5.0, 1, 16.0));
        ship.setYRot(0);
        ship.setHullSize(29, 5, 4);
        helper.assertTrue(ship.activeParts().size() == 2 * ShipEntity.SEGMENTS_PER_END, "no segments for a long hull");
        var pilot = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        pilot.moveTo(ship.getX(), ship.getY() + 1, ship.getZ());
        helper.assertTrue(pilot.startRiding(ship, true), "pilot not seated");
        pilot.setYRot(0);
        pilot.setXRot(0);
        double wall = helper.absoluteVec(new Vec3(0, 0, 33)).z;
        helper.onEachTick(() -> pilot.zza = 1);
        helper.runAtTickTime(150, () -> {
            double nose = ship.getZ() + ship.hullLength() / 2;
            helper.assertTrue(ship.getZ() > helper.absoluteVec(new Vec3(0, 0, 16.5)).z, "did not move forward at all");
            helper.assertTrue(nose <= wall + 0.05, "nose went through the wall: " + (nose - wall) + " blocks");
            for (ShipPart p : ship.activeParts()) {
                helper.assertTrue(helper.getLevel().noCollision(p, p.getBoundingBox().deflate(0.01)), "a segment is inside a block");
            }
            ship.discard();
            helper.succeed();
        });
    }

    /** A short hull (the standard one) has no segments: it collides exactly as before. */
    @GameTest(template = "empty")
    public static void shortHullHasNoSegments(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(1.5, 2, 1.5));
        ship.tick();
        helper.assertTrue(ship.activeParts().isEmpty(), "segments on the standard hull");
        ship.setHullSize(5, 6, 3);
        ship.tick();
        helper.assertTrue(ship.activeParts().isEmpty(), "segments on a hull wider than long");
        ship.discard();
        helper.succeed();
    }

    /**
     * Landing assist on (the default), a pilot aboard who leaves the controls alone: a craft coming down under parachutes over Earth's ground touches
     * down slower than a bare parachute fall, with fuel spent. (A full craft cannot hover on Earth, 3.2 m/s² against
     * 9.8, so the assist slows the chute fall rather than stopping it; on the Moon it holds 3 m/s, LandingAssistTest.)
     */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void landingAssistSetsTheCraftDownGently(GameTestHelper helper) {
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        for (int x = 0; x <= 7; x++) {
            for (int z = 0; z <= 7; z++) {
                helper.setBlock(x, 0, z, stone);
            }
        }
        // inside the 8-block test space: arriving under parachutes, 8 m/s, a few blocks up, a pilot aboard who
        // leaves the controls alone (the assist only flies for a pilot)
        ShipEntity ship = place(helper, new Vec3(4, 6, 4));
        ship.setDeltaMovement(0, -ShipEntity.CHUTE_SPEED, 0);
        var pilot = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        pilot.moveTo(ship.getX(), ship.getY() + 1, ship.getZ());
        helper.assertTrue(pilot.startRiding(ship, true), "pilot not seated");
        double fuel = ship.propellant();
        double[] worst = {0, ship.getY()};
        helper.onEachTick(() -> {
            // fall speed from the position, tick to tick, over the last 4 blocks
            double h = ship.getY() - helper.absoluteVec(new Vec3(0, 1, 0)).y;
            double speed = (worst[1] - ship.getY()) * 20;
            worst[1] = ship.getY();

            if (h < 4 && speed > 0) {
                worst[0] = Math.max(worst[0], speed);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(ship.onGround(), "still coming down");
            helper.assertTrue(worst[0] > 0.5, "never measured the fall");
            helper.assertTrue(worst[0] < 6.5 && worst[0] < ShipEntity.SAFE_TOUCHDOWN, "came in at " + worst[0] + " m/s");
            helper.assertTrue(ship.propellant() < fuel, "the assist spent nothing");
            ship.discard();
        });
    }

    /** With empty tanks the assist gives up: the craft falls at the bare parachute speed (no make-believe safety). */
    @GameTest(template = "empty", timeoutTicks = 500)
    public static void landingAssistNeedsFuel(GameTestHelper helper) {
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        for (int x = 0; x <= 7; x++) {
            for (int z = 0; z <= 7; z++) {
                helper.setBlock(x, 0, z, stone);
            }
        }
        // inside the 8-block test space: arriving under parachutes, 8 m/s, a few blocks up
        ShipEntity ship = place(helper, new Vec3(4, 6, 4));
        ship.setDeltaMovement(0, -ShipEntity.CHUTE_SPEED, 0);
        ship.setPropellant(0);
        double[] worst = {0, ship.getY()};
        helper.onEachTick(() -> {
            // fall speed from the position, tick to tick, over the last 4 blocks
            double h = ship.getY() - helper.absoluteVec(new Vec3(0, 1, 0)).y;
            double speed = (worst[1] - ship.getY()) * 20;
            worst[1] = ship.getY();
            if (h < 4 && speed > 0) {
                worst[0] = Math.max(worst[0], speed);
            }
            helper.assertTrue(!ship.landingAssistActive(), "assist claimed with empty tanks");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(ship.onGround(), "still coming down");
            helper.assertTrue(worst[0] > 7, "slowed without fuel: " + worst[0] + " m/s");
            helper.assertTrue(ship.propellant() == 0, "fuel appeared");
            ship.discard();
        });
    }

    /**
     * The way out: a craft with empty tanks, crew aboard, sent home by the emergency return. In the GameTest world
     * there is no orbit pocket, so this is the fallback path: the crew is out of the craft at the world spawn and can
     * move freely, the craft waits on the ground beside it, and nothing was refuelled.
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void emergencyReturnFreesTheCrew(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ShipEntity ship = place(helper, new Vec3(4, 2, 4));
        ship.setPropellant(0);
        var crew = helper.makeMockServerPlayerInLevel();
        crew.moveTo(ship.getX(), ship.getY() + 1, ship.getZ());
        helper.assertTrue(crew.startRiding(ship, true), "crew not seated");
        ship.emergencyReturn(level);
        helper.runAtTickTime(5, () -> {
            helper.assertTrue(crew.getVehicle() == null, "crew still shut in the craft");
            var spawn = level.getSharedSpawnPos();
            helper.assertTrue(Math.abs(crew.getX() - spawn.getX()) < 2 && Math.abs(crew.getZ() - spawn.getZ()) < 2,
                    "crew not at the spawn: " + crew.position() + " vs " + spawn);
            // the craft is moved by the spawn; its chunk may not be loaded in the test world, then it is stored there
            ShipEntity craft = ship;
            helper.assertTrue(craft.isAlive() || craft.getRemovalReason() == net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK,
                    "the craft was lost: " + craft.getRemovalReason());
            helper.assertTrue(Math.hypot(craft.getX() - spawn.getX(), craft.getZ() - spawn.getZ()) < 16,
                    "the craft was not parked by the spawn: " + craft.position() + " vs " + spawn);
            helper.assertTrue(craft.propellant() == 0, "refuelled for free");
            helper.assertTrue(craft.mode() == ShipEntity.SURFACE, "not parked on the surface");
            helper.assertTrue(craft.mayDismount(crew), "would still keep the crew in");
            if (craft.isAlive()) {
                craft.discard();
            }
            helper.succeed();
        });
    }

    /** A craft with nobody aboard never burns on its own: parked on the ground, or hanging in the air above it. */
    @GameTest(template = "empty", timeoutTicks = 260)
    public static void unpilotedCraftNeverBurns(GameTestHelper helper) {
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        for (int x = 0; x <= 7; x++) {
            for (int z = 0; z <= 7; z++) {
                helper.setBlock(x, 0, z, stone);
            }
        }
        ShipEntity parked = place(helper, new Vec3(4, 1, 4));
        ShipEntity falling = place(helper, new Vec3(4, 6, 4));
        falling.setDeltaMovement(0, -ShipEntity.CHUTE_SPEED, 0);
        double a = parked.propellant(), b = falling.propellant();
        helper.runAtTickTime(200, () -> {
            helper.assertTrue(parked.propellant() == a, "a parked craft burned " + (a - parked.propellant()) + " kg");
            helper.assertTrue(falling.propellant() == b, "an empty falling craft burned " + (b - falling.propellant()) + " kg");
            helper.assertTrue(parked.throttle() == 0 && falling.throttle() == 0, "engine shown burning");
            parked.discard();
            falling.discard();
            helper.succeed();
        });
    }

    /**
     * The pocket's soft wall: a craft coasting outward past the wall at full RCS speed is turned back before the
     * exit and never leaves the pocket on its own (stepped exactly as the pocket steps it).
     */
    @GameTest(template = "empty")
    public static void pocketWallTurnsACraftBack(GameTestHelper helper) {
        double x = ShipEntity.POCKET_EDGE, z = 0;
        Vec3 v = new Vec3(1.0, 0, 0.2);   // 20 m/s outward, a little sideways
        double furthest = 0;
        for (int i = 0; i < 2000; i++) {
            v = ShipEntity.pocketWall(x, z, v);
            x += v.x;
            z += v.z;
            furthest = Math.max(furthest, Math.hypot(x, z));
        }
        helper.assertTrue(furthest < ShipEntity.POCKET_EXIT, "drifted out of the pocket: " + furthest);
        helper.assertTrue(Math.hypot(x, z) < ShipEntity.POCKET_WALL + 1, "not eased back in: " + Math.hypot(x, z));
        // inside the wall nothing changes
        Vec3 calm = new Vec3(0.3, 0, -0.1);
        helper.assertTrue(ShipEntity.pocketWall(50, 50, calm).equals(calm), "the wall reached in");
        helper.succeed();
    }

    /** The hull swings round to the pilot's view over a few ticks, and the crew's eyes turn with the cockpit. */
    @GameTest(template = "empty")
    public static void hullFollowsTheViewAndCarriesTheEyes(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(4, 2, 4));
        ship.setNoGravity(true);
        net.minecraft.server.level.ServerPlayer pilot = helper.makeMockServerPlayerInLevel();
        pilot.startRiding(ship, true);
        ship.setYRot(0);
        ship.setXRot(0);
        pilot.setYRot(90);
        pilot.setXRot(30);
        ship.tick();
        helper.assertTrue(Math.abs(ship.getYRot() - 90 * ShipEntity.HULL_FOLLOW) < 1e-3, "yaw step: " + ship.getYRot());
        helper.assertTrue(Math.abs(ship.getXRot() - 30 * ShipEntity.HULL_FOLLOW) < 1e-3, "pitch step: " + ship.getXRot());
        for (int i = 0; i < 30; i++) {
            ship.tick();
        }
        helper.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(ship.getYRot() - 90)) < 0.1, "never caught up: " + ship.getYRot());
        // the eyes sit where the seat puts them, turned with the hull
        ship.positionRider(pilot);
        Vec3 eye = pilot.getEyePosition();
        Vec3 want = ship.position().add(ShipEntity.turn(ship.eyeOf(pilot), ship.getYRot(), ship.hullPitch(1), ship.pitchPivot()));
        helper.assertTrue(eye.distanceTo(want) < 0.05, "eye at " + eye + ", seat says " + want);
        // pitch: nose down 90 degrees takes a point ahead of the pivot straight down, and one above it forward
        Vec3 ahead = ShipEntity.turn(new Vec3(0, 1.5, 2), 0, 90, 1.5);
        Vec3 above = ShipEntity.turn(new Vec3(0, 2.5, 0), 0, 90, 1.5);
        helper.assertTrue(ahead.distanceTo(new Vec3(0, -0.5, 0)) < 1e-6, "pitched nose at " + ahead);
        helper.assertTrue(above.distanceTo(new Vec3(0, 1.5, 1)) < 1e-6, "pitched roof at " + above);
        pilot.stopRiding();
        ship.discard();
        helper.succeed();
    }

    /**
     * The emergency hold is what the pilot's client reports each tick, not the server's sneak flag (which riding
     * resets): held while reported, let go a few ticks after the reports stop.
     */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void emergencyHoldFollowsTheClientsReports(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(4, 2, 4));
        var crew = helper.makeMockServerPlayerInLevel();
        crew.moveTo(ship.getX(), ship.getY() + 1, ship.getZ());
        helper.assertTrue(crew.startRiding(ship, true), "crew not seated");
        helper.assertFalse(ship.emergencyHeld(), "held before anything was pressed");
        ship.holdEmergency();
        helper.assertTrue(ship.emergencyHeld(), "a report did not count as held");
        helper.runAfterDelay(10, () -> {
            helper.assertFalse(ship.emergencyHeld(), "still held long after the reports stopped");
            crew.stopRiding();
            ship.discard();
            helper.succeed();
        });
    }

    /** After an emergency return the crew stays seated for a moment, then may step out again. */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void crewStaysSeatedRightAfterTheEmergencyReturn(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(4, 2, 4));
        var crew = helper.makeMockServerPlayerInLevel();
        crew.moveTo(ship.getX(), ship.getY() + 1, ship.getZ());
        helper.assertTrue(crew.startRiding(ship, true), "crew not seated");
        helper.assertTrue(ship.mayDismount(crew), "could not step out before");
        ship.holdCrew(ShipEntity.EMERGENCY_SETTLE);
        helper.assertFalse(ship.mayDismount(crew), "tipped out right after the return");
        helper.runAfterDelay(ShipEntity.EMERGENCY_SETTLE + 2, () -> {
            helper.assertTrue(ship.mayDismount(crew), "still kept in after the settle time");
            crew.stopRiding();
            ship.discard();
            helper.succeed();
        });
    }

    /** The pocket's arrival point is well inside the pocket: arriving does not put the craft at its edge. */
    @GameTest(template = "empty")
    public static void pocketArrivalIsInsideThePocket(GameTestHelper helper) {
        Vec3 at = ShipEntity.POCKET_ARRIVAL;
        double r = Math.hypot(at.x, at.z);
        helper.assertTrue(r < ShipEntity.POCKET_EDGE - 50, "arrival " + r + " blocks out, edge at " + ShipEntity.POCKET_EDGE);
        helper.succeed();
    }

    /** The nearest docking port is the pocket's navigation target, with how fast the craft closes on it. */
    @GameTest(template = "empty")
    public static void nearestPortIsTheTarget(GameTestHelper helper) {
        var near = new com.pizzaparker07.spacebreaker.content.rocketry.station.DockingPorts.Port(new net.minecraft.core.BlockPos(10, 0, 0),
                net.minecraft.core.Direction.NORTH, "");
        var far = new com.pizzaparker07.spacebreaker.content.rocketry.station.DockingPorts.Port(new net.minecraft.core.BlockPos(-50, 0, 0),
                net.minecraft.core.Direction.NORTH, "");
        var t = ShipEntity.portTarget(List.of(far, near), new Vec3(0.5, 0.5, 0.5), new Vec3(3, 4, 0));
        helper.assertTrue(t.kind() == ShipEntity.TARGET_PORT, "no target");
        helper.assertTrue(Math.abs(t.distance() - 10) < 1e-9, "distance " + t.distance());
        helper.assertTrue(Math.abs(t.closing() - 3) < 1e-9, "closing " + t.closing());
        helper.assertTrue(t.direction().distanceTo(new Vec3(1, 0, 0)) < 1e-9, "direction " + t.direction());
        helper.assertTrue(ShipEntity.portTarget(List.of(), Vec3.ZERO, Vec3.ZERO).kind() == ShipEntity.TARGET_NONE, "a target without ports");
        helper.succeed();
    }

    /** The engine temperature is kept with the craft, and an idle craft cools towards 20 °C. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void engineTemperatureIsKeptAndCools(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(4, 2, 4));
        ship.setNoGravity(true);
        helper.assertTrue(ship.engineTemperature() == com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules.ENGINE_IDLE_C, "not idle at first");
        ship.setEngineTemperature(500);
        net.minecraft.nbt.CompoundTag saved = new net.minecraft.nbt.CompoundTag();
        ship.saveWithoutId(saved);
        ShipEntity copy = SpaceflightModule.SPACECRAFT.get().create(helper.getLevel());
        copy.load(saved);
        helper.assertTrue(copy.engineTemperature() == 500, "temperature not saved: " + copy.engineTemperature());
        helper.runAfterDelay(20, () -> {
            double t = ship.engineTemperature();
            helper.assertTrue(t < 500 && t > 400, "an idle engine did not cool slowly: " + t);
            ship.discard();
            helper.succeed();
        });
    }

    /** While the pilot holds free look the hull keeps its heading; once the reports stop it follows the view again. */
    @GameTest(template = "empty", timeoutTicks = 60)
    public static void freeLookHoldsTheHull(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(4, 2, 4));
        ship.setNoGravity(true);
        var pilot = helper.makeMockServerPlayerInLevel();
        pilot.startRiding(ship, true);
        ship.setYRot(0);
        pilot.setYRot(90);
        ship.holdFreeLook();
        ship.tick();
        helper.assertTrue(Math.abs(ship.getYRot()) < 1e-6, "the hull turned during free look: " + ship.getYRot());
        helper.assertTrue(ship.noseDirection().distanceTo(new Vec3(0, 0, 1)) < 1e-6, "nose " + ship.noseDirection());
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(ship.getYRot() > 45, "the hull did not follow the view again: " + ship.getYRot());
            pilot.stopRiding();
            ship.discard();
            helper.succeed();
        });
    }

    /** The fuel gauge reads the tanks' share left, 0 to 1. */
    @GameTest(template = "empty")
    public static void fuelGaugeReadsTheTanks(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(4, 2, 4));
        helper.assertTrue(Math.abs(ship.fuelFraction() - 1) < 1e-9, "full tanks read " + ship.fuelFraction());
        ship.setPropellant(ship.propellantCapacity() / 4);
        helper.assertTrue(Math.abs(ship.fuelFraction() - 0.25) < 1e-9, "a quarter reads " + ship.fuelFraction());
        ship.setPropellant(0);
        helper.assertTrue(ship.fuelFraction() == 0, "empty reads " + ship.fuelFraction());
        ship.discard();
        helper.succeed();
    }

    /** In a station pocket even a heavy, low-thrust design moves briskly on its thrusters; a design can set its own. */
    @GameTest(template = "empty")
    public static void pocketThrustersAreBriskEvenOnLowThrustDesigns(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(4, 2, 4));
        // an explorer-like design: 1 m/s² from its main engine, 0.1 m/s² from 10 % of it
        ship.setSpec(20_000, 10_000, 30_000, 900);
        helper.assertTrue(ship.rcsAcceleration() >= ShipEntity.RCS_MIN_ACCEL - 1e-9, "sluggish: " + ship.rcsAcceleration() + " m/s²");
        // the default craft keeps its 10 % share when that is brisker
        ShipEntity standard = place(helper, new Vec3(4, 2, 4));
        helper.assertTrue(Math.abs(standard.rcsThrust() - Math.max(0.1 * ShipEntity.DEFAULT_THRUST,
                ShipEntity.RCS_MIN_ACCEL * standard.mass())) < 1e-6, "default thrusters changed");
        ship.setRcs(50_000, 250);
        helper.assertTrue(ship.rcsThrust() == 50_000, "a design's thrusters ignored");
        net.minecraft.nbt.CompoundTag saved = new net.minecraft.nbt.CompoundTag();
        ship.saveWithoutId(saved);
        ShipEntity copy = SpaceflightModule.SPACECRAFT.get().create(helper.getLevel());
        copy.load(saved);
        helper.assertTrue(copy.rcsThrust() == 50_000, "thrusters not saved");
        ship.discard();
        standard.discard();
        helper.succeed();
    }

    /** Fuel warnings at 50, 25 and 10 %, once each, given again after refuelling; and the controls hint only once. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void fuelWarningsAndTheFirstBoardingHint(GameTestHelper helper) {
        ShipEntity ship = place(helper, new Vec3(4, 2, 4));
        var pilot = helper.makeMockServerPlayerInLevel();
        pilot.moveTo(ship.getX(), ship.getY() + 1, ship.getZ());
        helper.assertTrue(pilot.startRiding(ship, true), "pilot not seated");
        helper.assertTrue(pilot.getPersistentData().getBoolean(ShipEntity.HINT_SHOWN), "no controls hint on first boarding");
        double full = ship.propellantCapacity();
        ship.setPropellant(full * 0.6);
        ship.tick();
        helper.assertTrue(ship.fuelWarned() == 1, "warned at 60 %");
        ship.setPropellant(full * 0.45);
        ship.tick();
        helper.assertTrue(ship.fuelWarned() == 0.5, "no 50 % warning");
        ship.setPropellant(full * 0.05);
        ship.tick();
        helper.assertTrue(ship.fuelWarned() == 0.1, "skipped down to the lowest warning: " + ship.fuelWarned());
        ship.setPropellant(full);
        ship.tick();
        helper.assertTrue(ship.fuelWarned() == 1, "refuelling did not re-arm the warnings: " + ship.fuelWarned());
        helper.assertTrue(ship.returnDeltaV(helper.getLevel()) >= 0, "return estimate");
        ship.discard();
        helper.succeed();
    }
}
