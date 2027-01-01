package com.bubie.network;

import com.bubie.Bubie;
import com.bubie.entity.BubieEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Samples are read from server slots. */
public record OrderPayload(int entityId, int job, int action, int value) implements CustomPacketPayload {
    public static final Type<OrderPayload> TYPE = new Type<>(Bubie.id("order"));
    public static final StreamCodec<ByteBuf, OrderPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, OrderPayload::entityId,
            ByteBufCodecs.VAR_INT, OrderPayload::job, ByteBufCodecs.VAR_INT, OrderPayload::action,
            ByteBufCodecs.VAR_INT, OrderPayload::value,
            OrderPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(OrderPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (!(player.level().getEntity(payload.entityId()) instanceof BubieEntity bubie)) return;
            if (!bubie.canCommand(player) || bubie.distanceToSqr(player) > 12 * 12) return;
            if (player.containerMenu instanceof com.bubie.menu.BubieMenu menu && menu.bubie() == bubie
                    && bubie.getJob().ordinal() == payload.job && bubie.isOwnedBy(player))
                bubie.orders().edit((net.minecraft.server.level.ServerPlayer) player, payload.action, payload.value);
        });
    }
}
