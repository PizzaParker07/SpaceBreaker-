package com.pizzaparker07.spacebreaker.content.rocketry.ship;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.IntConsumer;

/** Server → nearby clients: a craft was just built at a shipyard (its entity id), so they show it being put together. */
public record ShipBuiltPayload(int entityId) implements CustomPacketPayload {
    public static final Type<ShipBuiltPayload> TYPE = new Type<>(Spacebreaker.id("ship_built"));
    public static final StreamCodec<ByteBuf, ShipBuiltPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShipBuiltPayload::entityId, ShipBuiltPayload::new);
    /** Set by the client module. */
    public static volatile IntConsumer onClient = id -> { };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ShipBuiltPayload p, IPayloadContext context) {
        context.enqueueWork(() -> onClient.accept(p.entityId()));
    }
}
