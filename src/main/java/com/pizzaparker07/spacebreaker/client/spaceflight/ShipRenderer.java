package com.pizzaparker07.spacebreaker.client.spaceflight;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The spacecraft drawn from block models: a hull, a glazed cockpit at the nose, an engine bell and its flame. */
public class ShipRenderer extends EntityRenderer<ShipEntity> {
    private static final BlockState HULL = Blocks.WHITE_CONCRETE.defaultBlockState();
    private static final BlockState TRIM = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
    private static final BlockState GLASS = Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
    private static final BlockState BELL = Blocks.BLACK_CONCRETE.defaultBlockState();
    private static final BlockState FLAME = Blocks.SHROOMLIGHT.defaultBlockState();

    public ShipRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 1.5F;
    }

    @Override
    public void render(ShipEntity ship, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        // model space: +z is the nose, y up, centred on the entity's feet
        box(pose, buffers, light, HULL, -1.5, 0.2, -3.5, 3, 2.4, 6);
        box(pose, buffers, light, TRIM, -2.4, 0.6, -2.5, 0.9, 0.4, 3.5);
        box(pose, buffers, light, TRIM, 1.5, 0.6, -2.5, 0.9, 0.4, 3.5);
        box(pose, buffers, light, GLASS, -1.0, 1.2, 2.5, 2, 1.1, 1.0);
        box(pose, buffers, light, TRIM, -0.6, 0.6, 2.5, 1.2, 0.6, 1.2);
        box(pose, buffers, light, BELL, -0.8, 0.5, -4.4, 1.6, 1.6, 0.9);
        if (ship.burning()) {
            float flicker = 0.85F + 0.3F * (float) Math.sin((ship.tickCount + partialTick) * 2.1);
            box(pose, buffers, LightTexture.FULL_BRIGHT, FLAME, -0.5, 0.8, -4.4 - 1.6 * flicker, 1.0, 1.0, 1.6 * flicker);
        }
        pose.popPose();
        super.render(ship, yaw, partialTick, pose, buffers, light);
    }

    private static void box(PoseStack pose, MultiBufferSource buffers, int light, BlockState state, double x, double y, double z,
                            double sx, double sy, double sz) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.scale((float) sx, (float) sy, (float) sz);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(ShipEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
