package net.mistersecret312.aperture_innovations.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.mistersecret312.aperture_innovations.ApertureInnovations;
import net.mistersecret312.aperture_innovations.antline.AntlineService;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client sends intentions, never graph records or an authoritative route. */
public record ServerboundAntlineActionPacket(CompoundTag data) implements CustomPacketPayload
{
    public static final Type<ServerboundAntlineActionPacket> TYPE = new Type<>(ApertureInnovations.of("c2s_antline_action"));
    public static final StreamCodec<ByteBuf,ServerboundAntlineActionPacket> STREAM_CODEC = ByteBufCodecs.COMPOUND_TAG.map(ServerboundAntlineActionPacket::new,ServerboundAntlineActionPacket::data);
    public Type<ServerboundAntlineActionPacket> type() { return TYPE; }
    public static void handle(ServerboundAntlineActionPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> { if (context.player() instanceof ServerPlayer player && packet.data().size() <= 16)
            AntlineService.get(player.serverLevel()).action(player,packet.data()); });
    }
}
