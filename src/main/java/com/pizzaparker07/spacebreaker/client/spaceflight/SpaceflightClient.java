package com.pizzaparker07.spacebreaker.client.spaceflight;

import com.mojang.blaze3d.platform.InputConstants;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.client.hud.CockpitHud;
import com.pizzaparker07.spacebreaker.client.hud.CockpitReadout;
import com.pizzaparker07.spacebreaker.client.rocketry.RocketryClient;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceScene;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightModule;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightNet;
import com.pizzaparker07.spacebreaker.core.astro.AstroBody;
import com.pizzaparker07.spacebreaker.core.astro.BodySystem;
import com.pizzaparker07.spacebreaker.core.astro.StateVector;
import com.pizzaparker07.spacebreaker.core.astro.Vec3;
import com.pizzaparker07.spacebreaker.core.astro.flight.FlightReadout;
import com.pizzaparker07.spacebreaker.core.astro.flight.OrbitPredictor;
import com.pizzaparker07.spacebreaker.content.worldgen.SpaceSceneLayout;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** Client side of the spacecraft: its renderer, the pilot's keys and the cockpit readout. */
@EventBusSubscriber(modid = Spacebreaker.MOD_ID, value = Dist.CLIENT)
public final class SpaceflightClient {
    public static final KeyMapping ASSIST = key("ship_assist", GLFW.GLFW_KEY_V);
    public static final KeyMapping WARP_UP = key("ship_warp_up", GLFW.GLFW_KEY_PERIOD);
    public static final KeyMapping WARP_DOWN = key("ship_warp_down", GLFW.GLFW_KEY_COMMA);
    public static final KeyMapping POCKET = key("ship_pocket", GLFW.GLFW_KEY_O);
    /** Held: the pilot looks around the cockpit and the hull holds its heading; let go, the view returns to the nose. */
    public static final KeyMapping FREE_LOOK = key("ship_free_look", GLFW.GLFW_KEY_LEFT_ALT);
    /** Prediction horizon and sampling for the cockpit's orbit readout, s. */
    static final double HORIZON = 10 * 86_400, STEP = 120;

    /** Third-person camera distance while aboard a craft, blocks. */
    static final float CAMERA_DISTANCE = 11F;

    private static volatile SpaceflightNet.StatePayload last;
    private static volatile CockpitReadout readout;
    private static long lastAt;

    private SpaceflightClient() {
    }

    private static KeyMapping key(String name, int glfw) {
        return new KeyMapping("key.spacebreaker." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, glfw, RocketryClient.KEY_CATEGORY);
    }

    @SubscribeEvent
    static void keys(RegisterKeyMappingsEvent event) {
        event.register(ASSIST);
        event.register(WARP_UP);
        event.register(WARP_DOWN);
        event.register(POCKET);
        event.register(FREE_LOOK);
    }

    @SubscribeEvent
    static void gui(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent event) {
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR, Spacebreaker.id("ship_warp"), SpaceflightClient::renderWarp);
    }

    /** The scene's time warp, top centre, while flying a craft there; below it, when the station pocket is in reach. */
    static void renderWarp(net.minecraft.client.gui.GuiGraphics g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        SpaceflightNet.StatePayload s = last;
        if (mc.options.hideGui || mc.player == null || !(mc.player.getVehicle() instanceof ShipEntity) || s == null) {
            return;
        }
        if (s.emergencyTicks() > 0) {
            // holding sneak: the countdown to the emergency return, big and in the middle
            double left = Math.max(0, (ShipEntity.EMERGENCY_HOLD - s.emergencyTicks()) / 20.0);
            var count = net.minecraft.network.chat.Component.translatable("hud.spacebreaker.ship.emergency_countdown",
                    String.format(java.util.Locale.ROOT, "%.1f", left));
            int wc = mc.font.width(count);
            int xc = (g.guiWidth() - wc) / 2, yc = g.guiHeight() / 2 + 20;
            g.fill(xc - 6, yc - 4, xc + wc + 6, yc + 12, 0xB0000000);
            g.drawString(mc.font, count, xc, yc, 0xFFFF6A50, false);
        }
        if (s.landingAssist()) {
            var label = net.minecraft.network.chat.Component.translatable("hud.spacebreaker.ship.landing_assist");
            int w0 = mc.font.width(label);
            int x0 = (g.guiWidth() - w0) / 2;
            g.fill(x0 - 4, 3, x0 + w0 + 4, 17, 0x90000000);
            g.drawString(mc.font, label, x0, 6, 0xFF7CE08A, false);
        }
        if (s.pocketEdge()) {
            var edge = net.minecraft.network.chat.Component.translatable("hud.spacebreaker.ship.pocket_edge", POCKET.getTranslatedKeyMessage());
            int we = mc.font.width(edge);
            int xe = (g.guiWidth() - we) / 2;
            g.fill(xe - 4, 20, xe + we + 4, 34, 0x90000000);
            g.drawString(mc.font, edge, xe, 23, 0xFFE0B040, false);
        }
        if (s.mode() != ShipEntity.SCENE) {
            return;
        }
        var text = net.minecraft.network.chat.Component.translatable("hud.spacebreaker.ship.warp", s.warp());
        int w = mc.font.width(text);
        int x = (g.guiWidth() - w) / 2, y = 6;
        g.fill(x - 4, y - 3, x + w + 4, y + 11, 0x90000000);
        g.drawString(mc.font, text, x, y, s.warp() > 1 ? 0xFFE0B040 : 0xFF9FE3EA, false);
        if (s.pocketReady()) {
            // the key as the player has bound it
            var ready = net.minecraft.network.chat.Component.translatable("hud.spacebreaker.ship.pocket_ready", POCKET.getTranslatedKeyMessage());
            int w2 = mc.font.width(ready);
            int x2 = (g.guiWidth() - w2) / 2, y2 = y + 14;
            g.fill(x2 - 4, y2 - 3, x2 + w2 + 4, y2 + 11, 0x90000000);
            g.drawString(mc.font, ready, x2, y2, 0xFF7CE08A, false);
        }
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SpaceflightModule.SPACECRAFT.get(), ShipRenderer::new);
    }

    @SubscribeEvent
    static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        SpaceflightNet.onState = p -> Minecraft.getInstance().execute(() -> onState(p));
        SpaceflightNet.onHandOff = p -> Minecraft.getInstance().execute(() -> {
            var mc = Minecraft.getInstance();
            var ship = mc.level == null ? null : mc.level.getEntity(p.entityId());
            com.pizzaparker07.spacebreaker.client.rocketry.SeamlessHandOff.expect(null, null, ship);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class,
                e -> tick());
        // the hull is several blocks long: in third person, stand the camera off far enough to see the whole craft
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent.class,
                e -> {
                    var mc = Minecraft.getInstance();
                    if (mc.player != null && mc.player.getVehicle() instanceof ShipEntity ship) {
                        // far enough to see the whole hull, however long the design
                        e.setDistance(Math.max(e.getDistance(), Math.max(CAMERA_DISTANCE, ship.hullLength() * 0.9F + 3)));
                    }
                });
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getVehicle() instanceof ShipEntity ship)) {
            ShipEntity.localFreeLook = false;
            if (readout != null) {
                readout = null;
                CockpitHud.setSource(null);
            }
            return;
        }
        send(ship, ASSIST, SpaceflightNet.ControlPayload.TOGGLE_ASSIST);
        send(ship, WARP_UP, SpaceflightNet.ControlPayload.WARP_UP);
        send(ship, WARP_DOWN, SpaceflightNet.ControlPayload.WARP_DOWN);
        send(ship, POCKET, SpaceflightNet.ControlPayload.POCKET);
        // free look: the hull holds its heading while the key is held; let go, the view swings back to the nose
        boolean looking = FREE_LOOK.isDown();
        if (looking) {
            PacketDistributor.sendToServer(new SpaceflightNet.ControlPayload(ship.getId(), SpaceflightNet.ControlPayload.FREE_LOOK));
        } else if (ShipEntity.localFreeLook) {
            mc.player.setYRot(ship.getYRot());
            mc.player.setXRot(ship.getXRot());
        }
        ShipEntity.localFreeLook = looking;
        // sneak held: say so every tick (vanilla's own sneak flag flickers on the server while riding)
        SpaceflightNet.StatePayload st = last;
        if (mc.options.keyShift.isDown() && st != null && st.mode() == ShipEntity.SCENE) {
            PacketDistributor.sendToServer(new SpaceflightNet.ControlPayload(ship.getId(), SpaceflightNet.ControlPayload.EMERGENCY));
        }
        if (readout != null && mc.level != null && Math.abs(mc.level.getGameTime() - lastAt) > 60) {
            readout = null;
        }
    }

    private static void send(ShipEntity ship, KeyMapping key, int action) {
        while (key.consumeClick()) {
            PacketDistributor.sendToServer(new SpaceflightNet.ControlPayload(ship.getId(), action));
        }
    }

    private static void onState(SpaceflightNet.StatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        last = p;
        cockpit = cockpitOf(p);
        long now = mc.level.getGameTime();
        // states come every tick; the orbit prediction behind the readout is redone a few times a second
        if (readout == null || now - lastAt >= 5 || now < lastAt) {
            lastAt = now;
            readout = build(p);
            CockpitHud.setSource(() -> readout);
        }
    }

    /** The cockpit readout for a state from the server: in the scene, the orbit about the dominant body and its path. */
    static CockpitReadout build(SpaceflightNet.StatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.mode() != ShipEntity.SCENE || mc.level == null) {
            // on a surface: the vertical speed (negative going down) and the height above the ground
            return CockpitReadout.of(new FlightReadout(p.body(), p.vy(), Math.max(0, p.altitude()), true, p.dv(), p.dvMax(), p.assist(),
                    List.of(), Double.NaN, Double.NaN));
        }
        Relative relative = relative(p);
        if (relative == null) {
            return null;
        }
        BodySystem sys = relative.sys();
        AstroBody earth = sys.require(SpaceScene.CENTRAL);
        AstroBody target = relative.body();
        Vec3 cp = relative.centre();
        StateVector rel = relative.state();
        double r = rel.position().length();
        double radial = rel.velocity().dot(rel.position()) / Math.max(r, 1);
        List<OrbitPredictor.Segment> path;
        try {
            path = OrbitPredictor.predict(sys, target, rel, p.time(), HORIZON, STEP, 3);
        } catch (RuntimeException e) {
            path = List.of();
        }
        CockpitReadout out = CockpitReadout.of(new FlightReadout(target.id(), radial, r - target.radius(), true, p.dv(), p.dvMax(), p.assist(),
                path, Double.NaN, Double.NaN));
        if (target != earth) {
            var centre = SpaceScene.toBlocks(cp);
            double drawn = SpaceScene.SCALE.displayRadius(target.radius(), Math.max(cp.length(), earth.radius()), SpaceSceneLayout.minRadius(target.id()));
            out = out.withTarget(centre, drawn);
        }
        return out;
    }

    /** The craft's state about the body whose sphere of influence it is in (scene only), and where that body is. */
    record Relative(BodySystem sys, AstroBody body, Vec3 centre, StateVector state) {
    }

    static Relative relative(SpaceflightNet.StatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.mode() != ShipEntity.SCENE || mc.level == null) {
            return null;
        }
        var sysOpt = SpaceScene.system(mc.level);
        if (sysOpt.isEmpty()) {
            return null;
        }
        BodySystem sys = sysOpt.get();
        AstroBody earth = sys.require(SpaceScene.CENTRAL);
        Vec3 pos = new Vec3(p.px(), p.py(), p.pz()), vel = new Vec3(p.vx(), p.vy(), p.vz());
        AstroBody target = earth;
        Vec3 cp = Vec3.ZERO, cv = Vec3.ZERO;
        for (String id : SpaceScene.BODIES) {
            AstroBody b = sys.require(id);
            if (b == earth) {
                continue;
            }
            Vec3 bp = sys.position(b, p.time()).sub(sys.position(earth, p.time()));
            if (pos.sub(bp).length() < OrbitPredictor.soi(sys, b)) {
                target = b;
                cp = bp;
                cv = sys.velocity(b, p.time()).sub(sys.velocity(earth, p.time()));
            }
        }
        return new Relative(sys, target, cp, new StateVector(pos.sub(cp), vel.sub(cv)));
    }

    /**
     * Everything a cockpit's instruments show, from the last state the server sent.
     *
     * @param mode          {@link ShipEntity#SCENE}, {@link ShipEntity#POCKET} or {@link ShipEntity#SURFACE}
     * @param body          the body flown about (scene) or the world's body id (elsewhere; may be empty)
     * @param fuel          propellant left, share of the tanks (0 to 1)
     * @param dv            delta-v left and with full tanks, m/s
     * @param speed         speed, m/s (scene: about the body flown about; elsewhere: in the world)
     * @param verticalSpeed climb rate, m/s (negative going down; scene: the radial speed)
     * @param altitude      height, m (scene: above the body's surface; elsewhere: above the ground below)
     * @param apoapsis      highest and lowest points of the orbit above the surface, m (scene only; NaN otherwise,
     * @param periapsis     and the apoapsis NaN on an escape path)
     * @param throttle      engine throttle, 0 to 1
     * @param gear          landing gear down
     * @param assist        flight computer on
     * @param landingAssist the landing assist is flying the descent
     * @param warp          time warp (scene; 1 elsewhere)
     * @param targetKind     {@link ShipEntity#TARGET_NONE}, {@link ShipEntity#TARGET_PORT} (nearest docking port, in a
     *                       pocket) or {@link ShipEntity#TARGET_STATION_ORBIT} (nearest point of the station orbit, scene)
     * @param targetDirection unit direction to the target in the world frame (for a HUD bracket)
     * @param targetDistance  distance to the target, m
     * @param targetClosing   how fast the craft closes on it, m/s (negative while drawing away)
     * @param engineTemp      main engine temperature, °C
     */
    public record Cockpit(int mode, String body, double fuel, double dv, double dvMax, double speed, double verticalSpeed,
                          double altitude, double apoapsis, double periapsis, double throttle, boolean gear, boolean assist,
                          boolean landingAssist, int warp, boolean pocketReady, boolean pocketEdge, int emergencyTicks,
                          int targetKind, net.minecraft.world.phys.Vec3 targetDirection, double targetDistance, double targetClosing,
                          double engineTemp) {
    }

    /**
     * Which way the pilot looks, for a compass. In the scene, against the orbit about the body flown about
     * ({@link com.pizzaparker07.spacebreaker.core.astro.flight.CockpitNav#attitude}: heading 0° prograde, 90° towards
     * the orbit normal r × v, pitch above the local horizon). Elsewhere, the world's compass: heading 0° north (−z),
     * 90° east (+x), pitch above the horizontal. Null when not aboard.
     */
    public static com.pizzaparker07.spacebreaker.core.astro.flight.CockpitNav.Attitude attitude() {
        Minecraft mc = Minecraft.getInstance();
        SpaceflightNet.StatePayload p = last;
        if (mc.player == null || !(mc.player.getVehicle() instanceof ShipEntity) || p == null) {
            return null;
        }
        Relative r = relative(p);
        if (r != null) {
            Vec3 look = SpaceScene.toEcliptic(mc.player.getLookAngle());
            return com.pizzaparker07.spacebreaker.core.astro.flight.CockpitNav.attitude(r.state().position(), r.state().velocity(), look);
        }
        double heading = ((mc.player.getYRot() + 180) % 360 + 360) % 360;
        return new com.pizzaparker07.spacebreaker.core.astro.flight.CockpitNav.Attitude(heading, -mc.player.getXRot());
    }

    private static volatile Cockpit cockpit;

    /** The cockpit's instruments while the player is aboard a craft (null otherwise, or before the first state). */
    public static Cockpit cockpit() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getVehicle() instanceof ShipEntity ? cockpit : null;
    }

    static Cockpit cockpitOf(SpaceflightNet.StatePayload p) {
        String body = p.body();
        double speed = p.speed(), vertical = p.vy(), altitude = p.altitude();
        double apo = Double.NaN, peri = Double.NaN;
        Relative r = relative(p);
        if (r != null) {
            body = r.body().id();
            StateVector s = r.state();
            double radius = s.position().length();
            speed = s.velocity().length();
            vertical = s.velocity().dot(s.position()) / Math.max(radius, 1);
            altitude = radius - r.body().radius();
            try {
                var el = com.pizzaparker07.spacebreaker.core.astro.Kepler.elementsFromState(s, r.body().mu());
                peri = el.periapsis() - r.body().radius();
                apo = el.eccentricity() < 1 ? el.apoapsis() - r.body().radius() : Double.NaN;
            } catch (RuntimeException e) {
                // a degenerate state (at the centre, or still): no orbit to show
            }
        }
        return new Cockpit(p.mode(), body, p.fuel(), p.dv(), p.dvMax(), speed, vertical, altitude, apo, peri, p.throttle(), p.gear(),
                p.assist(), p.landingAssist(), p.warp(), p.pocketReady(), p.pocketEdge(), p.emergencyTicks(),
                p.targetKind(), new net.minecraft.world.phys.Vec3(p.targetDx(), p.targetDy(), p.targetDz()), p.targetDistance(),
                p.targetClosing(), p.engineTemp());
    }

    /** The last state the server sent for the craft the player flies (null when none). */
    public static SpaceflightNet.StatePayload lastState() {
        return last;
    }
}
