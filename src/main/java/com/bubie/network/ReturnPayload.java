package com.bubie.network;

import com.bubie.Bubie;
import com.bubie.entity.BubieEntity;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import com.bubie.BubieConfig;
import net.neoforged.neoforge.common.Tags;
import net.minecraft.world.item.Item;
import java.util.HashMap;
import java.util.function.ToIntFunction;
import java.util.UUID;

/** Snapshot taken at departure. The sender may be outside the owner's tracking range. */
public record ReturnPayload(UUID sender, String name, int look, int face, ItemStack icon, int count, boolean mixed, boolean delivered,
                            int kind, String other, int done, int goal)
        implements CustomPacketPayload {
    /**
     * What the toast is about: {@link #PLAIN} is a trip home or a hand-over to the owner; {@link #TO_PLAYER} tells the
     * owner who got it and {@link #RECEIVED} tells that player who sent it ({@code other} is the other player's name);
     * the next four say why a delivery to a player is waiting, and {@link #ON_THE_WAY} tells the player who
     * will get it that it left, with {@code done} the seconds it will take. Otherwise {@code done} of {@code goal} is the order so far, 0 for none.
     */
    public static final int PLAIN = 0, TO_PLAYER = 1, RECEIVED = 2, FULL = 3, AWAY = 4, CONSENT = 5, DECLINED = 6, ON_THE_WAY = 7;

    public ReturnPayload(UUID sender, String name, int look, int face, ItemStack icon, int count, boolean mixed, boolean delivered) {
        this(sender, name, look, face, icon, count, mixed, delivered, PLAIN, "", 0, 0);
    }

    public boolean waiting() {
        return kind >= FULL && kind <= DECLINED;
    }

    public static final Type<ReturnPayload> TYPE = new Type<>(Bubie.id("returning"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ReturnPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeUUID(p.sender);
        buf.writeUtf(p.name, 128);
        buf.writeInt(p.look);
        buf.writeVarInt(p.face);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, p.icon);
        buf.writeVarInt(p.count);
        buf.writeBoolean(p.mixed);
        buf.writeBoolean(p.delivered);
        buf.writeVarInt(p.kind);
        buf.writeUtf(p.other, 64);
        buf.writeVarInt(p.done);
        buf.writeVarInt(p.goal);
    }, buf -> new ReturnPayload(buf.readUUID(), buf.readUtf(128), buf.readInt(), buf.readVarInt(),
            ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(),
            buf.readVarInt(), buf.readUtf(64), buf.readVarInt(), buf.readVarInt()));

    /** Count matching stacks without modifying the inventory or combining distinct item variants. */
    public static ReturnPayload snapshot(BubieEntity robot, ToIntFunction<ItemStack> reserve) {
        var kept = new HashMap<Item, Integer>();
        ItemStack fuel = robot.extra().getItem(BubieEntity.FUEL_SLOT);
        int fuelSpace = BubieConfig.REQUIRE_ENERGY.get() ? Math.max(0, 16 - fuel.getCount()) : 0;
        ItemStack icon = ItemStack.EMPTY;
        int count = 0;
        boolean mixed = false;
        for (int i = 0; i < BubieEntity.STORAGE_SLOTS; i++) {
            ItemStack stack = robot.storage().getItem(i);
            if (stack.isEmpty()) continue;
            int amount = stack.getCount();
            if (fuelSpace > 0 && stack.is(Tags.Items.DUSTS_REDSTONE)
                    && (fuel.isEmpty() || ItemStack.isSameItemSameComponents(stack, fuel))) {
                int refuel = Math.min(fuelSpace, amount);
                if (fuel.isEmpty()) fuel = stack;
                fuelSpace -= refuel;
                amount -= refuel;
            }
            int remaining = Math.max(0, reserve.applyAsInt(stack) - kept.getOrDefault(stack.getItem(), 0));
            int reserved = Math.min(amount, remaining);
            kept.merge(stack.getItem(), reserved, Integer::sum);
            amount -= reserved;
            if (amount == 0) continue;
            if (icon.isEmpty()) icon = stack.copyWithCount(1);
            if (ItemStack.isSameItemSameComponents(icon, stack)) count += amount;
            else mixed = true;
        }
        if (icon.isEmpty()) return null;
        String name = robot.hasCustomName() ? robot.getName().getString() : "";
        return new ReturnPayload(robot.getUUID(), name.substring(0, Math.min(128, name.length())),
                robot.getLook().pack(), robot.getFace().ordinal(), icon, count, mixed, false);
    }

    public static ReturnPayload delivered(BubieEntity robot, ItemStack icon, int count) {
        String name = robot.hasCustomName() ? robot.getName().getString() : "";
        return new ReturnPayload(robot.getUUID(), name.substring(0, Math.min(128, name.length())),
                robot.getLook().pack(), robot.getFace().ordinal(), icon, count, false, true);
    }

    public static ReturnPayload onTheWay(BubieEntity robot, ItemStack icon, int count, boolean mixed, int seconds) {
        ReturnPayload base = delivered(robot, icon, count);
        return new ReturnPayload(base.sender, base.name, base.look, base.face, icon, count, mixed, false, ON_THE_WAY, "", seconds, 0);
    }

    /** A delivery to or from another player, or the reason one is waiting (see the kinds above). */
    public static ReturnPayload player(BubieEntity robot, int kind, String other, ItemStack icon, int count, int done, int goal) {
        ReturnPayload base = delivered(robot, icon, count);
        return new ReturnPayload(base.sender, base.name, base.look, base.face, icon, count, false, kind <= RECEIVED,
                kind, other.substring(0, Math.min(64, other.length())), Math.max(0, done), Math.max(0, goal));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ReturnPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> com.bubie.client.ReturnToast.show(payload));
    }
}
