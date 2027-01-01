package com.bubie.gametest;

import com.bubie.Bubie;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.JobType;
import com.bubie.entity.MineMode;
import com.bubie.entity.Mode;
import com.bubie.entity.Status;
import com.bubie.entity.WorkArea;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Automatic tool selection from storage (shovel for dirt, pickaxe for stone, spare when worn) and keep rules. */
@GameTestHolder(Bubie.MOD_ID)
@PrefixGameTestTemplate(false)
public class ToolSwapGameTests {

    private static ItemStack findTool(BubieEntity bubie, Item item) {
        if (bubie.getTool().is(item)) return bubie.getTool();
        for (int i = 0; i < BubieEntity.STORAGE_SLOTS; i++) {
            ItemStack s = bubie.storage().getItem(i);
            if (s.is(item)) return s;
        }
        return ItemStack.EMPTY;
    }

    /** Quarry starts with a pickaxe in hand and a shovel in storage: swaps to the shovel for dirt, then back for stone. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 1600)
    public static void quarrySwapsShovelForDirtAndPickaxeForStone(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        for (int x = 7; x <= 8; x++) {
            for (int z = 7; z <= 8; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                helper.setBlock(new BlockPos(x, 2, z), Blocks.DIRT);
            }
        }
        BubieEntity bubie = BubieGameTests.bubie(helper, new BlockPos(5, 1, 7), JobType.QUARRY,
                new ItemStack(Items.IRON_PICKAXE), new BlockPos(7, 1, 7), new BlockPos(8, 2, 8));
        bubie.insert(new ItemStack(Items.IRON_SHOVEL));

        boolean[] heldShovel = {false};
        helper.succeedWhen(() -> {
            if (bubie.getTool().is(Items.IRON_SHOVEL)) heldShovel[0] = true;
            for (int x = 7; x <= 8; x++) {
                for (int z = 7; z <= 8; z++) {
                    helper.assertBlockPresent(Blocks.AIR, new BlockPos(x, 2, z));
                    helper.assertBlockPresent(Blocks.AIR, new BlockPos(x, 1, z));
                }
            }
            ItemStack shovel = findTool(bubie, Items.IRON_SHOVEL);
            ItemStack pick = findTool(bubie, Items.IRON_PICKAXE);
            helper.assertTrue(heldShovel[0], "should have swapped to the shovel for dirt");
            helper.assertTrue(!shovel.isEmpty() && shovel.getDamageValue() >= 4,
                    "shovel should have dug the 4 dirt blocks, damage=" + shovel.getDamageValue());
            helper.assertTrue(!pick.isEmpty() && pick.getDamageValue() >= 4,
                    "pickaxe should have mined the 4 stone blocks, damage=" + pick.getDamageValue());
        });
    }

    /** Unloading keeps usable spare tools in storage, while unloading loot and worn-out tools into the chest. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 600)
    public static void quarryKeepsUsableToolsAndUnloadsWornToolsOnDeposit(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        BubieEntity bubie = BubieGameTests.bubie(helper, new BlockPos(4, 1, 4), JobType.QUARRY,
                new ItemStack(Items.IRON_PICKAXE), new BlockPos(8, 1, 8), new BlockPos(9, 1, 9));
        ItemStack worn = new ItemStack(Items.STONE_PICKAXE);
        worn.setDamageValue(worn.getMaxDamage() - 2);
        bubie.insert(new ItemStack(Items.IRON_SHOVEL));
        bubie.insert(worn);
        bubie.insert(new ItemStack(Items.DIAMOND, 8));

        helper.succeedWhen(() -> {
            helper.assertTrue(BubieGameTests.inChest(helper, Items.DIAMOND) == 8,
                    "diamonds unloaded, found " + BubieGameTests.inChest(helper, Items.DIAMOND));
            helper.assertTrue(BubieGameTests.inChest(helper, Items.STONE_PICKAXE) == 1,
                    "worn pickaxe unloaded, found " + BubieGameTests.inChest(helper, Items.STONE_PICKAXE));
            helper.assertTrue(BubieGameTests.inChest(helper, Items.IRON_SHOVEL) == 0,
                    "usable shovel should not be unloaded into the chest");
            helper.assertTrue(bubie.count(Items.IRON_SHOVEL) == 1,
                    "usable shovel stayed in storage, count=" + bubie.count(Items.IRON_SHOVEL));
        });
    }

    /** A worn pickaxe in hand swaps straight to a spare in storage without needing a chest. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 600)
    public static void minerSwapsWornPickaxeForSpareInStorage(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        BlockPos ore = new BlockPos(7, 1, 7);
        helper.setBlock(ore, Blocks.IRON_ORE);

        BubieEntity bubie = helper.spawn(Bubie.BUBIE_ENTITY.get(), new BlockPos(5, 1, 7));
        bubie.setEnergy(40000);
        ItemStack worn = new ItemStack(Items.IRON_PICKAXE);
        worn.setDamageValue(worn.getMaxDamage() - 2);
        bubie.setItemSlot(EquipmentSlot.MAINHAND, worn);
        bubie.insert(new ItemStack(Items.IRON_PICKAXE));
        bubie.setJob(JobType.MINER);
        bubie.setArea(WorkArea.of(helper.absolutePos(new BlockPos(6, 1, 6)), helper.absolutePos(new BlockPos(8, 2, 8))));
        bubie.setMode(Mode.WORK);

        helper.succeedWhen(() -> {
            helper.assertBlockNotPresent(Blocks.IRON_ORE, ore);
            helper.assertTrue(bubie.count(Items.RAW_IRON) >= 1, "raw iron collected, count=" + bubie.count(Items.RAW_IRON));
            helper.assertTrue(bubie.getTool().is(Items.IRON_PICKAXE)
                    && bubie.getTool().getDamageValue() < bubie.getTool().getMaxDamage() - 2,
                    "holding the fresh pickaxe from storage, damage=" + bubie.getTool().getDamageValue());
        });
    }

    /** An ore above its pickaxe's tier is left alone: it mines the others, and makes no trips to the chest for it. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 1200)
    public static void minerSkipsOreAboveItsPickaxe(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        BlockPos hard = new BlockPos(7, 1, 7), easy = new BlockPos(11, 1, 11);
        helper.setBlock(hard, Blocks.DIAMOND_ORE);
        helper.setBlock(easy, Blocks.IRON_ORE);
        BubieEntity bubie = BubieGameTests.bubie(helper, new BlockPos(6, 1, 7), JobType.MINER,
                new ItemStack(Items.STONE_PICKAXE), new BlockPos(5, 1, 5), new BlockPos(12, 2, 12));
        int[] fetching = {0};
        helper.onEachTick(() -> {
            if (bubie.getStatus() == Status.FETCHING) fetching[0]++;
        });
        helper.runAfterDelay(900, () -> {
            helper.assertBlockNotPresent(Blocks.IRON_ORE, easy);
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, hard);
            helper.assertTrue(BubieGameTests.inChest(helper, Items.RAW_IRON) >= 1, "raw iron in the chest");
            helper.assertTrue(fetching[0] == 0, "went to the chest for a pickaxe that is not there, ticks=" + fetching[0]);
            helper.succeed();
        });
    }

    /** With nothing else to mine it says what it lacks and stays put, until a pickaxe that does it is in the chest. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 1600)
    public static void minerWaitsStillThenFetchesTheBetterPickaxe(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        BlockPos hard = new BlockPos(11, 1, 11);
        helper.setBlock(hard, Blocks.DIAMOND_ORE);
        BubieEntity bubie = BubieGameTests.bubie(helper, new BlockPos(10, 1, 10), JobType.MINER,
                new ItemStack(Items.STONE_PICKAXE), new BlockPos(9, 1, 9), new BlockPos(12, 2, 12));
        boolean[] told = {false};
        int[] fetching = {0};
        helper.onEachTick(() -> {
            if (helper.getTick() >= 600) return;
            if (bubie.getStatus() == Status.NO_TOOL) told[0] = true;
            if (bubie.getStatus() == Status.FETCHING) fetching[0]++;
        });
        helper.runAfterDelay(600, () -> {
            helper.assertTrue(told[0], "says it needs a tool, is " + bubie.getStatus());
            helper.assertTrue(fetching[0] == 0, "walked to the chest for nothing, ticks=" + fetching[0]);
            ChestBlockEntity chest = helper.getBlockEntity(BubieGameTests.CHEST);
            chest.setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
            helper.succeedWhen(() -> {
                helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, hard);
                helper.assertTrue(BubieGameTests.inChest(helper, Items.DIAMOND) >= 1, "the diamond is in the chest");
            });
        });
    }

    /**
     * Ores above its pickaxe's tier in the way of a tunnel: it goes past them without destroying them, finishes, and
     * comes back for them once it has the pickaxe.
     */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 3000)
    public static void tunnelGoesPastOreAboveItsPickaxe(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        for (int x = 3; x <= 13; x++) for (int z = 4; z <= 10; z++) for (int y = 1; y <= 4; y++) {
            helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
        }
        helper.setBlock(new BlockPos(3, 1, 7), Blocks.AIR);
        helper.setBlock(new BlockPos(3, 2, 7), Blocks.AIR);
        BlockPos[] hard = {new BlockPos(6, 1, 7), new BlockPos(6, 2, 7), new BlockPos(10, 2, 7), new BlockPos(9, 3, 7)};
        for (BlockPos ore : hard) helper.setBlock(ore, Blocks.DIAMOND_ORE);
        BubieEntity bubie = BubieGameTests.bubie(helper, new BlockPos(2, 1, 7), JobType.MINER,
                new ItemStack(Items.STONE_PICKAXE), new BlockPos(4, 1, 5), new BlockPos(12, 2, 9));
        bubie.setMineMode(MineMode.TUNNEL);
        boolean[] finished = {false};
        helper.succeedWhen(() -> {
            if (!finished[0]) {
                for (BlockPos ore : hard) helper.assertBlockPresent(Blocks.DIAMOND_ORE, ore);
                helper.assertTrue(bubie.getStatus() == Status.ORE_LEFT, "tunnel done but for the ores, is " + bubie.getStatus());
                helper.assertBlockNotPresent(Blocks.STONE, new BlockPos(12, 1, 7));
                helper.assertBlockNotPresent(Blocks.STONE, new BlockPos(12, 2, 7));
                finished[0] = true;
                ChestBlockEntity chest = helper.getBlockEntity(BubieGameTests.CHEST);
                chest.setItem(20, new ItemStack(Items.DIAMOND_PICKAXE));
            }
            for (BlockPos ore : hard) helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ore);
            int diamonds = BubieGameTests.inChest(helper, Items.DIAMOND) + bubie.count(Items.DIAMOND);
            helper.assertTrue(diamonds >= hard.length, "every ore gave its diamond, found " + diamonds);
            helper.assertTrue(bubie.getStatus() == Status.DONE, "nothing left now, is " + bubie.getStatus());
        });
    }

    /** A quarry digs on around and below such an ore, says it left it, and takes it once it has the pickaxe. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 2400)
    public static void quarryLeavesOreAboveItsPickaxe(GameTestHelper helper) {
        BubieGameTests.floor(helper, Blocks.STONE);
        for (int x = 7; x <= 8; x++) for (int z = 7; z <= 8; z++) for (int y = 1; y <= 2; y++) {
            helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
        }
        BlockPos hard = new BlockPos(7, 2, 7);
        helper.setBlock(hard, Blocks.DIAMOND_ORE);
        BubieEntity bubie = BubieGameTests.bubie(helper, new BlockPos(5, 1, 7), JobType.QUARRY,
                new ItemStack(Items.STONE_PICKAXE), new BlockPos(7, 1, 7), new BlockPos(8, 2, 8));
        boolean[] finished = {false};
        helper.succeedWhen(() -> {
            for (int x = 7; x <= 8; x++) for (int z = 7; z <= 8; z++) for (int y = 1; y <= 2; y++) {
                helper.assertBlockNotPresent(Blocks.STONE, new BlockPos(x, y, z));
            }
            if (!finished[0]) {
                helper.assertBlockPresent(Blocks.DIAMOND_ORE, hard);
                helper.assertTrue(bubie.getStatus() == Status.ORE_LEFT, "quarry done but for the ore, is " + bubie.getStatus());
                finished[0] = true;
                bubie.insert(new ItemStack(Items.DIAMOND_PICKAXE));
            }
            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, hard);
            helper.assertTrue(bubie.getStatus() == Status.DONE, "nothing left now, is " + bubie.getStatus());
        });
    }
}
