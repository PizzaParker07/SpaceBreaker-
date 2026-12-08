package com.pizzaparker07.spacebreaker.client.rocketry;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.rocketry.station.DockingPortBlock;
import com.pizzaparker07.spacebreaker.content.rocketry.station.DockingPortBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * The docking flange round a port: a raised octagonal collar on its outer face reaching past the block, bolted every
 * eighth of a turn, with four amber alignment lamps at the diagonals that glow (the pilot lines the ship up on them).
 */
public class DockingFlangeRenderer implements BlockEntityRenderer<DockingPortBlockEntity> {
    private static final ResourceLocation METAL = Spacebreaker.id("textures/entity/docking_flange.png");
    private static final ResourceLocation LAMP = Spacebreaker.id("textures/entity/docking_lamp.png");
    private static final float OUTER = 1.3F, INNER = 0.62F, RAISE = 0.14F;

    public DockingFlangeRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(DockingPortBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction facing = be.getBlockState().getValue(DockingPortBlock.FACING);
        int lit = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(facing));
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(facing.getRotation());
        pose.translate(0, 0.5, 0);
        VertexConsumer metal = buffers.getBuffer(RenderType.entityCutout(METAL));
        // the collar: eight segments between the inner and outer radius
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(i * 45F + 22.5F));
            float half = OUTER * Mth.sin(Mth.PI / 8) * 1.02F;
            PadFittingsRenderer.box(metal, pose, -half, 0, INNER, half, RAISE, OUTER, lit);
            // a bolt head on every segment
            PadFittingsRenderer.box(metal, pose, -0.05F, RAISE, (INNER + OUTER) / 2 - 0.05F, 0.05F, RAISE + 0.05F, (INNER + OUTER) / 2 + 0.05F, lit);
            pose.popPose();
        }
        // alignment lamps at the diagonals, glowing
        VertexConsumer lamp = buffers.getBuffer(RenderType.entityCutout(LAMP));
        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(i * 90F + 45F));
            PadFittingsRenderer.box(lamp, pose, -0.08F, RAISE, OUTER - 0.2F, 0.08F, RAISE + 0.06F, OUTER - 0.04F, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(DockingPortBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(1.5);
    }
}
