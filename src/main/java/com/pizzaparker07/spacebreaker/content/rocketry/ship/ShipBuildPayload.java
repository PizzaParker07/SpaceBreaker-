package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** The shipyard screen's "Build" button: saves the design on the console, then builds it ({@link ShipBuild}). */
public record ShipBuildPayload(BlockPos console, ShipDesign design) implements CustomPacketPayload {
    public static final Type<ShipBuildPayload> TYPE = new Type<>(Spacebreaker.id("ship_build"));
    public static final StreamCodec<ByteBuf, ShipBuildPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ShipBuildPayload::console, ShipDesign.STREAM_CODEC, ShipBuildPayload::design, ShipBuildPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ShipBuildPayload p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (player.distanceToSqr(p.console().getCenter()) > 64 || !(player.level().getBlockEntity(p.console()) instanceof ShipyardConsoleBlockEntity be)) {
                return; // only at the console
            }
            be.setDesign(p.design());
            ShipBuild.build(player, p.console(), p.design());
        });
    }
}
