package com.pizzaparker07.spacebreaker.content.spaceflight;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.List;

/** Places a spacecraft on the clicked surface (or station deck), facing where the player looks. */
public class SpacecraftItem extends Item {
    public SpacecraftItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
        ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(level);
        if (ship == null) {
            return InteractionResult.FAIL;
        }
        ship.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, ctx.getRotation(), 0);
        if (!level.noCollision(ship, ship.getBoundingBox())) {
            return InteractionResult.FAIL;
        }
        level.addFreshEntity(ship);
        level.gameEvent(ctx.getPlayer(), GameEvent.ENTITY_PLACE, pos);
        ctx.getItemInHand().consume(1, ctx.getPlayer());
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.spacebreaker.spacecraft").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.spacebreaker.spacecraft.figures",
                String.format(java.util.Locale.ROOT, "%.0f", com.pizzaparker07.spacebreaker.core.astro.flight.ShipRules.deltaVLeft(
                        ShipEntity.DEFAULT_DRY, ShipEntity.DEFAULT_PROPELLANT, ShipEntity.DEFAULT_ISP))).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.spacebreaker.spacecraft.keys").withStyle(ChatFormatting.DARK_GRAY));
    }
}
