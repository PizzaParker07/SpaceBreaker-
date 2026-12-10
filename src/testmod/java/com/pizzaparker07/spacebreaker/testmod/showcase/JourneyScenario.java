package com.pizzaparker07.spacebreaker.testmod.showcase;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.client.spaceflight.SpaceflightClient;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceScene;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightModule;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightNet;
import com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A player's journey as a newcomer would fly it, to find where they get stuck: aboard in the station pocket, out to
 * the pocket's edge, into the scene, then "look at the Moon and hold forward" with the warp keys as a player would
 * use them, and finally the emergency return. No flight computer. Log lines "[showcase] journey: …" give every
 * stage, the distance to the Moon, the fuel and the server's slowest tick in each stretch (freezes).
 */
final class JourneyScenario implements ShowcaseScenario {
    private static final ResourceKey<Level> ORBIT = ResourceKey.create(Registries.DIMENSION, Spacebreaker.id("earth_orbit"));
    private static final int SHOTS = 80, STEP = 100;

    @Override
    public ResourceKey<Level> dimension() {
        return ORBIT;
    }

    @Override
    public void build(ServerLevel level) {
    }

    @Override
    public List<ShowcaseDriver.Shot> shots() {
        List<ShowcaseDriver.Shot> s = new ArrayList<>();
        Vec3 at = ShipEntity.POCKET_ARRIVAL;
        s.add(new ShowcaseDriver.Shot("journey_00_board", 6000, at.x, at.y + 3, at.z, 0F, 0F, false, CameraType.THIRD_PERSON_BACK, 60,
                Player::board, Player::start));
        for (int i = 1; i <= SHOTS; i++) {
            s.add(ShowcaseDriver.Shot.stay(String.format(Locale.ROOT, "journey_%03d", i), 6000, false, CameraType.THIRD_PERSON_BACK, STEP,
                    p -> {
                    }, null));
        }
        s.add(ShowcaseDriver.Shot.stay("journey_999_end", 6000, false, CameraType.THIRD_PERSON_BACK, 5, p -> ShowcaseDriver.burst = false,
                Player::stop));
        return s;
    }

    enum Stage { TO_EDGE, LEAVE_POCKET, BURN_AT_MOON, COAST, EMERGENCY, DONE }

    static final class Player {
        private static boolean registered;
        private static boolean active;
        private static Stage stage = Stage.TO_EDGE;
        private static int ticks, stageAt, lastMode = -1, warpWait;
        private static double closest = Double.MAX_VALUE;
        private static long tickStart;
        private static volatile long worstTick, ticksOver50;

        /** Server: a fresh craft at the pocket's arrival point, the player aboard as after boarding at the station. */
        static void board(ServerPlayer p) {
            ServerLevel pocket = p.serverLevel();
            ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(pocket);
            Vec3 at = ShipEntity.POCKET_ARRIVAL;
            ship.moveTo(at.x, at.y, at.z, 0F, 0F);
            pocket.addFreshEntity(ship);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().clearContent();
            SuitScenario.dress(p, SuitScenario.fullSuit(false, false));
            p.teleportTo(pocket, at.x, at.y + 3, at.z, 0F, 0F);
            boolean seated = p.startRiding(ship, true);
            ShowcaseDriver.burst = true;
            ShowcaseDriver.log(String.format(Locale.ROOT, "journey: boarded %s in %s, Δv %.0f m/s", seated, pocket.dimension().location(), ship.deltaV()));
        }

        static void start() {
            active = true;
            if (!registered) {
                registered = true;
                NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
                NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, e -> tickStart = System.nanoTime());
                NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                    long ms = (System.nanoTime() - tickStart) / 1_000_000;
                    worstTick = Math.max(worstTick, ms);
                    if (ms > 50) {
                        ticksOver50++;
                    }
                });
            }
        }

        static void stop() {
            active = false;
            Minecraft mc = Minecraft.getInstance();
            mc.options.keyUp.setDown(false);
            mc.options.keyShift.setDown(false);
            ShowcaseDriver.log(String.format(Locale.ROOT, "journey: stopped at %s after %d ticks; closest to the Moon %.0f km; server ticks over 50 ms: %d",
                    stage, ticks, closest / 1e3, ticksOver50));
        }

        private static void to(Stage next, String why) {
            ShowcaseDriver.log(String.format(Locale.ROOT, "journey: tick %d: %s -> %s after %.1f s (%s)", ticks, stage, next,
                    (ticks - stageAt) / 20.0, why));
            stage = next;
            stageAt = ticks;
        }

        private static void tick() {
            Minecraft mc = Minecraft.getInstance();
            if (!active || mc.player == null) {
                return;
            }
            ticks++;
            if (ticks % 100 == 0) {
                ShipEntity ship = mc.player.getVehicle() instanceof ShipEntity s ? s : null;
                SpaceflightNet.StatePayload st = SpaceflightClient.lastState();
                ShowcaseDriver.log(String.format(Locale.ROOT,
                        "journey: tick %d %s: %s aboard %s, speed %.0f m/s, fuel %.0f %%, warp ×%d, Moon %.0f km, slowest server tick %d ms, fps %d",
                        ticks, stage, mc.level.dimension().location().getPath(), ship != null, st == null ? 0 : st.speed(),
                        st == null ? 0 : st.fuel() * 100, st == null ? 0 : st.warp(), moonDistance(st) / 1e3, worstTick, mc.getFps()));
                var cp = SpaceflightClient.cockpit();
                var att = SpaceflightClient.attitude();
                if (cp != null) {
                    ShowcaseDriver.log(String.format(Locale.ROOT,
                            "journey: tick %d cockpit: target %d at %.0f m closing %.1f m/s dir %.2f %.2f %.2f, engine %.0f °C, heading %.0f° pitch %.0f°",
                            ticks, cp.targetKind(), cp.targetDistance(), cp.targetClosing(), cp.targetDirection().x, cp.targetDirection().y,
                            cp.targetDirection().z, cp.engineTemp(), att == null ? Double.NaN : att.heading(), att == null ? Double.NaN : att.pitch()));
                }
                worstTick = 0;
            }
            if (!(mc.player.getVehicle() instanceof ShipEntity ship)) {
                if (stage != Stage.DONE && lastMode >= 0) {
                    mc.options.keyUp.setDown(false);
                    mc.options.keyShift.setDown(false);
                    to(Stage.DONE, "no longer aboard");
                }
                return;
            }
            SpaceflightNet.StatePayload st = SpaceflightClient.lastState();
            if (st == null || st.entityId() != ship.getId()) {
                return;
            }
            if (st.mode() != lastMode) {
                ShowcaseDriver.log(String.format(Locale.ROOT, "journey: tick %d: mode %d in %s", ticks, st.mode(), mc.level.dimension().location()));
                lastMode = st.mode();
            }
            int in = ticks - stageAt;
            switch (stage) {
                case TO_EDGE -> {
                    // fly straight out, as a player looking for the way out would
                    aim(mc, new Vec3(1, 0, 0));
                    mc.options.keyUp.setDown(true);
                    if (st.pocketEdge()) {
                        mc.options.keyUp.setDown(false);
                        to(Stage.LEAVE_POCKET, "the HUD says: edge of the station's orbit");
                    } else if (in > 1200) {
                        to(Stage.LEAVE_POCKET, "STUCK: no edge after 60 s");
                    }
                }
                case LEAVE_POCKET -> {
                    if (in == 1) {
                        PacketDistributor.sendToServer(new SpaceflightNet.ControlPayload(ship.getId(), SpaceflightNet.ControlPayload.POCKET));
                    }
                    if (st.mode() == ShipEntity.SCENE) {
                        to(Stage.BURN_AT_MOON, "in the scene");
                    } else if (in > 400) {
                        to(Stage.EMERGENCY, "STUCK: the pocket key did not take the craft out in 20 s");
                    }
                }
                case BURN_AT_MOON -> {
                    // look at the Moon and hold forward for a minute, as a newcomer would
                    track(st);
                    aim(mc, toMoon(ship, st));
                    mc.options.keyUp.setDown(true);
                    if (st.fuel() <= 0.001) {
                        to(Stage.COAST, "STUCK: tanks empty while burning at the Moon");
                    } else if (in > Integer.getInteger("journey.burn", 1200)) {
                        to(Stage.COAST, "burnt for " + in / 20 + " s");
                    }
                }
                case COAST -> {
                    // let go, keep looking at the Moon and warp up as far as allowed
                    track(st);
                    mc.options.keyUp.setDown(false);
                    aim(mc, toMoon(ship, st));
                    if (--warpWait <= 0 && st.warp() < ShipRules.WARP_LEVELS[ShipRules.WARP_LEVELS.length - 1]) {
                        PacketDistributor.sendToServer(new SpaceflightNet.ControlPayload(ship.getId(), SpaceflightNet.ControlPayload.WARP_UP));
                        warpWait = 60;
                    }
                    if (st.mode() != ShipEntity.SCENE) {
                        to(Stage.EMERGENCY, "left the scene (mode " + st.mode() + ")");
                    } else if (in > Integer.getInteger("journey.coast", 3600)) {
                        to(Stage.EMERGENCY, "3 min of coasting: Moon at its closest " + Math.round(closest / 1e3) + " km");
                    }
                }
                case EMERGENCY -> {
                    // the way home a stuck player is told about: hold sneak
                    mc.options.keyUp.setDown(false);
                    mc.options.keyShift.setDown(true);
                    if (in % 20 == 0) {
                        ShowcaseDriver.log(String.format(Locale.ROOT, "journey: tick %d: holding sneak, client sneaking %s, server countdown %d ticks, warp ×%d",
                                ticks, mc.player.isShiftKeyDown(), st.emergencyTicks(), st.warp()));
                    }
                    if (st.mode() == ShipEntity.POCKET && in > 20) {
                        mc.options.keyShift.setDown(false);
                        to(Stage.DONE, "home in the station pocket");
                    } else if (in > 400) {
                        mc.options.keyShift.setDown(false);
                        to(Stage.DONE, "STUCK: the emergency return did not happen in 20 s");
                    }
                }
                case DONE -> {
                }
            }
        }

        private static void track(SpaceflightNet.StatePayload st) {
            closest = Math.min(closest, moonDistance(st));
        }

        private static double moonDistance(SpaceflightNet.StatePayload st) {
            Minecraft mc = Minecraft.getInstance();
            if (st == null || st.mode() != ShipEntity.SCENE || mc.level == null) {
                return Double.NaN;
            }
            return SpaceScene.flight(mc.level).map(f -> f.bodyState(f.sys().require("spacebreaker:moon"), st.time()).position()
                    .sub(new com.pizzaparker07.spacebreaker.core.astro.Vec3(st.px(), st.py(), st.pz())).length()).orElse(Double.NaN);
        }

        /** Where the Moon is drawn, seen from the craft. */
        private static Vec3 toMoon(ShipEntity ship, SpaceflightNet.StatePayload st) {
            Minecraft mc = Minecraft.getInstance();
            return SpaceScene.flight(mc.level).map(f -> SpaceScene.toBlocks(f.bodyState(f.sys().require("spacebreaker:moon"), st.time()).position())
                    .subtract(ship.position())).orElse(new Vec3(1, 0, 0));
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
