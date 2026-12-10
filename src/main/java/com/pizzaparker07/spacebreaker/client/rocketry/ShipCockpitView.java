package com.pizzaparker07.spacebreaker.client.rocketry;

import com.pizzaparker07.spacebreaker.client.spaceflight.SpaceflightClient;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitData;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitSpec;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipAssembler;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipModule;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Whether a craft is being drawn from one of its own seats (the player aboard, in first person): then the renderer
 * draws its nose's cockpit in place of the nose, with screens fed from the pilot's state. Nobody else's view pays
 * for it: from outside, or for anyone not aboard, the craft is drawn as usual.
 */
final class ShipCockpitView {
    private ShipCockpitView() {
    }

    /**
     * Sets the module renderer up for this craft (or leaves it drawing from outside). Returns how far to shift the
     * craft (its own frame, blocks) so the seat's eye point sits exactly on the camera: the craft and its rider are
     * not always moved in the same step (the craft is placed by the server's state), and a cockpit a tick out of place
     * would slide round the view. Zero when drawn from outside.
     */
    static org.joml.Vector3f begin(ShipEntity ship, List<ResourceLocation> parts, float partialTick) {
        org.joml.Vector3f none = new org.joml.Vector3f();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.getVehicle() != ship || !mc.options.getCameraType().isFirstPerson()) {
            return none;
        }
        List<ShipModule> modules = ShipAssembler.modules(parts);
        ShipModule nose = modules.stream().filter(m -> m.slot() == ShipModule.Slot.NOSE).findFirst().orElse(null);
        CockpitSpec spec = nose == null ? null : CockpitSpec.of(nose).orElse(null);
        if (spec == null) {
            return none;
        }
        ShipModuleRenderer.setInterior(spec, data(ship, modules, partialTick).withPitch(ship.hullPitch(partialTick)));
        // where the camera is against this seat's eyes, turned back into the hull's frame (yaw, and pitch in space)
        net.minecraft.world.phys.Vec3 shipAt = new net.minecraft.world.phys.Vec3(net.minecraft.util.Mth.lerp(partialTick, ship.xo, ship.getX()),
                net.minecraft.util.Mth.lerp(partialTick, ship.yo, ship.getY()), net.minecraft.util.Mth.lerp(partialTick, ship.zo, ship.getZ()));
        net.minecraft.world.phys.Vec3 eyeAt = shipAt.add(ship.toWorld(ship.eyeOf(mc.player), partialTick));
        net.minecraft.world.phys.Vec3 off = mc.gameRenderer.getMainCamera().getPosition().subtract(eyeAt);
        float yaw = ship.hullYaw(partialTick), pitch = ship.hullPitch(partialTick);
        net.minecraft.world.phys.Vec3 local = off.yRot(yaw * net.minecraft.util.Mth.DEG_TO_RAD).xRot(pitch * net.minecraft.util.Mth.DEG_TO_RAD);
        return new org.joml.Vector3f((float) local.x, (float) local.y, (float) local.z);
    }

    /** The screens' figures: the pilot's readout from the server, else (a passenger) the throttle and gear of the craft itself. */
    static CockpitData data(ShipEntity ship, List<ShipModule> modules, float partialTick) {
        var c = SpaceflightClient.cockpit();
        if (c == null || ship.pilot() != Minecraft.getInstance().player) {
            return CockpitData.passenger(ship.throttle(partialTick), ship.gearDown());
        }
        return CockpitData.of(c.fuel(), c.dv(), c.speed(), c.altitude(), c.throttle(), c.gear(), c.assist(), c.landingAssist());
    }
}
