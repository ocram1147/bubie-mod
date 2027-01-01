package com.bubie.network;

import com.bubie.Bubie;
import com.bubie.menu.BubieMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Recipe viewers supply only a registry key. Never deserialize client-provided item components. */
public record FilterDrop(int menuId, int entityId, int job, int slot, ResourceLocation item) implements CustomPacketPayload {
    public static final Type<FilterDrop> TYPE = new Type<>(Bubie.id("filter_drop"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FilterDrop> CODEC = StreamCodec.of((b, p) -> {
        b.writeVarInt(p.menuId);
        b.writeVarInt(p.entityId);
        b.writeVarInt(p.job);
        b.writeVarInt(p.slot);
        b.writeResourceLocation(p.item);
    }, b -> new FilterDrop(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readResourceLocation()));

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public void apply(net.minecraft.world.entity.player.Player player) {
        if (!(player.containerMenu instanceof BubieMenu menu) || menu.containerId != menuId || !menu.stillValid(player)) return;
        var bot = menu.bubie();
        if (bot == null || bot.getId() != entityId || !bot.isOwnedBy(player) || job != bot.getJob().ordinal()) return;
        BuiltInRegistries.ITEM.getOptional(item).ifPresent(type -> bot.orders().setSample(slot, type.getDefaultInstance()));
    }

    public static void handle(FilterDrop p, IPayloadContext context) {
        context.enqueueWork(() -> p.apply(context.player()));
    }
}
