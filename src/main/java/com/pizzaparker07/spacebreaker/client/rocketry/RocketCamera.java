package com.pizzaparker07.spacebreaker.client.rocketry;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.entity.RocketEntity;
import com.pizzaparker07.spacebreaker.core.config.SbConfig;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The rocket camera. Boarding a rocket switches to an orbiting third-person view far enough out to see the
 * whole stack (move the mouse to fly round it, scroll to zoom); F5 still cycles to the cockpit view, where
 * everything below the capsule is drawn and the window frame is a GUI layer. Leaving the rocket restores the
 * camera the player had. Off when the {@code cinematicCamera} client option is off.
 */
@EventBusSubscriber(modid = Spacebreaker.MOD_ID, value = Dist.CLIENT)
public final class RocketCamera {
    public static final float MIN_DISTANCE = 4F;
    public static final float MAX_DISTANCE = 64F;

    @Nullable
    private static CameraType before;
    private static int riddenId = -1;
    private static float zoom = -1;
    /** The player chose a distance with the wheel this flight: leave it alone. */
    private static boolean userZoomed;

    private RocketCamera() {
    }

    static boolean enabled() {
        return !SbConfig.CLIENT_SPEC.isLoaded() || SbConfig.CINEMATIC_CAMERA.get();
    }

    /** A camera distance that shows a rocket of this many blocks whole. */
    public static float distanceFor(double heightBlocks) {
        return Mth.clamp((float) heightBlocks * 1.1F + 4F, 8F, 40F);
    }

    /** The zoom after one wheel notch (up = closer). */
    public static float zoomed(float current, double scroll) {
        return Mth.clamp(current * (float) Math.pow(0.88, scroll), MIN_DISTANCE, MAX_DISTANCE);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        RocketEntity rocket = RocketHud.ridden();
        if (TransitView.handingOver() && rocket == null) {
            return; // between dimensions: the same flight goes on, keep the camera as it is
        }
        if (rocket != null && rocket.getId() != riddenId) {
            boolean sameFlight = TransitView.handingOver() && zoom > 0;
            riddenId = rocket.getId();
            if (!sameFlight) {
                zoom = distanceFor(rocket.geometry().height() / 16.0);
                userZoomed = false;
            }
            if (enabled() && before == null) {
                before = mc.options.getCameraType();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        }
        if (rocket != null && zoom > 0) {
            // after a stage drops away (the capsule alone coming home), close in smoothly on what is left
            float target = distanceFor(rocket.geometry().height() / 16.0);
            if (target < zoom && !userZoomed) {
                zoom = Math.max(target, zoom + (target - zoom) * 0.04F);
            }
        }
        if (rocket == null && riddenId != -1 && !TransitView.handingOver()) {
            riddenId = -1;
            if (before != null && mc.player != null && !mc.player.isPassenger()) {
                mc.options.setCameraType(before);
            }
            before = null;
        }
    }

    /** The docking latch jolts the cabin: a short, fading shake. */
    @SubscribeEvent
    static void jolt(net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles event) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player != null && mc.player.getVehicle() instanceof com.pizzaparker07.spacebreaker.content.rocketry.entity.RocketEntity rocket) {
            float pt = (float) event.getPartialTick();
            float j = rocket.jolt(pt);
            float t = mc.player.tickCount + pt;
            if (j > 0) {
                event.setRoll(event.getRoll() + j * j * 2.2F * net.minecraft.util.Mth.sin(t * 2.7F));
                event.setPitch(event.getPitch() + j * j * 1.2F * net.minecraft.util.Mth.sin(t * 3.9F));
            }
            float s = enabled() ? ascentShake(rocket) : 0F;
            if (s > 0) {
                // a low rumble of two beating frequencies, never a regular wobble
                event.setRoll(event.getRoll() + s * 0.55F * (Mth.sin(t * 1.7F) + 0.6F * Mth.sin(t * 4.3F + 1F)));
                event.setPitch(event.getPitch() + s * 0.35F * (Mth.sin(t * 2.3F + 2F) + 0.5F * Mth.sin(t * 5.1F)));
            }
        }
    }

    /**
     * How hard the climb shakes the cabin (0..1): the engines lighting on the pad, liftoff, and the buffeting of the
     * thickest air at speed part way up (max Q); it fades as the air thins, so the top of the climb is calm.
     */
    public static float ascentShake(RocketEntity rocket) {
        if (!rocket.location().atmosphere() || rocket.location().orbit()) {
            return 0F;
        }
        if (rocket.state() == com.pizzaparker07.spacebreaker.content.rocketry.entity.FlightState.COUNTDOWN) {
            return rocket.burning() ? 0.35F : 0F;
        }
        if (rocket.state() != com.pizzaparker07.spacebreaker.content.rocketry.entity.FlightState.ASCENT || !rocket.burning()) {
            return 0F;
        }
        float liftoff = Mth.clamp(1F - rocket.timer() / 140F, 0F, 1F);
        return Math.max(liftoff, 0.7F * maxQ(rocket.ascentProgress()));
    }

    /** The buffeting of max Q over the climb's progress: a bump peaking about a third of the way up. */
    public static float maxQ(float progress) {
        float d = (progress - 0.32F) / 0.14F;
        return Mth.clamp(1F - d * d, 0F, 1F);
    }

    @SubscribeEvent
    static void distance(CalculateDetachedCameraDistanceEvent event) {
        if ((RocketHud.ridden() != null || TransitView.ghost()) && zoom > 0) {
            event.setDistance(zoom);
        }
    }

    @SubscribeEvent
    static void scroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null && RocketHud.ridden() != null && !mc.options.getCameraType().isFirstPerson() && zoom > 0) {
            zoom = zoomed(zoom, event.getScrollDeltaY());
            userZoomed = true;
            event.setCanceled(true);
        }
    }

    /** No arm and held item in front of the cockpit window. */
    @SubscribeEvent
    static void hand(net.neoforged.neoforge.client.event.RenderHandEvent event) {
        if (inCockpit()) {
            event.setCanceled(true);
        }
    }

    /** While the transit view covers the screen, vanilla HUD pieces (crosshair, hotbar...) are hidden. */
    @SubscribeEvent
    static void layers(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (TransitView.alpha() > 0.9F && !event.getName().equals(Spacebreaker.id("rocket_overlay"))) {
            event.setCanceled(true);
        }
    }

    /** Whether the camera sits in the capsule of the rocket being ridden. */
    public static boolean inCockpit() {
        Minecraft mc = Minecraft.getInstance();
        return RocketHud.ridden() != null && mc.options.getCameraType().isFirstPerson();
    }
}
