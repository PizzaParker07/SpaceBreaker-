package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pizzaparker07.spacebreaker.content.audio.SbSounds;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipAssembler;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipModule;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Crafts just built at a shipyard, as this client sees them: for a few seconds after the build the craft is drawn
 * being put together (the parts still to come as a hologram, each part coming down onto its place with a clank),
 * then as it is.
 */
public final class ShipAssembly {
    /** One build: when the message came, when the craft was first drawn (0: not yet), how many parts have seated. */
    private static final class Build {
        final long heardMs;
        long startMs;
        int seated;

        Build(long heardMs) {
            this.heardMs = heardMs;
        }
    }

    private static final Map<Integer, Build> BUILDS = new HashMap<>();
    /** How long the client waits for the entity to arrive after the build message, ms. */
    private static final long WAIT_MS = 4000;

    private ShipAssembly() {
    }

    /** A craft was built: its entity id (it may not have reached this client yet). */
    public static void built(int entityId) {
        BUILDS.put(entityId, new Build(Util.getMillis()));
    }

    /**
     * Draws a craft if it is still being put together; false when it is not (draw it as usual). The clock starts
     * when the craft is first drawn, so a craft that arrives late still assembles from the start.
     */
    public static boolean render(Entity ship, List<ResourceLocation> parts, com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipPaint paint,
                                 PoseStack pose, MultiBufferSource buffers, int light, float partialTick) {
        Build b = BUILDS.get(ship.getId());
        if (b == null) {
            return false;
        }
        long now = Util.getMillis();
        List<ShipModule> modules = ShipAssembler.modules(parts);
        if (modules.isEmpty() || b.startMs == 0 && now - b.heardMs > WAIT_MS) {
            BUILDS.remove(ship.getId());
            return false;
        }
        if (b.startMs == 0) {
            b.startMs = now;
        }
        float t = (now - b.startMs) / 1000F;
        ShipAssembler.Layout layout = ShipAssembler.layout(modules);
        var level = Minecraft.getInstance().level;
        if (t > ShipModuleRenderer.assemblyTime(layout) + 0.2F) {
            BUILDS.remove(ship.getId());
            level.playLocalSound(ship.getX(), ship.getY(), ship.getZ(), SbSounds.SHIPYARD_ASSEMBLED.get(), SoundSource.NEUTRAL, 0.9F, 1.0F, false);
            return false;
        }
        int seated = ShipModuleRenderer.renderAssembling(layout, paint, t, pose, buffers, light, partialTick);
        if (seated > b.seated) {
            ShipAssembler.Placed p = layout.parts().get(seated - 1);
            // where the part sits in the world: along the craft's heading from its middle
            double yaw = Math.toRadians(ship.getYRot());
            double x = ship.getX() - Math.sin(yaw) * p.z(), z = ship.getZ() + Math.cos(yaw) * p.z();
            level.playLocalSound(x, ship.getY() + p.axisY(), z, SbSounds.SHIPYARD_PART_SEAT.get(), SoundSource.NEUTRAL, 1.0F, 0.95F + 0.02F * Math.min(seated, 8), false);
            b.seated = seated;
        }
        return true;
    }

    /** Whether a craft is being put together (its hologram in the berth gives way to it). */
    public static boolean assembling() {
        return !BUILDS.isEmpty();
    }
}
