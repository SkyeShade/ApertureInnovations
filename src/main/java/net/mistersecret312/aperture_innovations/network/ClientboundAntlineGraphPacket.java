package net.mistersecret312.aperture_innovations.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.mistersecret312.aperture_innovations.ApertureInnovations;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Bounded per-edge snapshots/deltas, state batches, and placement results share an envelope. */
public record ClientboundAntlineGraphPacket(CompoundTag data) implements CustomPacketPayload
{
    public static final Type<ClientboundAntlineGraphPacket> TYPE = new Type<>(ApertureInnovations.of("s2c_antline_graph"));
    public static final StreamCodec<ByteBuf,ClientboundAntlineGraphPacket> STREAM_CODEC = ByteBufCodecs.COMPOUND_TAG.map(ClientboundAntlineGraphPacket::new,ClientboundAntlineGraphPacket::data);
    public Type<ClientboundAntlineGraphPacket> type() { return TYPE; }
    public static void handle(ClientboundAntlineGraphPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientPacketHandler.handleAntlineGraph(packet.data()));
    }
}
