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
                helper.assertTrue(bot.getStatus() == com.bubie.entity.Status.TARGET_FULL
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

    // ------------------------------------------------------------------ the sawmill: a chest kept at 256 logs

    private static final BlockPos STORE = new BlockPos(2, 1, 3), SHOP = new BlockPos(12, 1, 3);

    private static ChestBlockEntity chest(GameTestHelper helper, BlockPos pos, int logs) {
        helper.setBlock(pos, Blocks.CHEST);
        ChestBlockEntity chest = helper.getBlockEntity(pos);
        fill(chest, logs);
        return chest;
    }

    /** The whole contents become this many oak logs. */
    private static void fill(ChestBlockEntity chest, int logs) {
        chest.clearContent();
        for (int i = 0; logs > 0; i++, logs -= 64) chest.setItem(i, new ItemStack(Items.OAK_LOG, Math.min(64, logs)));
    }

    /** A Courier that keeps the destination at 256 oak logs; min is the restart threshold, 0 for none. */
    private static BubieEntity stocker(GameTestHelper helper, BlockPos at, BlockPos dest, int min) {
        BubieEntity bot = helper.spawn(Bubie.BUBIE_ENTITY.get(), at);
        bot.setEnergy(40000);
        bot.setJob(JobType.COURIER);
        bot.setCourierMode(CourierMode.DELIVERY);
        bot.setChest(helper.absolutePos(STORE));
        var rule = new net.minecraft.nbt.CompoundTag();
        rule.putLong("target", helper.absolutePos(dest).asLong());
        rule.putString("dimension", bot.level().dimension().location().toString());
        rule.putBoolean("active", true);
        rule.putInt("kind", 2);
        rule.putInt("amount", 256);
        if (min > 0) rule.putInt("min", min);
        rule.putInt("filter", 1);
        rule.put("slot0", new ItemStack(Items.OAK_LOG).save(bot.registryAccess()));
        setRule(bot, rule);
        bot.setMode(Mode.WORK);
        return bot;
    }

    /** Couriers sharing one chest that somebody keeps emptying. */
    static java.util.List<BubieEntity> crowd(GameTestHelper helper, int count) {
        chest(helper, STORE, 64 * 27);
        ChestBlockEntity dst = chest(helper, SHOP, 200);
        helper.onEachTick(() -> {
            if (helper.getTick() % 100 == 0) fill(dst, 200);
        });
        var bots = new java.util.ArrayList<BubieEntity>();
        for (int i = 0; i < count; i++) bots.add(stocker(helper, new BlockPos(2 + i, 1, 6 + i % 3 * 2), SHOP, 0));
        return bots;
    }

    /** A Courier with a long way to go: for tests of what may not disturb it. */
    static BubieEntity busyCourier(GameTestHelper helper, BlockPos at) {
        chest(helper, STORE, 256);
        chest(helper, SHOP, 0);
        return stocker(helper, at, SHOP, 0);
    }

    private static void setRule(BubieEntity bot, net.minecraft.nbt.CompoundTag rule) {
        var all = new net.minecraft.nbt.CompoundTag();
        all.put("COURIER", rule);
        bot.setOrderData(all);
    }

    private static void logs(GameTestHelper helper, net.minecraft.world.Container box, int expected, String what) {
        int n = box.countItem(Items.OAK_LOG);
        helper.assertTrue(n == expected, what + " should hold " + expected + " logs, it has " + n);
    }

    private static void carries(GameTestHelper helper, BubieEntity bot, int expected) {
        int n = bot.count(Items.OAK_LOG);
        helper.assertTrue(n == expected, "should carry " + expected + " logs, it has " + n + "; " + bot.getStatus());
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 1200)
    public static void stockRefillsWhatIsTaken(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        ChestBlockEntity src = chest(helper, STORE, 128), dst = chest(helper, SHOP, 200);
        BubieEntity bot = stocker(helper, new BlockPos(4, 1, 3), SHOP, 0);
        helper.startSequence().thenWaitUntil(() -> logs(helper, dst, 256, "shop"))
                .thenExecute(() -> logs(helper, src, 72, "store"))
                .thenExecute(() -> dst.removeItem(0, 32))
                .thenWaitUntil(() -> logs(helper, dst, 256, "shop"))
                .thenExecuteAfter(60, () -> {
                    logs(helper, src, 40, "store");
                    carries(helper, bot, 0);
                    helper.assertTrue(bot.orders().data().getBoolean("active"), "The standing order ended");
                }).thenSucceed();
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 400)
    public static void stockAboveTargetIsLeftAlone(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        ChestBlockEntity src = chest(helper, STORE, 64), dst = chest(helper, SHOP, 300);
        BubieEntity bot = stocker(helper, new BlockPos(4, 1, 3), SHOP, 0);
        helper.runAfterDelay(120, () -> {
            logs(helper, src, 64, "store");
            logs(helper, dst, 300, "shop");
            carries(helper, bot, 0);
            helper.assertTrue(bot.getStatus() == com.bubie.entity.Status.DONE, "Not waiting: " + bot.getStatus());
            helper.succeed();
        });
    }

    /** Each one points at a different half of the same double chest. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 1200)
    public static void twoCouriersShareOneDeficit(GameTestHelper helper) { shareDeficit(helper, false, true); }

    /** Both set out from the store at the same time. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 1200)
    public static void twoCouriersFetchOneDeficit(GameTestHelper helper) { shareDeficit(helper, false, false); }

    /** One asks for any log, the other for oak: an oak log on its way counts for both. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 1200)
    public static void overlappingFiltersShareOneDeficit(GameTestHelper helper) { shareDeficit(helper, true, true); }

    private static void shareDeficit(GameTestHelper helper, boolean tag, boolean onItsWay) {
        BubieGameTests.floor(helper, Blocks.STONE);
        ChestBlockEntity src = chest(helper, STORE, 192);
        BlockPos other = SHOP.east();
        var half = Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.NORTH);
        var type = net.minecraft.world.level.block.ChestBlock.TYPE;
        helper.setBlock(SHOP, half.setValue(type, net.minecraft.world.level.block.state.properties.ChestType.LEFT));
        helper.setBlock(other, half.setValue(type, net.minecraft.world.level.block.state.properties.ChestType.RIGHT));
        ChestBlockEntity left = helper.getBlockEntity(SHOP), right = helper.getBlockEntity(other);
        fill(left, 100);
        fill(right, 100);
        // one may be on its way with the whole deficit already, while the other stands right next to the store
        BubieEntity a = stocker(helper, onItsWay ? new BlockPos(2, 1, 13) : new BlockPos(3, 1, 2), SHOP, 0);
        BubieEntity b = stocker(helper, new BlockPos(3, 1, 4), other, 0);
        if (onItsWay) a.storage().setItem(0, new ItemStack(Items.OAK_LOG, 56));
        if (tag) {
            var rule = a.orders().data().copy();
            rule.putString("tag0", "minecraft:logs");
            setRule(a, rule);
        }
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(
                        left.countItem(Items.OAK_LOG) + right.countItem(Items.OAK_LOG) == 256, "Not filled yet"))
                .thenExecuteAfter(100, () -> {
                    logs(helper, src, onItsWay ? 192 : 136, "store");
                    carries(helper, a, 0);
                    carries(helper, b, 0);
                }).thenSucceed();
    }

    /** Cargo that is not coming any more does not keep the others waiting. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 1200)
    public static void strandedCargoReservesNothing(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        ChestBlockEntity src = chest(helper, STORE, 128), dst = chest(helper, SHOP, 200);
        BubieEntity flat = stocker(helper, new BlockPos(4, 1, 7), SHOP, 0);
        flat.storage().setItem(0, new ItemStack(Items.OAK_LOG, 56));
        flat.setEnergy(0);
        stocker(helper, new BlockPos(4, 1, 3), SHOP, 0);
        helper.succeedWhen(() -> {
            logs(helper, dst, 256, "shop");
            logs(helper, src, 72, "store");
            carries(helper, flat, 56);
        });
    }

    /** Walled in with the cargo: after a while the other one goes instead. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 1200)
    public static void walledInCargoStopsCounting(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        ChestBlockEntity src = chest(helper, STORE, 128), dst = chest(helper, SHOP, 200);
        BlockPos cell = new BlockPos(7, 1, 11);
        for (int y = 0; y < 3; y++) {
            for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(cell.above(y).relative(side), Blocks.STONE);
        }
        BubieEntity shut = stocker(helper, cell, SHOP, 0);
        shut.storage().setItem(0, new ItemStack(Items.OAK_LOG, 56));
        stocker(helper, new BlockPos(4, 1, 3), SHOP, 0);
        helper.startSequence().thenExecuteAfter(120, () -> logs(helper, src, 128, "store"))
                .thenWaitUntil(() -> logs(helper, dst, 256, "shop"))
                .thenExecute(() -> logs(helper, src, 72, "store"))
                .thenExecute(() -> carries(helper, shut, 56)).thenSucceed();
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 800)
    public static void stockAddedDuringTheTripIsCounted(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        chest(helper, STORE, 128);
        ChestBlockEntity dst = chest(helper, SHOP, 200);
        BubieEntity bot = stocker(helper, new BlockPos(4, 1, 3), SHOP, 0);
        helper.startSequence().thenWaitUntil(() -> carries(helper, bot, 56))
                .thenExecute(() -> fill(dst, 220))
                .thenWaitUntil(() -> logs(helper, dst, 256, "shop"))
                .thenExecuteAfter(40, () -> {
                    logs(helper, dst, 256, "shop");
                    carries(helper, bot, 20);
                }).thenSucceed();
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 800)
    public static void fullOrBrokenDestinationKeepsTheCargo(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        chest(helper, STORE, 128);
        ChestBlockEntity dst = chest(helper, SHOP, 200);
        BubieEntity bot = stocker(helper, new BlockPos(4, 1, 3), SHOP, 0);
        helper.startSequence().thenWaitUntil(() -> carries(helper, bot, 56))
                .thenExecute(() -> {
                    for (int i = 0; i < dst.getContainerSize(); i++) dst.setItem(i, new ItemStack(Items.DIRT, 64));
                })
                .thenWaitUntil(() -> helper.assertTrue(bot.getStatus() == com.bubie.entity.Status.TARGET_FULL, "" + bot.getStatus()))
                .thenExecute(() -> carries(helper, bot, 56))
                .thenExecute(() -> {
                    dst.clearContent();
                    helper.setBlock(SHOP, Blocks.AIR);
                })
                .thenWaitUntil(() -> helper.assertTrue(bot.getStatus() == com.bubie.entity.Status.NO_TARGET, "" + bot.getStatus()))
                .thenExecute(() -> carries(helper, bot, 56)).thenSucceed();
    }

    /** Blocked for twenty seconds, trying every two: one line in the history, and it carries on once there is room. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 1200)
    public static void oneStopIsToldOnce(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        chest(helper, STORE, 128);
        ChestBlockEntity dst = chest(helper, SHOP, 200);
        BubieEntity bot = stocker(helper, new BlockPos(4, 1, 3), SHOP, 0);
        bot.setOwnerUUID(java.util.UUID.randomUUID());
        helper.startSequence().thenWaitUntil(() -> carries(helper, bot, 56))
                .thenExecute(() -> {
                    for (int i = 0; i < dst.getContainerSize(); i++) dst.setItem(i, new ItemStack(Items.DIRT, 64));
                })
                .thenWaitUntil(() -> helper.assertTrue(bot.getStatus() == com.bubie.entity.Status.TARGET_FULL, "" + bot.getStatus()))
                .thenExecuteAfter(400, () -> {
                    var saved = new net.minecraft.nbt.CompoundTag();
                    bot.activity.save(saved);
                    String event = "status." + com.bubie.entity.Status.TARGET_FULL.ordinal();
                    long told = saved.getList("Activity", 10).stream()
                            .filter(t -> ((net.minecraft.nbt.CompoundTag) t).getString("event").equals(event)).count();
                    helper.assertTrue(told == 1, "Told " + told + " times");
                    carries(helper, bot, 56);
                    fill(dst, 200);
                })
                .thenWaitUntil(() -> logs(helper, dst, 256, "shop")).thenSucceed();
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 200)
    public static void missingSourceIsNamed(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        chest(helper, SHOP, 0);
        BubieEntity bot = stocker(helper, new BlockPos(4, 1, 3), SHOP, 0);
        helper.succeedWhen(() -> helper.assertTrue(bot.getStatus() == com.bubie.entity.Status.NO_SOURCE, "" + bot.getStatus()));
    }

    /** Every problem has its words and its way out, in every language. */
    @GameTest(template = BubieGameTests.FIELD)
    public static void everyProblemSaysWhatToDo(GameTestHelper helper) {
        for (String lang : new String[]{"en_us", "pt_br", "es_es", "es_mx", "es_ar", "es_cl", "es_uy", "es_ve", "zh_cn", "ru_ru", "ja_jp"}) {
            try (var in = Bubie.class.getResourceAsStream("/assets/bubie/lang/" + lang + ".json")) {
                var words = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject();
                for (var status : com.bubie.entity.Status.values()) {
                    helper.assertTrue(words.has(status.key()), lang + " lacks " + status.key());
                    helper.assertTrue(!status.problem || words.has(status.helpKey()), lang + " lacks " + status.helpKey());
                }
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
        var logs = new ItemStack(Items.OAK_LOG, 12);
        var cargo = com.bubie.job.StopReason.cargo(java.util.List.of(ItemStack.EMPTY, logs, logs.copy()));
        helper.assertTrue(cargo != null && cargo.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents c
                && c.getKey().equals("bubie.stop.cargo") && c.getArgs()[0].equals(24), "Wrong cargo: " + cargo);
        cargo = com.bubie.job.StopReason.cargo(java.util.List.of(logs, new ItemStack(Items.COAL, 3)));
        helper.assertTrue(cargo != null && cargo.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents m
                && m.getKey().equals("bubie.stop.cargo.mixed") && m.getArgs()[0].equals(15), "Wrong mixed cargo: " + cargo);
        helper.assertTrue(com.bubie.job.StopReason.cargo(java.util.List.of(ItemStack.EMPTY)) == null, "Cargo out of nothing");
        helper.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 800)
    public static void reloadedCargoArrivesOnce(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        ChestBlockEntity src = chest(helper, STORE, 128), dst = chest(helper, SHOP, 200);
        BubieEntity bot = stocker(helper, new BlockPos(4, 1, 3), SHOP, 0);
        BubieEntity[] loaded = new BubieEntity[1];
        helper.startSequence().thenWaitUntil(() -> carries(helper, bot, 56))
                .thenExecute(() -> {
                    var saved = new net.minecraft.nbt.CompoundTag();
                    helper.assertTrue(bot.save(saved), "Not saved");
                    bot.discard();
                    loaded[0] = (BubieEntity) net.minecraft.world.entity.EntityType.create(saved, helper.getLevel()).orElseThrow();
                })
                .thenExecuteAfter(2, () -> helper.assertTrue(helper.getLevel().addFreshEntity(loaded[0]), "Not loaded"))
                .thenWaitUntil(() -> logs(helper, dst, 256, "shop"))
                .thenExecuteAfter(60, () -> {
                    logs(helper, src, 72, "store");
                    logs(helper, dst, 256, "shop");
                    carries(helper, loaded[0], 0);
                }).thenSucceed();
    }

    /** Four stacks are one trip, not four. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 800)
    public static void emptyStockIsFilledInOneTrip(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        ChestBlockEntity src = chest(helper, STORE, 320), dst = chest(helper, SHOP, 0);
        BubieEntity bot = stocker(helper, new BlockPos(4, 1, 3), SHOP, 0);
        helper.startSequence().thenWaitUntil(() -> carries(helper, bot, 256))
                .thenWaitUntil(() -> logs(helper, dst, 256, "shop"))
                .thenExecute(() -> logs(helper, src, 64, "store")).thenSucceed();
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 800)
    public static void minimumWaitsThenFillsUp(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        ChestBlockEntity src = chest(helper, STORE, 128), dst = chest(helper, SHOP, 225);
        stocker(helper, new BlockPos(4, 1, 3), SHOP, 224);
        helper.startSequence().thenExecuteAfter(160, () -> {
                    logs(helper, dst, 225, "shop");
                    logs(helper, src, 128, "store");
                    dst.removeItem(0, 1);
                })
                .thenWaitUntil(() -> logs(helper, dst, 256, "shop"))
                .thenExecute(() -> logs(helper, src, 96, "store"))
                .thenExecuteAfter(60, () -> dst.removeItem(0, 31))
                .thenExecuteAfter(160, () -> logs(helper, dst, 225, "shop")).thenSucceed();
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
