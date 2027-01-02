package com.bubie.network;

import com.bubie.Bubie;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.Mode;
import com.bubie.item.WirelessStationItem;
import com.bubie.job.BringOrder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.UUID;

public record RemoteRequest(UUID id, InteractionHand hand, int action, int value) implements CustomPacketPayload {
    public static final int READ = 0, RECALL = 1, START = 2, CANCEL = 3;
    public static final Type<RemoteRequest> TYPE = new Type<>(Bubie.id("remote_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RemoteRequest> CODEC = StreamCodec.of((b, p) -> {
        b.writeUUID(p.id);
        b.writeEnum(p.hand);
        b.writeVarInt(p.action);
        b.writeVarInt(p.value);
    }, b -> new RemoteRequest(b.readUUID(), b.readEnum(InteractionHand.class), b.readVarInt(), b.readVarInt()));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public CompoundTag apply(ServerPlayer player) {
        CompoundTag result = new CompoundTag();
        var held = player.getItemInHand(hand);
        if (!(held.getItem() instanceof WirelessStationItem)) return result;
        var link = WirelessStationItem.link(held);
        var level = player.serverLevel();
        if (link == null || !(level.getEntity(id) instanceof BubieEntity bot) || !bot.isAlive()
                || !bot.isOwnedBy(player) || !link.pos().equals(bot.getHome())
                || !link.dimension().location().toString().equals(bot.getHomeDimension())) return result;
        var stationLevel = player.server.getLevel(link.dimension());
        if (stationLevel == null || (stationLevel.isLoaded(link.pos())
                && !stationLevel.getBlockState(link.pos()).is(Bubie.STATION.get()))) return result;
        var order = bot.orders().bring;
        boolean busy = bot.runner().isDelivering();
        boolean far = bot.distanceToSqr(player) > 128 * 128;
        if (!busy && !player.isSpectator() && player.isAlive()) {
            switch (action) {
                case RECALL -> {
                    if (order.active()) {
                        if (!far) {
                            bot.setMode(Mode.WORK);
                            order.goBack();
                        }
                    } else {
                        bot.orders().pause();
                        bot.setMode(Mode.FOLLOW);
                        bot.activity.add("recall");
                    }
                }
                case START -> {
                    if (!far && !order.active() && order.supported() && !bot.jobLocked()
                            && bot.hasEnergy() && value == bot.getJob().ordinal()) bot.orders().edit(player, BringOrder.TOGGLE, 0);
                }
                case CANCEL -> { if (order.active()) order.cancel(); }
                case BringOrder.QUANTITY, BringOrder.RESOURCE -> {
                    if (!order.active()) order.edit(action, value);
                }
            }
        }
        result.putBoolean("ok", true);
        result.putInt("job", bot.getJob().ordinal());
        result.putInt("status", bot.getStatus().ordinal());
        result.putInt("look", bot.getLook().pack());
        result.putInt("face", bot.getFace().ordinal());
        result.putBoolean("busy", busy);
        result.putBoolean("far", far);
        result.putBoolean("locked", bot.jobLocked());
        result.putBoolean("energy", bot.hasEnergy());
        result.putBoolean("active", order.active());
        result.putBoolean("returning", order.returning());
        result.putBoolean("supported", order.supported());
        if (order.supported()) {
            result.putInt("qty", order.amount());
            result.putInt("sent", order.delivered());
            result.putInt("cargo", order.carried());
            result.putString("item", BuiltInRegistries.ITEM.getKey(order.icon()).toString());
        }
        result.putLong("time", level.getGameTime());
        bot.activity.save(result);
        return result;
    }

    public static void handle(RemoteRequest p, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player)
                PacketDistributor.sendToPlayer(player, new RemoteState(p.id, p.apply(player)));
        });
    }
}
