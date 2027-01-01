package com.bubie.data;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Who lets whose Bubies put items in their inventory. A Bubie may deliver to any player, but a player who is not its
 * owner (nor allowed to command it) is asked once, in chat, and nothing reaches them before they accept. Saved with
 * the world; {@code /bubie decline <owner>} takes the permission back.
 */
public class DeliveryConsent extends SavedData {
    private static final String NAME = "bubie_delivery_consent";
    /** A question to the same player about the same owner at most this often, in ticks. */
    private static final long ASK_EVERY = 1200;

    private final Map<UUID, Set<UUID>> acceptedBy = new HashMap<>();
    // not saved: answers and questions of this session
    private final Set<String> declined = new HashSet<>();
    private final Map<String, Long> asked = new HashMap<>();

    public static DeliveryConsent get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(DeliveryConsent::new, DeliveryConsent::load), NAME);
    }

    private static String pair(UUID recipient, UUID owner) {
        return recipient + ">" + owner;
    }

    public boolean allows(UUID recipient, UUID owner) {
        return recipient.equals(owner) || acceptedBy.getOrDefault(recipient, Set.of()).contains(owner);
    }

    public boolean declined(UUID recipient, UUID owner) {
        return declined.contains(pair(recipient, owner));
    }

    public void accept(UUID recipient, UUID owner) {
        declined.remove(pair(recipient, owner));
        if (acceptedBy.computeIfAbsent(recipient, k -> new HashSet<>()).add(owner)) setDirty();
    }

    public void decline(UUID recipient, UUID owner) {
        declined.add(pair(recipient, owner));
        Set<UUID> owners = acceptedBy.get(recipient);
        if (owners != null && owners.remove(owner)) setDirty();
    }

    /** The owner starts an order again: a "no" from before no longer pauses it, and the recipient may be asked again. */
    public void retry(UUID recipient, UUID owner) {
        declined.remove(pair(recipient, owner));
    }

    /** Asks the recipient in chat, with Accept and Decline to click. Does nothing if they were asked a moment ago. */
    public void ask(ServerPlayer recipient, UUID owner, String ownerName, long now) {
        Long last = asked.get(pair(recipient.getUUID(), owner));
        if (ownerName.isEmpty() || last != null && now - last < ASK_EVERY) return;
        asked.put(pair(recipient.getUUID(), owner), now);
        MutableComponent accept = Component.translatable("bubie.message.consent.accept").withStyle(style -> style
                .withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/bubie accept " + ownerName)));
        MutableComponent decline = Component.translatable("bubie.message.consent.decline").withStyle(style -> style
                .withColor(ChatFormatting.RED).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/bubie decline " + ownerName)));
        recipient.sendSystemMessage(Component.translatable("bubie.message.consent.ask", ownerName)
                .append(" ").append(accept).append(" ").append(decline));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        acceptedBy.forEach((recipient, owners) -> {
            if (owners.isEmpty()) return;
            CompoundTag entry = new CompoundTag();
            entry.putUUID("recipient", recipient);
            ListTag from = new ListTag();
            for (UUID owner : owners) from.add(NbtUtils.createUUID(owner));
            entry.put("owners", from);
            list.add(entry);
        });
        tag.put("accepted", list);
        return tag;
    }

    private static DeliveryConsent load(CompoundTag tag, HolderLookup.Provider registries) {
        DeliveryConsent data = new DeliveryConsent();
        for (Tag t : tag.getList("accepted", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) t;
            Set<UUID> owners = new HashSet<>();
            for (Tag o : entry.getList("owners", Tag.TAG_INT_ARRAY)) owners.add(NbtUtils.loadUUID(o));
            data.acceptedBy.put(entry.getUUID("recipient"), owners);
        }
        return data;
    }
}
