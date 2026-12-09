package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.pizzaparker07.spacebreaker.content.rocketry.RocketryModule;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipAssembler;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipModule;
import com.pizzaparker07.spacebreaker.content.rocketry.ship.ShipyardConsoleBlockEntity;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The garage's design as a hologram in the shipyard berth, where the craft will stand once built (nose to the port):
 * faint cyan, breathing slowly. It gives way to the craft itself as soon as there is one in the berth.
 */
public class ShipyardHologramRenderer implements BlockEntityRenderer<ShipyardConsoleBlockEntity> {
    public ShipyardHologramRenderer(BlockEntityRendererProvider.Context context) {
    }

    /** Which way the berth runs out of the station, from the console's facing (the console faces across the mouth). */
    static Direction berthFacing(ShipyardConsoleBlockEntity be) {
        Direction console = be.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        return console.getCounterClockWise();
    }

    /** The berth's docking port, from the console's place beside the mouth (see the shipyard's layout). */
    static BlockPos port(ShipyardConsoleBlockEntity be) {
        Direction f = berthFacing(be);
        return be.getBlockPos().above().relative(f.getClockWise(), 2).relative(f.getOpposite());
    }

    @Override
    public void render(ShipyardConsoleBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        List<ShipModule> modules = be.craft().modules();
        if (modules.isEmpty() || be.getLevel() == null) {
            return;
        }
        BlockPos port = port(be);
        if (!be.getLevel().getBlockState(port).is(RocketryModule.DOCKING_PORT.get())) {
            return;   // not at a berth
        }
        Direction f = berthFacing(be);
        ShipAssembler.Layout layout = ShipAssembler.layout(modules);
        Vec3 out = Vec3.atLowerCornerOf(f.getNormal());
        // where Berths.dock puts the craft: nose one block out from the port, axis level with it
        Vec3 origin = Vec3.atCenterOf(port).add(out).add(out.scale(layout.length() / 2.0)).add(0, -layout.axisY(), 0);
        AABB berth = new AABB(origin, origin).inflate(layout.length() / 2.0 + 2, 8, layout.length() / 2.0 + 2);
        if (!be.getLevel().getEntitiesOfClass(ShipEntity.class, berth).isEmpty()) {
            return;   // a craft is there (or being put together): it takes the hologram's place
        }
        long time = be.getLevel().getGameTime();
        float alpha = 0.28F + 0.08F * (float) Math.sin((time + partialTick) * 0.08);
        pose.pushPose();
        Vec3 rel = origin.subtract(Vec3.atLowerCornerOf(be.getBlockPos()));
        pose.translate(rel.x, rel.y, rel.z);
        pose.mulPose(Axis.YP.rotationDegrees(-f.getOpposite().toYRot()));
        // it writes no depth: under a shader pack with our sky it is drawn after the sky, or the sky would cover it
        com.pizzaparker07.spacebreaker.compat.client.LateEffects.drawOrDefer(pose, buffers,
                (p, b) -> ShipModuleRenderer.renderHologram(layout, p, b, alpha, partialTick));
        pose.popPose();
        HologramHum.keep(be.getBlockPos(), origin.add(0, layout.axisY(), 0));
    }

    @Override
    public boolean shouldRenderOffScreen(ShipyardConsoleBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public AABB getRenderBoundingBox(ShipyardConsoleBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(36);
    }
}
