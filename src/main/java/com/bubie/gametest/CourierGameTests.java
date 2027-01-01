package com.bubie.gametest;

import com.bubie.Bubie;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.CourierMode;
import com.bubie.entity.JobType;
import com.bubie.entity.Mode;
import com.bubie.entity.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Courier's two modes: emptying the area into its chest (GATHER) and filing its chest into the area (SORT). */
@GameTestHolder(Bubie.MOD_ID)
@PrefixGameTestTemplate(false)
public class CourierGameTests {
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 700)
    public static void deliveryWithoutArea(GameTestHelper helper) { checkDelivery(helper, 0); }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 700)
    public static void refillDeficit(GameTestHelper helper) { checkDelivery(helper, 1); }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 700)
    public static void fullTarget(GameTestHelper helper) { checkDelivery(helper, 2); }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 700)
    public static void separateQuantities(GameTestHelper helper) { checkDelivery(helper, 3); }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 700)
    public static void separateStockTargets(GameTestHelper helper) { checkDelivery(helper, 4); }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 700)
    public static void specificBeforeTag(GameTestHelper helper) { checkDelivery(helper, 5); }

    private static void checkDelivery(GameTestHelper helper, int scenario) {
        BubieGameTests.floor(helper, Blocks.STONE);
        BlockPos a = new BlockPos(2, 1, 2), b = new BlockPos(10, 1, 2);
        helper.setBlock(a, Blocks.CHEST);
        helper.setBlock(b, Blocks.CHEST);
        ChestBlockEntity src = helper.getBlockEntity(a), dst = helper.getBlockEntity(b);
        src.setItem(0, new ItemStack(Items.DIRT, 12));
        src.setItem(1, new ItemStack(Items.COAL, 32));
        BubieEntity bot = helper.spawn(Bubie.BUBIE_ENTITY.get(), new BlockPos(4, 1, 2));
        bot.setEnergy(40000);
        bot.setJob(JobType.COURIER);
        bot.setCourierMode(CourierMode.DELIVERY);
        bot.setChest(helper.absolutePos(a));
        var rule = new net.minecraft.nbt.CompoundTag();
        rule.putLong("target", helper.absolutePos(b).asLong());
        rule.putString("dimension", bot.level().dimension().location().toString());
        rule.putBoolean("active", true);
        rule.putInt("amount", 17);
        if (scenario == 1) {
            dst.setItem(0, new ItemStack(Items.COAL, 10));
            rule.putInt("kind", 2);
        } else if (scenario == 2) {
            for (int i = 0; i < dst.getContainerSize(); i++) dst.setItem(i, new ItemStack(Items.DIRT, 64));
        }
        if (scenario >= 3) {
            rule.putBoolean("split", true);
            rule.putInt("amount0", 7);
            rule.putInt("amount1", 3);
            rule.put("slot1", new ItemStack(Items.DIRT).save(bot.registryAccess()));
            if (scenario == 4) {
                dst.setItem(0, new ItemStack(Items.COAL, 4));
                dst.setItem(1, new ItemStack(Items.DIRT, 2));
                rule.putInt("kind", 2);
            }
        }
        rule.putInt("filter", 1);
        rule.put("slot0", new ItemStack(Items.COAL).save(bot.registryAccess()));
        if (scenario == 5) {
            src.setItem(0, new ItemStack(Items.OAK_LOG, 12));
            src.setItem(1, new ItemStack(Items.BIRCH_LOG, 12));
            rule.put("slot0", new ItemStack(Items.SPRUCE_LOG).save(bot.registryAccess()));
            rule.putString("tag0", "minecraft:logs");
            rule.put("slot1", new ItemStack(Items.OAK_LOG).save(bot.registryAccess()));
        }
        var all = new net.minecraft.nbt.CompoundTag();
        all.put("COURIER", rule);
        bot.setOrderData(all);
        bot.setMode(Mode.WORK);
        helper.succeedWhen(() -> {
            if (scenario == 5) {
                helper.assertTrue(!bot.orders().data().getBoolean("active") && dst.countItem(Items.OAK_LOG) == 3
                        && dst.countItem(Items.BIRCH_LOG) == 7, "Specific sample did not take priority");
                return;
            }
            if (scenario >= 3) {
                boolean stock = scenario == 4;
                helper.assertTrue(stock ? bot.getStatus() == com.bubie.entity.Status.DONE
                        : !bot.orders().data().getBoolean("active"), "Waiting for both lines");
                helper.assertTrue(dst.countItem(Items.COAL) == 7 && dst.countItem(Items.DIRT) == 3
                        && src.countItem(Items.COAL) == (stock ? 29 : 25)
                        && src.countItem(Items.DIRT) == (stock ? 11 : 9), "Wrong per-item totals");
                return;
            }
            if (scenario == 2) {
                helper.assertTrue(bot.getStatus() == com.bubie.entity.Status.CHEST_FULL
                        && src.countItem(Items.COAL) == 32 && !bot.hasStoredItems(), "Pulled into full route");
                return;
            }
            if (scenario == 1) {
                helper.assertTrue(bot.getStatus() == com.bubie.entity.Status.DONE && dst.countItem(Items.COAL) == 17
                        && src.countItem(Items.COAL) == 25, "Missed stock target");
                return;
            }
            helper.assertTrue(!bot.orders().data().getBoolean("active"), "Still working");
            helper.assertTrue(dst.countItem(Items.COAL) == 17 && src.countItem(Items.COAL) == 15
                    && src.countItem(Items.DIRT) == 12, "Wrong cargo");
        });
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void collectorFiltersAreLocal(GameTestHelper helper) {
        BubieEntity bot = helper.spawn(Bubie.BUBIE_ENTITY.get(), new BlockPos(4, 1, 2));
        bot.setJob(JobType.COLLECTOR);
        var rule = new net.minecraft.nbt.CompoundTag();
        rule.putInt("filter", 1);
        rule.put("slot0", new ItemStack(Items.OAK_LOG).save(bot.registryAccess()));
        rule.putString("tag0", "minecraft:logs");
        var all = new net.minecraft.nbt.CompoundTag();
        all.put("COLLECTOR", rule);
        bot.setOrderData(all);
        helper.assertTrue(bot.orders().acceptDrop(new ItemStack(Items.BIRCH_LOG)), "Log tag missed");
        helper.assertTrue(!bot.orders().acceptDrop(new ItemStack(Items.OAK_PLANKS)), "Planks matched logs");
        bot.setJob(JobType.GUARD);
        helper.assertTrue(bot.orders().acceptDrop(new ItemStack(Items.OAK_PLANKS)), "Filter leaked");
        helper.succeed();
    }


    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 2400)
    public static void courierSortsIntoFramedMatchingAndEmptyChests(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        BlockPos source = new BlockPos(2, 1, 2);
        BlockPos framed = new BlockPos(11, 1, 2);
        BlockPos holds = new BlockPos(11, 1, 7);
        BlockPos empty = new BlockPos(11, 1, 12);
        helper.setBlock(source, Blocks.CHEST);
        helper.setBlock(framed, Blocks.CHEST);
        helper.setBlock(holds, Blocks.CHEST);
        helper.setBlock(empty, Blocks.CHEST);
        // the framed chest asks for iron; the second one already holds wood; the third is empty
        ChestBlockEntity src = helper.getBlockEntity(source);
        src.setItem(0, new ItemStack(Items.COAL, 16));
        src.setItem(1, new ItemStack(Items.IRON_INGOT, 16));
        src.setItem(2, new ItemStack(Items.OAK_LOG, 16));
        ChestBlockEntity holdsChest = helper.getBlockEntity(holds);
        holdsChest.setItem(0, new ItemStack(Items.OAK_LOG, 1));
        // a frame sits in the block in front of what it hangs on, facing away from it
        ItemFrame frame = new ItemFrame(helper.getLevel(), helper.absolutePos(framed).above(), Direction.UP);
        frame.setItem(new ItemStack(Items.IRON_INGOT));
        helper.getLevel().addFreshEntity(frame);

        BubieEntity bubie = helper.spawn(Bubie.BUBIE_ENTITY.get(), new BlockPos(6, 1, 6));
        bubie.setEnergy(40000);
        bubie.setJob(JobType.COURIER);
        bubie.setCourierMode(CourierMode.SORT);
        bubie.setChest(helper.absolutePos(source));
        bubie.setArea(WorkArea.of(helper.absolutePos(new BlockPos(1, 1, 1)), helper.absolutePos(new BlockPos(13, 4, 14))));
        bubie.setMode(Mode.WORK);

        helper.succeedWhen(() -> {
            int iron = BubieGameTests.inChestAt(helper, framed, Items.IRON_INGOT);
            int wood = BubieGameTests.inChestAt(helper, holds, Items.OAK_LOG);
            int coal = BubieGameTests.inChestAt(helper, empty, Items.COAL);
            String where = "; " + bubie.getStatus() + " at " + helper.relativePos(bubie.blockPosition()) + ", carrying "
                    + bubie.storage().getItem(0);
            helper.assertTrue(iron == 16, "iron filed into the chest with the iron frame, it has " + iron + where);
            helper.assertTrue(wood == 17, "wood joined the chest that already had wood, it has " + wood + where);
            helper.assertTrue(coal == 16, "coal went to the empty chest, it has " + coal + where);
        });
    }

    /** GATHER still works: the containers of the area are emptied into the Courier's own chest. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 1600)
    public static void courierGathersIntoItsOwnChest(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        BlockPos source = new BlockPos(11, 1, 11);
        helper.setBlock(source, Blocks.CHEST);
        ChestBlockEntity src = helper.getBlockEntity(source);
        src.setItem(0, new ItemStack(Items.COAL, 7));
        BubieEntity bubie = helper.spawn(Bubie.BUBIE_ENTITY.get(), new BlockPos(6, 1, 6));
        bubie.setEnergy(40000);
        bubie.setJob(JobType.COURIER); // GATHER is the default
        bubie.setChest(helper.absolutePos(BubieGameTests.CHEST));
        helper.setBlock(BubieGameTests.CHEST, Blocks.CHEST);
        bubie.setArea(WorkArea.of(helper.absolutePos(new BlockPos(1, 1, 1)), helper.absolutePos(new BlockPos(13, 4, 14))));
        bubie.setMode(Mode.WORK);
        helper.succeedWhen(() -> helper.assertTrue(BubieGameTests.inChest(helper, Items.COAL) == 7,
                "coal in its own chest, it has " + BubieGameTests.inChest(helper, Items.COAL) + "; " + bubie.getStatus()));
    }

    /** A chest with two Item Frames accepts both items, and a full framed chest is skipped for the next valid chest. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 2400)
    public static void courierSortsMultiFrameAndSkipsFullChests(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        BlockPos source = new BlockPos(2, 1, 2);
        BlockPos fullIron = new BlockPos(11, 1, 2);
        BlockPos multi = new BlockPos(11, 1, 7);
        helper.setBlock(source, Blocks.CHEST);
        helper.setBlock(fullIron, Blocks.CHEST);
        helper.setBlock(multi, Blocks.CHEST);

        // fill fullIron completely with stone so iron cannot fit there
        ChestBlockEntity full = helper.getBlockEntity(fullIron);
        for (int i = 0; i < full.getContainerSize(); i++) full.setItem(i, new ItemStack(Items.STONE, 64));
        ItemFrame fullFrame = new ItemFrame(helper.getLevel(), helper.absolutePos(fullIron).above(), Direction.UP);
        fullFrame.setItem(new ItemStack(Items.IRON_INGOT));
        helper.getLevel().addFreshEntity(fullFrame);

        // multi has BOTH an iron frame (top) and a gold frame (west)
        ItemFrame ironFrame = new ItemFrame(helper.getLevel(), helper.absolutePos(multi).above(), Direction.UP);
        ironFrame.setItem(new ItemStack(Items.IRON_INGOT));
        helper.getLevel().addFreshEntity(ironFrame);
        ItemFrame goldFrame = new ItemFrame(helper.getLevel(), helper.absolutePos(multi).west(), Direction.WEST);
        goldFrame.setItem(new ItemStack(Items.GOLD_INGOT));
        helper.getLevel().addFreshEntity(goldFrame);

        ChestBlockEntity src = helper.getBlockEntity(source);
        src.setItem(0, new ItemStack(Items.IRON_INGOT, 8));
        src.setItem(1, new ItemStack(Items.GOLD_INGOT, 8));

        BubieEntity bubie = helper.spawn(Bubie.BUBIE_ENTITY.get(), new BlockPos(6, 1, 6));
        bubie.setEnergy(40000);
        bubie.setJob(JobType.COURIER);
        bubie.setCourierMode(CourierMode.SORT);
        bubie.setChest(helper.absolutePos(source));
        bubie.setArea(WorkArea.of(helper.absolutePos(new BlockPos(1, 1, 1)), helper.absolutePos(new BlockPos(13, 4, 14))));
        bubie.setMode(Mode.WORK);

        helper.succeedWhen(() -> {
            int iron = BubieGameTests.inChestAt(helper, multi, Items.IRON_INGOT);
            int gold = BubieGameTests.inChestAt(helper, multi, Items.GOLD_INGOT);
            helper.assertTrue(iron == 8 && gold == 8,
                    "both iron (" + iron + ") and gold (" + gold + ") filed into multi-frame chest; status=" + bubie.getStatus());
        });
    }

    /** A furnace never takes its output back, so only what fits may leave it. */
    @GameTest(template = BubieGameTests.FIELD)
    public static void nearlyFullCourierLosesNothing(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        BlockPos store = new BlockPos(2, 1, 3), shop = new BlockPos(12, 1, 3);
        helper.setBlock(store, Blocks.FURNACE);
        helper.setBlock(shop, Blocks.CHEST);
        net.minecraft.world.level.block.entity.FurnaceBlockEntity furnace = helper.getBlockEntity(store);
        for (CourierMode mode : new CourierMode[] {CourierMode.GATHER, CourierMode.SORT}) {
            furnace.setItem(2, new ItemStack(Items.IRON_INGOT, 64));
            BubieEntity bot = helper.spawn(Bubie.BUBIE_ENTITY.get(), new BlockPos(4, 1, 3));
            bot.setJob(JobType.COURIER);
            bot.setCourierMode(mode);
            bot.setChest(helper.absolutePos(mode == CourierMode.SORT ? store : shop));
            for (int i = 0; i < bot.getUnlockedSlots(); i++) bot.storage().setItem(i, new ItemStack(Items.DIRT, 64));
            bot.storage().setItem(0, new ItemStack(Items.IRON_INGOT, 54));
            var job = new com.bubie.job.CourierJob(bot, WorkArea.of(helper.absolutePos(new BlockPos(1, 1, 1)),
                    helper.absolutePos(new BlockPos(13, 2, 5))));
            for (int i = 0; i < 20 && mode == CourierMode.SORT; i++) job.next(bot.runner());
            BlockPos at = helper.absolutePos(store);
            boolean took = job.perform(helper.getLevel(), at, helper.getLevel().getBlockState(at), ItemStack.EMPTY);
            int carried = bot.count(Items.IRON_INGOT), left = furnace.getItem(2).getCount();
            helper.assertTrue(took && carried == 64 && left == 54, mode + ": carries " + carried + ", furnace keeps " + left);
            bot.discard();
        }
        helper.succeed();
    }
}
