package com.pizzaparker07.spacebreaker.client.suit;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.suit.SpaceSuitItem;
import com.pizzaparker07.spacebreaker.content.suit.SuitTanks;
import com.pizzaparker07.spacebreaker.content.suit.SuitTier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * The suit's GeckoLib model (tools/models/modules/geo_suit.py): one geometry for every suit, a skin per tier. Per
 * frame it shows the parts of the piece being drawn (the body bone carries both the chest and the waist, each leg both
 * the trouser and the boot), the visor state, the tier's own parts and the Manoeuvring Unit, and sways the backpack.
 */
public class SuitGeoModel extends GeoModel<SpaceSuitItem> {
    private static final ResourceLocation MODEL = Spacebreaker.id("geo/armor/eva_suit.geo.json");
    private static final ResourceLocation ANIMATIONS = Spacebreaker.id("animations/armor/eva_suit.animation.json");

    private SuitArmorRenderer renderer;
    private final ResourceLocation texture;
    private final String skin;

    public SuitGeoModel(SpaceSuitItem item) {
        this.skin = item.skin();
        this.texture = Spacebreaker.id("textures/armor/eva_suit_" + skin + ".png");
    }

    /** The renderer whose current entity, stack and slot this model reads. */
    void bind(SuitArmorRenderer renderer) {
        this.renderer = renderer;
    }

    @Override
    public ResourceLocation getModelResource(SpaceSuitItem item) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(SpaceSuitItem item) {
        return texture;
    }

    @Override
    public ResourceLocation getAnimationResource(SpaceSuitItem item) {
        return ANIMATIONS;
    }

    @Override
    public void setCustomAnimations(SpaceSuitItem item, long instanceId, AnimationState<SpaceSuitItem> state) {
        if (renderer == null) {
            return;
        }
        EquipmentSlot slot = renderer.getCurrentSlot();
        ItemStack stack = renderer.getCurrentStack();
        if (slot == null || stack == null) {
            return;
        }
        // bones keep their hidden flag between frames and pieces share this renderer, so every flag is set each time
        boolean chest = slot == EquipmentSlot.CHEST;
        boolean legs = slot == EquipmentSlot.LEGS;
        setHidden("chest", !chest);
        setHidden("waist", !legs);
        setHidden("r_leg", !legs);
        setHidden("l_leg", !legs);
        boolean down = SpaceSuitItem.isSunVisorDown(stack) || item.tier() == SuitTier.THERMAL;
        setHidden("glass", down);
        setHidden("visor_down", !down);
        setHidden("visor_up", down);
        setHidden("mmu", !(chest && SuitTanks.hasManeuveringUnit(stack)));
        applyTierParts();
        if (chest && renderer.getCurrentEntity() instanceof LivingEntity entity) {
            swayPack(entity, state.getPartialTick());
        }
    }

    /** Shows this skin's own tier parts and hides the others; the heated suit also drops some bearing rings. */
    void applyTierParts() {
        String own = "tier_" + skin + "_";
        boolean heated = "heated".equals(skin);
        for (GeoBone bone : getAnimationProcessor().getRegisteredBones()) {
            String name = bone.getName();
            if (name.startsWith("tier_")) {
                bone.setHidden(!name.startsWith(own));
            } else if (name.startsWith("ring_shoulder_") || name.startsWith("ring_wrist_") || name.startsWith("ring_ankle_")) {
                // the heated suit keeps only its neck, elbow, waist and knee joints
                bone.setHidden(heated);
            }
        }
    }

    private void setHidden(String bone, boolean hidden) {
        getBone(bone).ifPresent(b -> b.setHidden(hidden));
    }

    /**
     * Third-person life: the backpack bobs twice per stride and rocks a little sideways, the whip antenna lags
     * behind it; at rest (and floating) both drift slowly. Angles stay small so nothing clips.
     */
    private void swayPack(LivingEntity entity, float partialTick) {
        float pos = entity.walkAnimation.position(partialTick);
        float speed = Math.min(1F, entity.walkAnimation.speed(partialTick));
        float age = entity.tickCount + partialTick;
        float idle = Mth.sin(age * 0.06F) * 0.02F;
        float stride = pos * 0.6662F;
        getBone("pack").ifPresent(b -> {
            b.setRotX(-(Mth.cos(stride * 2F) * speed * 0.05F + idle + (entity.isCrouching() ? 0.08F : 0F)));
            b.setRotZ(Mth.cos(stride) * speed * 0.035F);
        });
        getBone("antenna").ifPresent(b -> {
            b.setRotX(Mth.sin(stride * 2F - 0.9F) * speed * 0.3F - idle * 3F);
            b.setRotZ(Mth.cos(stride - 0.9F) * speed * 0.25F + Mth.sin(age * 0.045F) * 0.05F);
        });
    }
}
