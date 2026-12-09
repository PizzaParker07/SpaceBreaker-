package com.pizzaparker07.spacebreaker.client.rocketry;

import com.pizzaparker07.spacebreaker.client.spaceflight.SpaceflightClient;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitData;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.CockpitSpec;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipAssembler;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipModule;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipStats;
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
        ShipModuleRenderer.setInterior(spec, data(ship, modules, partialTick));
        // where the camera is in the craft's frame, against where this seat's eyes are
        List<net.minecraft.world.phys.Vec3> seats = ship.seats();
        int i = Math.max(0, Math.min(seats.size() - 1, ship.getPassengers().indexOf(mc.player)));
        net.minecraft.world.phys.Vec3 eye = seats.get(i).add(0, CockpitSpec.EYE_ABOVE_SEAT, 0);
        net.minecraft.world.phys.Vec3 shipAt = new net.minecraft.world.phys.Vec3(net.minecraft.util.Mth.lerp(partialTick, ship.xo, ship.getX()),
                net.minecraft.util.Mth.lerp(partialTick, ship.yo, ship.getY()), net.minecraft.util.Mth.lerp(partialTick, ship.zo, ship.getZ()));
        net.minecraft.world.phys.Vec3 cam = mc.gameRenderer.getMainCamera().getPosition().subtract(shipAt);
        float yaw = net.minecraft.util.Mth.rotLerp(partialTick, ship.yRotO, ship.getYRot());
        org.joml.Vector3f local = new org.joml.Vector3f((float) cam.x, (float) cam.y, (float) cam.z)
                .rotateY((float) Math.toRadians(yaw));
        return local.sub((float) eye.x, (float) eye.y, (float) eye.z);
    }

    /** The screens' figures: the pilot's state from the server, the throttle and gear from the craft itself. */
    static CockpitData data(ShipEntity ship, List<ShipModule> modules, float partialTick) {
        float throttle = ship.throttle(partialTick);
        boolean gear = ship.gearDown();
        var state = SpaceflightClient.lastState();
        if (state == null || state.entityId() != ship.getId() || ship.pilot() != Minecraft.getInstance().player) {
            return CockpitData.passenger(throttle, gear);
        }
        double isp = ShipStats.of(modules).isp();
        return CockpitData.of(state.dv(), state.dvMax(), isp, state.speed(), state.altitude(), throttle, gear, state.assist(), state.landingAssist());
    }
}
