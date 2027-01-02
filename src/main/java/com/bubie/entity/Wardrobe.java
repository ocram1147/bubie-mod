package com.bubie.entity;

import com.bubie.Bubie;
import com.bubie.BubieConfig;
import com.bubie.BubieTriggers;
import com.bubie.network.WardrobePayload;
import com.mojang.serialization.Codec;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The outfits a player found on abandoned Bubies. Only the {@link OutfitSet#EXPLORATION} ones have to be found; every
 * other outfit is free. Kept by name on the player, in each world, and through death.
 */
public final class Wardrobe {
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<List<String>>> ATTACHMENT =
            BubieBackpack.ATTACHMENTS.register("wardrobe", () -> AttachmentType.<List<String>>builder(() -> List.of())
                    .serialize(Codec.STRING.listOf())
                    .copyOnDeath()
                    .build());

    /** Client: what this player found, as the server last told it. */
    private static Set<String> clientFound = Set.of();

    private Wardrobe() {
    }

    public static void applyClientSync(List<String> found) {
        clientFound = Set.copyOf(found);
    }

    /** Whether this player may dress a Bubie in it. On the client only asked about the local player. */
    public static boolean unlocked(Player player, Outfit outfit) {
        if (outfit.set() != OutfitSet.EXPLORATION || player.isCreative() || BubieConfig.UNLOCK_ALL_OUTFITS.get()) return true;
        return player.level().isClientSide ? clientFound.contains(outfit.id()) : found(player, outfit);
    }

    /** Server: whether this player found it, whatever the game mode. */
    public static boolean found(Player player, Outfit outfit) {
        return player.getData(ATTACHMENT).contains(outfit.id());
    }

    /** The look the server accepts: an outfit not found yet stays off, unless this Bubie is already wearing it. */
    public static Look allowed(Player player, Look worn, Look wanted) {
        return wanted.outfit() == worn.outfit() || unlocked(player, wanted.outfitType()) ? wanted : wanted.withOutfit(worn.outfit());
    }

    /** Puts an outfit in the wardrobe for good; false when it was there already. */
    public static boolean find(Player player, Outfit outfit) {
        List<String> found = player.getData(ATTACHMENT);
        if (outfit.set() != OutfitSet.EXPLORATION || found.contains(outfit.id())) return false;
        List<String> next = new ArrayList<>(found);
        next.add(outfit.id());
        player.setData(ATTACHMENT, List.copyOf(next));
        int total = Outfit.of(OutfitSet.EXPLORATION).length;
        player.displayClientMessage(Component.translatable("bubie.message.outfit_found",
                Component.translatable("bubie.outfit." + outfit.id()), next.size(), total), false);
        if (player instanceof ServerPlayer server) {
            sync(server);
            BubieTriggers.grant(server, "found_outfit");
            if (next.size() >= total) BubieTriggers.grant(server, "found_all_outfits");
        }
        return true;
    }

    public static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new WardrobePayload(player.getData(ATTACHMENT)));
    }
}
