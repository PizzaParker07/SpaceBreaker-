package com.pizzaparker07.spacebreaker.content.spaceflight;

import com.pizzaparker07.spacebreaker.Spacebreaker;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.function.Consumer;

/** Network messages of the spacecraft. Client handlers are plugged in by the client code. */
public final class SpaceflightNet {
    /** Client hooks (set by client/spaceflight). */
    public static Consumer<StatePayload> onState = p -> { };
    public static Consumer<HandOffPayload> onHandOff = p -> { };

    private SpaceflightNet() {
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var reg = event.registrar("1");
        reg.playToServer(ControlPayload.TYPE, ControlPayload.STREAM_CODEC, ControlPayload::handle);
        reg.playToClient(StatePayload.TYPE, StatePayload.STREAM_CODEC, (p, ctx) -> onState.accept(p));
        reg.playToClient(ClockPayload.TYPE, ClockPayload.STREAM_CODEC,
                (p, ctx) -> SpaceScene.clientAnchor = new com.pizzaparker07.spacebreaker.core.astro.flight.SceneClock(p.tick(), p.time(), p.warp()));
        reg.playToClient(HandOffPayload.TYPE, HandOffPayload.STREAM_CODEC, (p, ctx) -> onHandOff.accept(p));
    }

    static void sendClock(ServerLevel scene, com.pizzaparker07.spacebreaker.core.astro.flight.SceneClock a) {
        for (ServerPlayer p : scene.players()) {
            sendClock(p, a);
        }
    }

    static void sendClock(ServerPlayer player, com.pizzaparker07.spacebreaker.core.astro.flight.SceneClock a) {
        if (player.connection.hasChannel(ClockPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, new ClockPayload(a.tick(), a.time(), a.warp()));
        }
    }

    /** A pilot's command: flight assist, time warp, drop into the station pocket, hold for the emergency return. */
    public record ControlPayload(int entityId, int action) implements CustomPacketPayload {
        public static final int TOGGLE_ASSIST = 0;
        public static final int WARP_UP = 1;
        public static final int WARP_DOWN = 2;
        public static final int POCKET = 3;
        /** Sent every tick while the pilot holds sneak: the emergency return's countdown runs on it. */
        public static final int EMERGENCY = 4;
        /** Sent every tick while the pilot holds the free-look key: the hull holds its heading. */
        public static final int FREE_LOOK = 5;
        public static final Type<ControlPayload> TYPE = new Type<>(Spacebreaker.id("ship_control"));
        public static final StreamCodec<ByteBuf, ControlPayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ControlPayload::entityId, ByteBufCodecs.VAR_INT, ControlPayload::action, ControlPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        static void handle(ControlPayload p, IPayloadContext ctx) {
            if (ctx.player() instanceof ServerPlayer player && player.getVehicle() instanceof ShipEntity ship && ship.getId() == p.entityId()) {
                ship.handleControl(player, p.action());
            }
        }
    }

    /**
     * What the pilot's cockpit needs, sent every tick: in the scene, the craft's state relative to the scene's central
     * body (ecliptic, m and m/s); on a surface or in a pocket, its world position (blocks) and velocity (m/s) in
     * Minecraft's frame. Plus the time, Δv, mode, and whether the craft may drop into the station pocket now.
     */
    public record StatePayload(int entityId, int mode, double px, double py, double pz, double vx, double vy, double vz, double time,
                               float dv, float dvMax, boolean assist, int warp, float speed, float altitude, String body,
                               boolean pocketReady, boolean landingAssist, int emergencyTicks, boolean pocketEdge,
                               float fuel, float throttle, boolean gear, int targetKind, float targetDx, float targetDy,
                               float targetDz, float targetDistance, float targetClosing, float engineTemp)
            implements CustomPacketPayload {
        public static final Type<StatePayload> TYPE = new Type<>(Spacebreaker.id("ship_state"));
        public static final StreamCodec<FriendlyByteBuf, StatePayload> STREAM_CODEC = StreamCodec.of(StatePayload::write, StatePayload::read);

        static void write(FriendlyByteBuf b, StatePayload p) {
            b.writeVarInt(p.entityId);
            b.writeVarInt(p.mode);
            b.writeDouble(p.px);
            b.writeDouble(p.py);
            b.writeDouble(p.pz);
            b.writeDouble(p.vx);
            b.writeDouble(p.vy);
            b.writeDouble(p.vz);
            b.writeDouble(p.time);
            b.writeFloat(p.dv);
            b.writeFloat(p.dvMax);
            b.writeBoolean(p.assist);
            b.writeVarInt(p.warp);
            b.writeFloat(p.speed);
            b.writeFloat(p.altitude);
            b.writeUtf(p.body, 64);
            b.writeBoolean(p.pocketReady);
            b.writeBoolean(p.landingAssist);
            b.writeVarInt(p.emergencyTicks);
            b.writeBoolean(p.pocketEdge);
            b.writeFloat(p.fuel);
            b.writeFloat(p.throttle);
            b.writeBoolean(p.gear);
            b.writeVarInt(p.targetKind);
            b.writeFloat(p.targetDx);
            b.writeFloat(p.targetDy);
            b.writeFloat(p.targetDz);
            b.writeFloat(p.targetDistance);
            b.writeFloat(p.targetClosing);
            b.writeFloat(p.engineTemp);
        }

        static StatePayload read(FriendlyByteBuf b) {
            return new StatePayload(b.readVarInt(), b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(),
                    b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readBoolean(), b.readVarInt(),
                    b.readFloat(), b.readFloat(), b.readUtf(64), b.readBoolean(), b.readBoolean(), b.readVarInt(), b.readBoolean(),
                    b.readFloat(), b.readFloat(), b.readBoolean(), b.readVarInt(), b.readFloat(), b.readFloat(), b.readFloat(),
                    b.readFloat(), b.readFloat(), b.readFloat());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The scene clock (sent on joining the scene and whenever the warp changes). */
    public record ClockPayload(long tick, double time, int warp) implements CustomPacketPayload {
        public static final Type<ClockPayload> TYPE = new Type<>(Spacebreaker.id("scene_clock"));
        public static final StreamCodec<ByteBuf, ClockPayload> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, ClockPayload::tick, ByteBufCodecs.DOUBLE, ClockPayload::time, ByteBufCodecs.VAR_INT, ClockPayload::warp,
                ClockPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Sent to the crew just before the craft changes dimension, so the client keeps the picture going. */
    public record HandOffPayload(int entityId) implements CustomPacketPayload {
        public static final Type<HandOffPayload> TYPE = new Type<>(Spacebreaker.id("ship_hand_off"));
        public static final StreamCodec<ByteBuf, HandOffPayload> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(HandOffPayload::new, HandOffPayload::entityId);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
