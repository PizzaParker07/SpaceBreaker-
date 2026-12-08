package com.pizzaparker07.spacebreaker.client.suit;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import com.pizzaparker07.spacebreaker.content.suit.SuitModule;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import com.pizzaparker07.spacebreaker.content.suit.SpaceSuitItem;
import com.pizzaparker07.spacebreaker.content.suit.SuitTier;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.component.DyedItemColor;

/** Client registration for the EVA suit: lamp beam layer, dye colours (the suit itself is a GeckoLib model, SuitArmorRenderer). */
@EventBusSubscriber(modid = Spacebreaker.MOD_ID, value = Dist.CLIENT)
public final class SuitClient {
    private SuitClient() {
    }

    /** Client handlers for the suit's play-to-client payloads (see SuitNetwork). */
    @SubscribeEvent
    static void clientSetup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        com.pizzaparker07.spacebreaker.content.suit.net.SuitNetwork.onSuitStatus =
                com.pizzaparker07.spacebreaker.client.hud.ClientSuitState::accept;
        com.pizzaparker07.spacebreaker.content.suit.net.SuitNetwork.onSensorReading =
                com.pizzaparker07.spacebreaker.client.hud.SensorCard::accept;
        com.pizzaparker07.spacebreaker.content.suit.net.SuitNetwork.onNav = com.pizzaparker07.spacebreaker.client.hud.ClientNav::accept;
        com.pizzaparker07.spacebreaker.content.suit.net.SuitNetwork.onTether = TetherClient::accept;
        com.pizzaparker07.spacebreaker.client.light.LightBeams.register(HelmetLamps::collect);
        event.enqueueWork(SuitClient::drillProperties);
    }

    /**
     * Item properties of the Electric Drill model: {@code wide_bore} (the wide-bore head is fitted) and {@code spin}
     * (0, .25, .5, .75: the bit's turn frame, cycling every two ticks while the holder is drilling).
     */
    private static void drillProperties() {
        var drill = SuitModule.ELECTRIC_DRILL.get();
        net.minecraft.client.renderer.item.ItemProperties.register(drill, com.pizzaparker07.spacebreaker.Spacebreaker.id("wide_bore"),
                (stack, level, entity, seed) -> com.pizzaparker07.spacebreaker.content.suit.ElectricDrillItem.wideBore(stack) ? 1F : 0F);
        net.minecraft.client.renderer.item.ItemProperties.register(drill, com.pizzaparker07.spacebreaker.Spacebreaker.id("spin"),
                (stack, level, entity, seed) -> {
                    var mc = net.minecraft.client.Minecraft.getInstance();
                    if (entity == null || mc.level == null || entity.getMainHandItem() != stack) {
                        return 0F;
                    }
                    boolean drilling = entity == mc.player ? mc.gameMode != null && mc.gameMode.isDestroying() : entity.swinging;
                    return drilling ? (mc.level.getGameTime() / 2 % 4) / 4F : 0F;
                });
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(SuitModule.AIRLOCK_DOOR_BE.get(), AirlockDoorRenderer::new);
        event.registerBlockEntityRenderer(SuitModule.OXYGEN_FILLER_BE.get(), OxygenFillerRenderer::new);
    }

    @SubscribeEvent
    static void registerAdditionalModels(ModelEvent.RegisterAdditional event) {
        event.register(AirlockDoorRenderer.LEFT_LOWER);
        event.register(AirlockDoorRenderer.RIGHT_LOWER);
        event.register(AirlockDoorRenderer.LEFT_UPPER);
        event.register(AirlockDoorRenderer.RIGHT_UPPER);
    }

    @SubscribeEvent
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new SuitOverlayLayer<>(renderer));
            }
        }
        for (EntityType<?> type : new EntityType<?>[]{EntityType.ARMOR_STAND, EntityType.ZOMBIE, EntityType.HUSK, EntityType.SKELETON,
                EntityType.STRAY, EntityType.DROWNED, EntityType.PIGLIN, EntityType.ZOMBIFIED_PIGLIN, EntityType.WITHER_SKELETON}) {
            if (event.getRenderer(type) instanceof LivingEntityRenderer living && living.getModel() instanceof HumanoidModel) {
                living.addLayer(new SuitOverlayLayer(living));
            }
        }
    }

    /** Default colour of the dyeable accent parts (bearing rings, patches) per tier. */
    public static int defaultAccent(SuitTier tier) {
        if (tier == SuitTier.THERMAL) {
            return 0xE0B04A;  // gold anodised
        }
        if (tier == SuitTier.HEATED) {
            return 0x3A3F46;  // dark steel
        }
        if (tier == SuitTier.RADIATION) {
            return 0xE6B820;  // hazard yellow
        }
        return 0x68A0D8;      // blue anodised
    }

    public static int accentColor(ItemStack stack) {
        SuitTier tier = stack.getItem() instanceof SpaceSuitItem suit ? suit.tier() : SuitTier.MK1;
        return FastColor.ARGB32.opaque(DyedItemColor.getOrDefault(stack, defaultAccent(tier)));
    }

    @SubscribeEvent
    static void itemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> tintIndex == 1 ? accentColor(stack) : -1,
                SuitModule.ALL_PIECES.stream().map(DeferredItem::get).toArray(net.minecraft.world.level.ItemLike[]::new));
    }

    /**
     * First person: the suit's sleeve and glove over the player's own arm. The player model is posed the way the
     * hand renderer poses it, then only the suit's arm bone of that side is drawn.
     */
    @SubscribeEvent
    static void firstPersonGlove(net.neoforged.neoforge.client.event.RenderArmEvent event) {
        var player = event.getPlayer();
        ItemStack chest = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        if (!(chest.getItem() instanceof SpaceSuitItem)
                || !(net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) {
            return;
        }
        var model = renderer.getModel();
        if (!(software.bernie.geckolib.animatable.client.GeoRenderProvider.of(chest)
                .getGeoArmorRenderer(player, chest, net.minecraft.world.entity.EquipmentSlot.CHEST, model) instanceof SuitArmorRenderer geo)) {
            return;
        }
        model.attackTime = 0F;
        model.crouching = false;
        model.swimAmount = 0F;
        model.setupAnim(player, 0F, 0F, 0F, 0F, 0F);
        net.minecraft.client.model.geom.ModelPart arm = event.getArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        arm.xRot = 0F;
        geo.renderFirstPersonArm(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), chest, event.getArm(), arm);
    }
}
