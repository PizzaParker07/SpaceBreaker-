package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client → server, from the garage: keep a craft design on the console the player stands at, and with {@code build}
 * also build it in the berth ({@link ShipBuild}).
 */
public record CraftDesignPayload(BlockPos console, CraftDesign design, boolean build) implements CustomPacketPayload {
    public static final Type<CraftDesignPayload> TYPE = new Type<>(Spacebreaker.id("craft_design"));
    public static final StreamCodec<ByteBuf, CraftDesignPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, CraftDesignPayload::console,
            CraftDesign.STREAM_CODEC, CraftDesignPayload::design,
            ByteBufCodecs.BOOL, CraftDesignPayload::build,
            CraftDesignPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(CraftDesignPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (player.distanceToSqr(p.console().getCenter()) > 64 || !(player.level().getBlockEntity(p.console()) instanceof ShipyardConsoleBlockEntity be)) {
                return; // only at the console
            }
            be.setCraft(p.design());
            if (p.build()) {
                ShipBuild.build(player, p.console(), p.design());
            }
        });
    }
}
