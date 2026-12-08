package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.pizzaparker07.spacebreaker.content.rocketry.station.Berths;
import com.pizzaparker07.spacebreaker.content.spaceflight.ShipEntity;
import com.pizzaparker07.spacebreaker.content.spaceflight.SpaceflightModule;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The shipyard's build step: a valid design, a free berth by the console and the bill paid from the player's
 * inventory (nothing in creative) give a spacecraft, docked nose to the berth's port, with the design's dry mass,
 * propellant (tanks full), thrust and Isp. The craft itself and its flight are the space flight area's
 * ({@link ShipEntity}).
 */
public final class ShipBuild {
    public enum Result { BUILT, INVALID, NO_BERTH, OCCUPIED, MISSING }

    private ShipBuild() {
    }

    /** Tries to build; tells the player how it went. */
    public static Result build(ServerPlayer player, BlockPos console, ShipDesign design) {
        return build(player, console, design.problems().isEmpty(), ShipCost.of(design), ship ->
                ship.setSpec(design.dryMassKg(), design.propellantKg(), design.thrustKn() * 1000.0, design.isp()), false);
    }

    /** Tries to build a garage design: its modules make the craft's shape, its stats the craft's figures. */
    public static Result build(ServerPlayer player, BlockPos console, CraftDesign design) {
        ShipStats stats = design.stats();
        return build(player, console, design.problems().isEmpty(), ShipCost.of(design), ship -> {
            ship.setSpec(stats.dryKg(), stats.propKg(), stats.thrustKn() * 1000.0, stats.isp());
            CraftSpec.apply(ship, design);   // layout, design tag with the paint, hull size, nozzles, seats
        }, true);
    }

    private static Result build(ServerPlayer player, BlockPos console, boolean valid, List<ShipCost.Line> bill,
                                java.util.function.Consumer<ShipEntity> spec, boolean assembles) {
        ServerLevel level = player.serverLevel();
        if (!valid) {
            tell(player, Component.translatable("ship.spacebreaker.build.invalid"));
            return Result.INVALID;
        }
        var berth = Berths.find(level, console).orElse(null);
        if (berth == null) {
            tell(player, Component.translatable("ship.spacebreaker.build.no_berth"));
            return Result.NO_BERTH;
        }
        if (!level.getEntitiesOfClass(ShipEntity.class, berth.bounds()).isEmpty()) {
            tell(player, Component.translatable("ship.spacebreaker.build.occupied"));
            return Result.OCCUPIED;
        }
        if (!player.getAbilities().instabuild) {
            List<Component> short_ = new ArrayList<>();
            for (ShipCost.Line line : bill) {
                Item item = BuiltInRegistries.ITEM.get(line.item());
                int have = player.getInventory().countItem(item);
                if (have < line.count()) {
                    short_.add(Component.literal((line.count() - have) + "× ").append(item.getDescription()));
                }
            }
            if (!short_.isEmpty()) {
                tell(player, Component.translatable("ship.spacebreaker.build.missing"));
                for (Component c : short_) {
                    player.displayClientMessage(Component.literal("  ").append(c).withStyle(ChatFormatting.GRAY), false);
                }
                return Result.MISSING;
            }
            for (ShipCost.Line line : bill) {
                take(player, BuiltInRegistries.ITEM.get(line.item()), line.count());
            }
        }
        ShipEntity ship = SpaceflightModule.SPACECRAFT.get().create(level);
        if (ship == null) {
            return Result.INVALID;
        }
        spec.accept(ship);
        Berths.dock(ship, berth);
        level.addFreshEntity(ship);
        if (assembles) {
            // players nearby see the parts come together in the berth
            ShipBuiltPayload built = new ShipBuiltPayload(ship.getId());
            for (ServerPlayer near : level.players()) {
                if (near.distanceToSqr(ship) < 160 * 160 && near.connection.hasChannel(built)) {
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(near, built);
                }
            }
        }
        level.playSound(null, console, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.8F, 0.7F);
        player.displayClientMessage(Component.translatable("ship.spacebreaker.build.done").withStyle(ChatFormatting.GREEN), false);
        return Result.BUILT;
    }

    private static void take(ServerPlayer player, Item item, int count) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize() && count > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(item)) {
                int n = Math.min(count, s.getCount());
                s.shrink(n);
                count -= n;
            }
        }
        inv.setChanged();
    }

    private static void tell(ServerPlayer player, Component text) {
        player.displayClientMessage(text.copy().withStyle(ChatFormatting.RED), false);
    }
}
