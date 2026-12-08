package com.pizzaparker07.spacebreaker.client.suit;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pizzaparker07.spacebreaker.content.suit.SpaceSuitItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/**
 * The soft beams of the helmet lamps, drawn after the armour from the lamp lenses on the helmet's temples (the suit
 * itself, its glass, visor and glowing lenses are the GeckoLib model, SuitArmorRenderer).
 */
public class SuitOverlayLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    /** Lens centres in the head's model space (tools/models/modules/geo_suit.py: x +-5.45, y 30.35, z -3.2). */
    private static final float LAMP_X = 5.45F;
    private static final float LAMP_Y = -6.35F;
    private static final float LAMP_Z = -3.25F;

    public SuitOverlayLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack helmet = entity.getItemBySlot(EquipmentSlot.HEAD);
        if (!(helmet.getItem() instanceof SpaceSuitItem suit) || suit.getType() != ArmorItem.Type.HELMET
                || !getParentModel().head.visible || !HelmetLamps.lampsOn(entity)) {
            return;
        }
        pose.pushPose();
        getParentModel().head.translateAndRotate(pose);
        // short soft beams from both lamps (the light itself comes from client/light); they write no depth, so under a
        // shader pack's sky pass they are drawn after the sky (LateEffects), and fainter there
        boolean longBeam = com.pizzaparker07.spacebreaker.content.suit.HelmetLamp.longBeam(helmet);
        com.pizzaparker07.spacebreaker.compat.client.LateEffects.drawOrDefer(pose, buffers, (p, b) -> {
            var beam = b.getBuffer(RenderType.entityTranslucentEmissive(HelmetLamps.BEAM));
            HelmetLamps.beam(p, beam, -LAMP_X, LAMP_Y, LAMP_Z, longBeam);
            HelmetLamps.beam(p, beam, LAMP_X, LAMP_Y, LAMP_Z, longBeam);
        });
        pose.popPose();
    }
}
