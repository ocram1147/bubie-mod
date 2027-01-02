package com.bubie.gametest;

import com.bubie.Bubie;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.Look;
import com.bubie.entity.Outfit;
import com.bubie.entity.OutfitSet;
import com.bubie.entity.Wardrobe;
import com.bubie.item.BubieItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.EnumSet;
import java.util.Set;

/** The abandoned Bubies and the outfits found on them. */
@GameTestHolder(Bubie.MOD_ID)
@PrefixGameTestTemplate(false)
public class WardrobeGameTests {
    /** What the abandoned Bubies in this many chests of one kind wear. */
    private static Set<Outfit> lost(GameTestHelper h, String table, int chests, Player opener) {
        LootTable loot = h.getLevel().getServer().reloadableRegistries().getLootTable(
                ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.withDefaultNamespace("chests/" + table)));
        LootParams params = new LootParams.Builder(h.getLevel())
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(h.absolutePos(BlockPos.ZERO)))
                .withOptionalParameter(LootContextParams.THIS_ENTITY, opener).create(LootContextParamSets.CHEST);
        Set<Outfit> worn = EnumSet.noneOf(Outfit.class);
        int count = 0;
        for (int i = 0; i < chests; i++) {
            for (ItemStack stack : loot.getRandomItems(params, i + 1L)) {
                if (!stack.is(Bubie.BUBIE_ITEM.get())) continue;
                count++;
                worn.add(Look.load(stack.get(DataComponents.CUSTOM_DATA).copyTag().getCompound("Bubie").getCompound("Look")).outfitType());
            }
        }
        h.assertTrue(count < chests / 10, "too common in " + table + ": " + count + " in " + chests);
        return worn;
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void abandonedBubiesWaitInTheirOwnChests(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(lost(h, "abandoned_mineshaft", 600, player).equals(EnumSet.of(Outfit.EXPLORER)), "the Explorer is in the mineshaft");
        h.assertTrue(lost(h, "desert_pyramid", 600, player).equals(EnumSet.of(Outfit.MUMMY)), "the Mummy is in the desert temple");
        for (String part : new String[]{"map", "supply", "treasure"}) {
            h.assertTrue(lost(h, "shipwreck_" + part, 600, player).equals(EnumSet.of(Outfit.PIRATE)), "the Pirate is in the shipwreck");
        }
        h.assertTrue(lost(h, "village/village_plains_house", 600, player).isEmpty(), "nobody is abandoned in a village");
        Wardrobe.find(player, Outfit.EXPLORER);
        h.assertTrue(lost(h, "abandoned_mineshaft", 600, player).isEmpty(), "no second one for who has the outfit");
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void switchingOnAnAbandonedBubieKeepsItsOutfit(GameTestHelper h) {
        BubieGameTests.floor(h, Blocks.STONE);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack stack = BubieItem.abandoned(Outfit.PIRATE, RandomSource.create(3));
        String name = stack.getHoverName().getString();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        h.assertTrue(!Wardrobe.unlocked(player, Outfit.PIRATE), "locked before");
        BlockPos floor = h.absolutePos(new BlockPos(5, 0, 5));
        stack.useOn(new UseOnContext(h.getLevel(), player, InteractionHand.MAIN_HAND, stack,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false)));
        BubieEntity bot = h.getEntities(Bubie.BUBIE_ENTITY.get()).stream().findFirst().orElse(null);
        h.assertTrue(bot != null && player.getUUID().equals(bot.getOwnerUUID()), "it is on, and the player's");
        h.assertTrue(bot.getSavedLook().outfitType() == Outfit.PIRATE && bot.getEnergy() == 0
                && bot.getCustomName().getString().equals(name), "dressed, out of battery and with its name");
        h.assertTrue(stack.isEmpty(), "the item is used up");
        h.assertTrue(Wardrobe.unlocked(player, Outfit.PIRATE) && !Wardrobe.unlocked(player, Outfit.MUMMY), "only its outfit is found");
        h.assertTrue(!Wardrobe.find(player, Outfit.PIRATE), "found once");

        // folded up and handed to a friend it is a Bubie like any other, not another find
        Player friend = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack folded = BubieItem.capture(bot);
        bot.discard();
        folded.useOn(new UseOnContext(h.getLevel(), friend, InteractionHand.MAIN_HAND, folded,
                new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false)));
        h.assertTrue(!Wardrobe.unlocked(friend, Outfit.PIRATE), "the friend did not find it");
        h.getEntities(Bubie.BUBIE_ENTITY.get()).forEach(BubieEntity::discard);
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void outfitsNotFoundStayOff(GameTestHelper h) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        Look worn = Look.DEFAULT.withOutfit(Outfit.BEE);
        Look got = Wardrobe.allowed(player, worn, worn.withShell(3).withOutfit(Outfit.MUMMY));
        h.assertTrue(got.outfitType() == Outfit.BEE && got.shell() == 3, "the outfit is refused, the colour is not");
        h.assertTrue(Wardrobe.allowed(player, worn.withOutfit(Outfit.MUMMY), worn.withOutfit(Outfit.MUMMY)).outfitType() == Outfit.MUMMY,
                "the one it came wearing stays on");
        Wardrobe.find(player, Outfit.MUMMY);
        h.assertTrue(Wardrobe.allowed(player, worn, worn.withOutfit(Outfit.MUMMY)).outfitType() == Outfit.MUMMY, "found, it can be worn");
        for (Outfit outfit : Outfit.values()) {
            h.assertTrue(outfit.set() == OutfitSet.EXPLORATION || Wardrobe.unlocked(player, outfit), outfit + " is free");
        }
        h.assertTrue(Wardrobe.unlocked(h.makeMockPlayer(GameType.CREATIVE), Outfit.EXPLORER), "creative has them all");
        h.succeed();
    }
}
