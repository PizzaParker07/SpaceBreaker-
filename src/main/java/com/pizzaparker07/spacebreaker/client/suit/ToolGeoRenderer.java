package com.pizzaparker07.spacebreaker.client.suit;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.suit.ElectricDrillItem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * The suit's hand tools as GeckoLib item models (tools/models/modules/geo_tools.py), with glowing lamps and screens.
 * Their moving parts are set per frame from the game state rather than keyframed:
 * <ul>
 *   <li>Electric Drill: the bit (or the wide-bore crown) turns and the trigger is pulled while its holder (the local
 *   player or anyone else in sight) is mining with it in hand; the status lamp is lit while the battery holds a
 *   charge.</li>
 *   <li>Environment Sensor: a sweep line runs up the screen every two seconds and the antenna tip blinks.</li>
 * </ul>
 */
public class ToolGeoRenderer<T extends Item & GeoItem> extends GeoItemRenderer<T> {
    private ToolGeoRenderer(ToolModel<T> model) {
        super(model);
        model.renderer = this;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    public static <T extends Item & GeoItem> ToolGeoRenderer<T> drill() {
        return new ToolGeoRenderer<>(new ToolModel<>("electric_drill_3d", ToolGeoRenderer::animateDrill));
    }

    public static <T extends Item & GeoItem> ToolGeoRenderer<T> sensor() {
        return new ToolGeoRenderer<>(new ToolModel<>("environment_sensor_3d", ToolGeoRenderer::animateSensor));
    }

    ItemDisplayContext perspective() {
        return renderPerspective;
    }

    private static float time(float partialTick) {
        var level = Minecraft.getInstance().level;
        return level == null ? 0F : (level.getGameTime() % 24000L) + partialTick;
    }

    private static void animateDrill(ToolModel<?> model, float partialTick) {
        ItemStack stack = model.renderer.getCurrentItemStack();
        Minecraft mc = Minecraft.getInstance();
        ItemDisplayContext ctx = model.renderer.perspective();
        boolean inHand = ctx != null && ctx.firstPerson() || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        boolean drilling = inHand && isDrilling(mc, stack);
        boolean wide = ElectricDrillItem.wideBore(stack);
        // two turns a second while drilling
        float spin = drilling ? time(partialTick) * (float) Math.PI / 5F : 0F;
        model.getBone("bit").ifPresent(b -> {
            b.setHidden(wide);
            b.setRotZ(spin);
        });
        model.getBone("crown").ifPresent(b -> {
            b.setHidden(!wide);
            b.setRotZ(spin);
        });
        model.getBone("trigger").ifPresent(b -> b.setPosZ(drilling ? 0.6F : 0F));
        model.getBone("led").ifPresent(b -> b.setHidden(!ElectricDrillItem.charged(stack)));
    }

    /**
     * Whether the player holding this very stack is mining with it: the local player while the block breaking is in
     * progress, anyone else while their arm swings (a mining player's swing is sent to everyone nearby), so the bit
     * turns in other players' hands too without any extra network data.
     */
    private static boolean isDrilling(Minecraft mc, ItemStack stack) {
        if (mc.player != null && mc.player.getMainHandItem() == stack) {
            return mc.gameMode != null && mc.gameMode.isDestroying();
        }
        if (mc.level != null) {
            for (var player : mc.level.players()) {
                if (player != mc.player && player.getMainHandItem() == stack) {
                    return player.swinging;
                }
            }
        }
        return false;
    }

    private static void animateSensor(ToolModel<?> model, float partialTick) {
        float t = time(partialTick) / 20F % 2F;
        model.getBone("sweep").ifPresent(b -> {
            b.setHidden(t > 1.6F);
            b.setPosY(Math.min(t, 1.6F) / 1.6F * 4.2F);
        });
        model.getBone("tip").ifPresent(b -> b.setHidden(t > 0.25F));
    }

    /** One tool's geometry, texture and per-frame bone setup. */
    static final class ToolModel<T extends GeoItem> extends GeoModel<T> {
        private final ResourceLocation geo;
        private final ResourceLocation texture;
        private final ResourceLocation animations;
        private final java.util.function.BiConsumer<ToolModel<?>, Float> animate;
        ToolGeoRenderer<?> renderer;

        ToolModel(String name, java.util.function.BiConsumer<ToolModel<?>, Float> animate) {
            this.geo = Spacebreaker.id("geo/item/" + name + ".geo.json");
            this.texture = Spacebreaker.id("textures/item/" + name + ".png");
            this.animations = Spacebreaker.id("animations/item/" + name + ".animation.json");
            this.animate = animate;
        }

        @Override
        public ResourceLocation getModelResource(T animatable) {
            return geo;
        }

        @Override
        public ResourceLocation getTextureResource(T animatable) {
            return texture;
        }

        @Override
        public ResourceLocation getAnimationResource(T animatable) {
            return animations;
        }

        @Override
        public void setCustomAnimations(T animatable, long instanceId, AnimationState<T> state) {
            if (renderer != null && renderer.getCurrentItemStack() != null) {
                animate.accept(this, state.getPartialTick());
            }
        }
    }
}
