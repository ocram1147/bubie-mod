package com.bubie.network;

import com.bubie.Bubie;
import com.bubie.entity.Wardrobe;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.List;

/** Server to client: the outfits this player has found, by name. */
public record WardrobePayload(List<String> found) implements CustomPacketPayload {
    public static final Type<WardrobePayload> TYPE = new Type<>(Bubie.id("wardrobe"));
    public static final StreamCodec<ByteBuf, WardrobePayload> STREAM_CODEC =
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).map(WardrobePayload::new, WardrobePayload::found);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(WardrobePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> Wardrobe.applyClientSync(payload.found));
    }
}
