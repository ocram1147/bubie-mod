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
    private static final net.neoforged.neoforge.fluids.FluidType WATER = net.neoforged.neoforge.common.NeoForgeMod.WATER_TYPE.value();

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
        h.assertTrue(count == 0 || Math.abs(count - chests / 2) < chests / 10, "about half the chests of " + table + ": " + count + " in " + chests);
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
        for (String size : new String[]{"small", "big"}) {
            h.assertTrue(lost(h, "underwater_ruin_" + size, 600, player).equals(EnumSet.of(Outfit.DIVER)), "the Diver is in the ocean ruins");
        }
        h.assertTrue(lost(h, "jungle_temple", 600, player).equals(EnumSet.of(Outfit.NINJA)), "the Ninja is in the jungle temple");
        h.assertTrue(lost(h, "ancient_city", 1500, player).equals(EnumSet.of(Outfit.WARDEN)), "the Warden is in the ancient city");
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
    public static void diverLendsItsAir(GameTestHelper h) {
        for (int x = 2; x <= 4; x++) for (int z = 2; z <= 4; z++) for (int y = 1; y <= 3; y++) {
            h.setBlock(new BlockPos(x, y, z), x == 3 && z == 3 ? Blocks.WATER : Blocks.GLASS);
        }
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        BubieEntity bot = Bubie.BUBIE_ENTITY.get().create(h.getLevel());
        bot.setLook(Look.DEFAULT.withOutfit(Outfit.DIVER));
        h.assertTrue(!bot.canDrownInFluidType(WATER), "the Diver does not drown");
        bot.setEnergy(1000);
        carry(player, bot);
        Vec3 dry = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(7, 1, 7)));
        player.setPos(dry);
        player.baseTick();
        h.assertTrue(!com.bubie.entity.BubieBackpack.tryDiverAir(player), "nothing to do on dry land");
        h.runAfterDelay(5, () -> {
            player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 1, 3))));
            player.baseTick();
            player.baseTick();
            h.assertTrue(player.isUnderWater(), "the player is underwater");
            h.assertTrue(com.bubie.entity.BubieBackpack.tryDiverAir(player)
                    && player.hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING), "it breathes with the Diver on its back");
            h.assertTrue(player.getData(com.bubie.entity.BubieBackpack.ATTACHMENT).getInt("Energy") < 1000, "for some battery");
            player.removeAllEffects();
            bot.setEnergy(0);
            carry(player, bot);
            h.assertTrue(!com.bubie.entity.BubieBackpack.tryDiverAir(player), "not with a flat battery");
            bot.setEnergy(1000);
            bot.setLook(Look.DEFAULT.withOutfit(Outfit.BEE));
            carry(player, bot);
            h.assertTrue(!com.bubie.entity.BubieBackpack.tryDiverAir(player) && bot.canDrownInFluidType(WATER), "nor in another outfit");
            h.succeed();
        });
    }

    private static void carry(Player player, BubieEntity bot) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        bot.writeBubieData(tag);
        player.setData(com.bubie.entity.BubieBackpack.ATTACHMENT, tag);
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
