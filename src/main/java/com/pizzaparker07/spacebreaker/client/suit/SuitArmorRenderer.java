package com.pizzaparker07.spacebreaker.client.suit;

import com.pizzaparker07.spacebreaker.content.suit.SpaceSuitItem;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.renderer.specialty.DyeableGeoArmorRenderer;
import software.bernie.geckolib.util.Color;

/**
 * Draws a suit piece as the shared GeckoLib suit model: the bearing rings take the piece's dye colour (the tier's
 * anodising by default), the lamps, chest screen and LEDs glow (the skin's _glowmask), and the visor glass is
 * see-through.
 */
public class SuitArmorRenderer extends DyeableGeoArmorRenderer<SpaceSuitItem> {
    public SuitArmorRenderer(SpaceSuitItem item) {
        super(new SuitGeoModel(item));
        ((SuitGeoModel) getGeoModel()).bind(this);
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    protected boolean isBoneDyeable(GeoBone bone) {
        return bone.getName().startsWith("ring_");
    }

    @Override
    protected Color getColorForBone(GeoBone bone) {
        return Color.ofOpaque(SuitClient.accentColor(getCurrentStack()));
    }

    /** GeckoLib tints a whole dyeable armour piece with its dye (leather brown by default); here only the rings take it. */
    @Override
    public Color getRenderColor(SpaceSuitItem item, float partialTick, int packedLight) {
        return Color.WHITE;
    }

    @Override
    public RenderType getRenderType(SpaceSuitItem item, ResourceLocation texture, @Nullable MultiBufferSource buffers, float partialTick) {
        return RenderType.entityTranslucent(texture);
    }

    /**
     * First person: draws only this suit's sleeve and glove of one side over the player's own arm, in the hand
     * renderer's pose. The arm's transform is the vanilla arm part's own, so the sleeve sits exactly where the skin's
     * arm is; the bone's cubes are in the player frame (x as the model's, y up from the soles), hence the move from
     * the arm's pivot (x -+5, y 22) and the flip into model space.
     */
    public void renderFirstPersonArm(com.mojang.blaze3d.vertex.PoseStack pose, MultiBufferSource buffers, int light,
                                     net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.HumanoidArm side,
                                     net.minecraft.client.model.geom.ModelPart arm) {
        SpaceSuitItem item = (SpaceSuitItem) stack.getItem();
        SuitGeoModel model = (SuitGeoModel) getGeoModel();
        var baked = model.getBakedModel(model.getModelResource(item));
        var bone = baked.getBone(side == net.minecraft.world.entity.HumanoidArm.RIGHT ? "r_arm" : "l_arm").orElse(null);
        if (bone == null) {
            return;
        }
        model.applyTierParts();
        int accent = Color.ofOpaque(SuitClient.accentColor(stack)).argbInt();
        var buffer = buffers.getBuffer(getRenderType(item, model.getTextureResource(item), buffers, 0F));
        pose.pushPose();
        arm.translateAndRotate(pose);
        pose.translate((side == net.minecraft.world.entity.HumanoidArm.RIGHT ? 5F : -5F) / 16F, 22F / 16F, 0F);
        pose.scale(-1F, -1F, 1F);
        renderBoneTree(pose, bone, buffer, light, accent, true);
        pose.popPose();
    }

    private void renderBoneTree(com.mojang.blaze3d.vertex.PoseStack pose, GeoBone bone, com.mojang.blaze3d.vertex.VertexConsumer buffer,
                                int light, int accent, boolean root) {
        if (bone.isHidden() && !root) {
            return;
        }
        pose.pushPose();
        software.bernie.geckolib.util.RenderUtil.prepMatrixForBone(pose, bone);
        int colour = isBoneDyeable(bone) ? accent : -1;
        for (var cube : bone.getCubes()) {
            pose.pushPose();
            renderCube(pose, cube, buffer, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, colour);
            pose.popPose();
        }
        for (GeoBone child : bone.getChildBones()) {
            renderBoneTree(pose, child, buffer, light, accent, false);
        }
        pose.popPose();
    }
}
