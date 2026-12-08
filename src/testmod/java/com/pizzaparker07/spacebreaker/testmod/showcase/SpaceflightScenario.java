package com.pizzaparker07.spacebreaker.testmod.showcase;

import com.pizzaparker07.spacebreaker.client.spaceflight.SpaceflightClient;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceScene;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightModule;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightNet;
import com.pizzaparker07.spacebreaker.core.astro.AstroBody;
import com.pizzaparker07.spacebreaker.core.astro.StateVector;
import com.pizzaparker07.spacebreaker.core.astro.flight.LunarAutopilot;
import com.pizzaparker07.spacebreaker.core.astro.flight.ShipFlight;
import com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A whole flight from low Earth orbit to the Moon's surface in the spacecraft, frame by frame. The craft is flown only
 * through the pilot's controls (where the player looks, the forward and jump keys, the warp keys), by the flight
 * computer {@link LunarAutopilot} running on the client: departure burn, coast at high warp, correction near the Moon,
 * orbit insertion, a while in low lunar orbit, de-orbit, the hand-over to the surface and a slow powered descent.
 * Log lines "[showcase] spaceflight: …" record every phase change with the craft's state.
 */
final class SpaceflightScenario implements ShowcaseScenario {
    private static final int SHOTS = 135, STEP = 100;

    @Override
    public ResourceKey<Level> dimension() {
        return SpaceScene.EARTH_MOON;
    }

    @Override
    public void build(ServerLevel level) {
    }

    @Override
    public List<ShowcaseDriver.Shot> shots() {
        List<ShowcaseDriver.Shot> s = new ArrayList<>();
        s.add(new ShowcaseDriver.Shot("flight_00_board", 6000, 0.5, 400, 0.5, 0F, 0F, false, CameraType.THIRD_PERSON_BACK, 60,
                Pilot::board, Pilot::start));
        for (int i = 1; i <= SHOTS; i++) {
            CameraType cam = i % 5 == 0 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
            s.add(ShowcaseDriver.Shot.stay(String.format(Locale.ROOT, "flight_%03d", i), 6000, false, cam, STEP, p -> {
            }, null));
        }
        s.add(ShowcaseDriver.Shot.stay("flight_999_end", 6000, false, CameraType.THIRD_PERSON_BACK, 5, p -> ShowcaseDriver.burst = false,
                Pilot::stop));
        return s;
    }

    static final class Pilot {
        private static volatile LunarAutopilot autopilot;
        private static volatile AstroBody moon;
        private static boolean registered;
        private static boolean active;
        private static int warpWait;
        private static int expectedWarp = 1;
        private static boolean firing;
        private static LunarAutopilot.Phase lastPhase;
        private static int lastMode = -1;
        private static boolean landed;
        private static int ticks;

        /** Server: the craft on a low Earth orbit in the scene, the player at the controls, assist off. */
        static void board(ServerPlayer p) {
            ServerLevel scene = p.serverLevel();
            ShipFlight flight = SpaceScene.flight(scene).orElseThrow();
            double t = SpaceScene.time(scene);
            moon = flight.sys().require("spacebreaker:moon");
            autopilot = new LunarAutopilot(flight, moon, t + 3.5 * 86_400, t + 20, 1_800);
            StateVector park = autopilot.parkingOrbit(-30);
            ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(scene);
            ship.setSceneState(park);
            scene.addFreshEntity(ship);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            SuitScenario.dress(p, SuitScenario.fullSuit(false, false));
            p.teleportTo(scene, ship.getX(), ship.getY() + 3, ship.getZ(), p.getYRot(), p.getXRot());
            boolean seated = p.startRiding(ship, true);
            ship.handleControl(p, SpaceflightNet.ControlPayload.TOGGLE_ASSIST);
            ShowcaseDriver.burst = true;
            ShowcaseDriver.log(String.format(Locale.ROOT, "spaceflight: boarded %s, craft at %.0f %.0f %.0f, %.0f km up, Δv %.0f m/s",
                    seated, ship.getX(), ship.getY(), ship.getZ(), (park.position().length() - flight.central().radius()) / 1e3, ship.deltaV()));
        }

        static void start() {
            active = true;
            if (!registered) {
                registered = true;
                NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
            }
        }

        static void stop() {
            active = false;
            Minecraft mc = Minecraft.getInstance();
            mc.options.keyUp.setDown(false);
            mc.options.keyJump.setDown(false);
            ShowcaseDriver.log("spaceflight: client stopped after " + ticks + " ticks, landed " + landed);
        }

        private static void tick() {
            Minecraft mc = Minecraft.getInstance();
            if (!active || mc.player == null || !(mc.player.getVehicle() instanceof ShipEntity ship) || autopilot == null) {
                return;
            }
            ticks++;
            SpaceflightNet.StatePayload st = SpaceflightClient.lastState();
            if (st == null || st.entityId() != ship.getId()) {
                return;
            }
            if (st.mode() != lastMode) {
                ShowcaseDriver.log(String.format(Locale.ROOT, "spaceflight: tick %d: mode %d in %s at %.0f %.0f %.0f, Δv %.0f m/s",
                        ticks, st.mode(), mc.level.dimension().location(), ship.getX(), ship.getY(), ship.getZ(), st.dv()));
                lastMode = st.mode();
            }
            if (st.mode() == ShipEntity.SCENE) {
                camera(mc, autopilot.phase());
                scene(mc, ship, st);
            } else if (st.mode() == ShipEntity.SURFACE) {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                surface(mc, ship, st);
            }
        }

        private static void scene(Minecraft mc, ShipEntity ship, SpaceflightNet.StatePayload st) {
            StateVector rel = new StateVector(new com.pizzaparker07.spacebreaker.core.astro.Vec3(st.px(), st.py(), st.pz()),
                    new com.pizzaparker07.spacebreaker.core.astro.Vec3(st.vx(), st.vy(), st.vz()));
            LunarAutopilot.Command c = autopilot.update(rel, st.time());
            if (c.phase() != lastPhase) {
                ShowcaseDriver.log(String.format(Locale.ROOT, "spaceflight: tick %d: %s, %.0f km from Earth, %.0f m/s, Δv %.0f of %.0f m/s, warp ×%d",
                        ticks, c.phase(), rel.position().length() / 1e3, rel.velocity().length(), st.dv(), st.dvMax(), st.warp()));
                lastPhase = c.phase();
            }
            // one warp step at a time, and only once the last step shows in the state (a slow client sees old states)
            if (st.warp() == expectedWarp || --warpWait <= 0) {
                if (c.warp() != st.warp()) {
                    boolean up = c.warp() > st.warp();
                    PacketDistributor.sendToServer(new SpaceflightNet.ControlPayload(ship.getId(),
                            up ? SpaceflightNet.ControlPayload.WARP_UP : SpaceflightNet.ControlPayload.WARP_DOWN));
                    expectedWarp = up ? ShipRules.warpUp(st.warp()) : ShipRules.warpDown(st.warp());
                    warpWait = 40;
                } else {
                    expectedWarp = st.warp();
                }
            }
            boolean fire = c.thrust() != null && ShipRules.thrustAllowed(st.warp());
            mc.options.keyUp.setDown(fire);
            mc.options.keyJump.setDown(false);
            Vec3 look;
            if (c.thrust() != null) {
                look = SpaceScene.toWorld(c.thrust());
            } else {
                Vec3 here = ship.position();
                Vec3 toEarth = Vec3.ZERO.subtract(here).normalize();
                Vec3 moonAt = SpaceScene.toBlocks(moonRel(st.time()));
                Vec3 toMoon = moonAt.subtract(here).normalize();
                Vec3 prograde = SpaceScene.toWorld(rel.velocity()).normalize();
                look = switch (c.phase()) {
                    case PARKED -> prograde.scale(0.85).add(toEarth.scale(0.5)).normalize();
                    case DRIFT -> toEarth;
                    case LOW_ORBIT -> prograde.scale(0.8).add(toMoon.scale(0.6)).normalize();
                    default -> toMoon;
                };
            }
            aim(mc, look);
        }

        /** Outside views for the burns and orbits, the pilot's view (with the target marked) on the way in. */
        private static void camera(Minecraft mc, LunarAutopilot.Phase phase) {
            CameraType want = switch (phase) {
                case COAST_OUT, CORRECTION, APPROACH -> (ticks / 300) % 2 == 0 ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
                default -> CameraType.THIRD_PERSON_BACK;
            };
            if (mc.options.getCameraType() != want) {
                mc.options.setCameraType(want);
            }
        }

        /** After the hand-over: a slow powered descent, the jump key holding the fall to a few metres a second. */
        private static void surface(Minecraft mc, ShipEntity ship, SpaceflightNet.StatePayload st) {
            mc.options.keyUp.setDown(false);
            // the server's height above the ground and vertical speed (the client may not have the terrain yet)
            double h = st.altitude();
            double vy = st.vy();
            double want = -Math.max(1.5, Math.min(6, h * 0.08));
            // hysteresis: fire below the wanted descent rate, coast once 1 m/s slower than it (states arrive late)
            if (vy < want - 0.5) {
                firing = true;
            } else if (vy > want + 1) {
                firing = false;
            }
            mc.options.keyJump.setDown(firing && h > 0.3);
            aim(mc, Vec3.directionFromRotation(35F, mc.player.getYRot()));
            if (!landed && h < 1.5 && Math.abs(vy) < 0.3) {
                landed = true;
                mc.options.keyJump.setDown(false);
                ShowcaseDriver.log(String.format(Locale.ROOT, "spaceflight: tick %d: landed on %s at %.1f %.1f %.1f",
                        ticks, mc.level.dimension().location(), ship.getX(), ship.getY(), ship.getZ()));
            }
        }

        /** The Moon's position relative to Earth (for pointing the camera at it). */
        private static com.pizzaparker07.spacebreaker.core.astro.Vec3 moonRel(double t) {
            Minecraft mc = Minecraft.getInstance();
            return SpaceScene.flight(mc.level).map(f -> f.bodyState(f.sys().require("spacebreaker:moon"), t).position())
                    .orElse(com.pizzaparker07.spacebreaker.core.astro.Vec3.ZERO);
        }

        private static void aim(Minecraft mc, Vec3 dir) {
            if (dir.lengthSqr() < 1e-9) {
                return;
            }
            Vec3 d = dir.normalize();
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            float pitch = (float) Math.toDegrees(Math.asin(-d.y));
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.yRotO = yaw;
            mc.player.xRotO = pitch;
            mc.player.setYHeadRot(yaw);
        }
    }
}
