package com.bubie.network;

import com.bubie.Bubie;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.UUID;

public record RemoteState(UUID id, CompoundTag data) implements CustomPacketPayload {
    public static final Type<RemoteState> TYPE = new Type<>(Bubie.id("remote_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RemoteState> CODEC = StreamCodec.of((b, p) -> {
        b.writeUUID(p.id);
        b.writeNbt(p.data);
    }, b -> new RemoteState(b.readUUID(), b.readNbt()));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(RemoteState p, IPayloadContext context) {
        context.enqueueWork(() -> com.bubie.client.RemoteScreen.receive(p));
    }
}
