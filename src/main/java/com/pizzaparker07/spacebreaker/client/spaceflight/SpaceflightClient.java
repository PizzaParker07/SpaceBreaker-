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
    /** Prediction horizon and sampling for the cockpit's orbit readout, s. */
    static final double HORIZON = 10 * 86_400, STEP = 120;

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
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getVehicle() instanceof ShipEntity ship)) {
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
        if (readout != null && mc.level != null && mc.level.getGameTime() - lastAt > 60) {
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
        lastAt = mc.level.getGameTime();
        readout = build(p);
        CockpitHud.setSource(() -> readout);
    }

    /** The cockpit readout for a state from the server: in the scene, the orbit about the dominant body and its path. */
    static CockpitReadout build(SpaceflightNet.StatePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.mode() != ShipEntity.SCENE || mc.level == null) {
            return CockpitReadout.of(new FlightReadout(p.body(), 0, p.altitude(), true, p.dv(), p.dvMax(), p.assist(), List.of(), Double.NaN, Double.NaN));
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
        StateVector rel = new StateVector(pos.sub(cp), vel.sub(cv));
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

    /** The last state the server sent for the craft the player flies (null when none). */
    public static SpaceflightNet.StatePayload lastState() {
        return last;
    }
}
