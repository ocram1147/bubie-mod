package com.bubie.gametest;

import com.bubie.Bubie;
import com.bubie.job.Orders;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.JobType;
import com.bubie.entity.Mode;
import com.bubie.item.ChipType;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Bubie.MOD_ID)
@PrefixGameTestTemplate(false)
public class CompanionGameTests {
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 200)
    public static void courierBringsSelectedCargo(GameTestHelper h) {
        var player = owner(h);
        var courier = helper(h, player, JobType.COURIER);
        courier.setCourierMode(com.bubie.entity.CourierMode.DELIVERY);
        courier.storage().setItem(0, new ItemStack(Items.DIRT, 8));
        courier.storage().setItem(1, new ItemStack(Items.COAL, 20));
        var route = courier.orders();
        player.getInventory().setItem(0, new ItemStack(Items.COAL, 1));
        route.edit(player, com.bubie.job.Orders.SAMPLE, 36);
        route.edit(player, com.bubie.job.Orders.PLAYER, 0);
        route.edit(player, com.bubie.job.Orders.AMOUNT, -48);
        route.edit(player, com.bubie.job.Orders.START, 0);
        h.succeedWhen(() -> {
            h.assertTrue(player.getInventory().countItem(Items.COAL) == 17, "Missing player delivery or sample consumed");
            h.assertTrue(courier.count(Items.COAL) == 4 && courier.count(Items.DIRT) == 8, "Wrong cargo");
            courier.discard();
            player.discard();
        });
    }

    /** The cargo is still in the chest: the reason is the player's full inventory, not a full chest. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 240)
    public static void fullPlayerIsTheReasonBeforeLoading(GameTestHelper h) {
        var player = owner(h);
        var courier = helper(h, player, JobType.COURIER);
        var at = new BlockPos(7, 1, 7);
        h.setBlock(at, Blocks.CHEST);
        net.minecraft.world.level.block.entity.ChestBlockEntity chest = h.getBlockEntity(at);
        chest.setItem(0, new ItemStack(Items.COAL, 30));
        courier.setChest(h.absolutePos(at));
        courier.setCourierMode(com.bubie.entity.CourierMode.DELIVERY);
        var route = courier.orders();
        player.getInventory().setItem(0, new ItemStack(Items.COAL, 1));
        route.edit(player, com.bubie.job.Orders.SAMPLE, 36);
        route.edit(player, com.bubie.job.Orders.PLAYER, 0);
        route.edit(player, com.bubie.job.Orders.AMOUNT, -48);
        for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        route.edit(player, com.bubie.job.Orders.START, 0);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(courier.getStatus() == com.bubie.entity.Status.RECIPIENT_FULL,
                        "Wrong reason: " + courier.getStatus()))
                .thenExecute(() -> {
                    h.assertTrue(chest.countItem(Items.COAL) == 30, "It took coal nobody can receive");
                    player.getInventory().setItem(5, ItemStack.EMPTY);
                })
                .thenWaitUntil(() -> h.assertTrue(player.getInventory().countItem(Items.COAL) == 16, "It did not resume"))
                .thenExecute(() -> {
                    courier.discard();
                    player.discard();
                }).thenSucceed();
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 240)
    public static void partialOrderResumes(GameTestHelper h) {
        var player = owner(h);
        var courier = helper(h, player, JobType.COURIER);
        courier.setCourierMode(com.bubie.entity.CourierMode.DELIVERY);
        courier.storage().setItem(0, new ItemStack(Items.COAL, 3));
        var route = courier.orders();
        player.getInventory().setItem(0, new ItemStack(Items.COAL, 1));
        player.getInventory().setItem(1, new ItemStack(Items.BREAD, 1));
        route.edit(player, Orders.SAMPLE, 36);
        route.edit(player, Orders.SAMPLE, 37);
        route.edit(player, Orders.PLAYER, 0);
        route.edit(player, Orders.SPLIT, 0);
        route.edit(player, Orders.SLOT_AMOUNT, -57);
        route.edit(player, Orders.SLOT_AMOUNT + 1, -62);
        route.edit(player, Orders.START, 0);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(player.getInventory().countItem(Items.COAL) == 4, "First delivery"))
            .thenExecute(() -> {
                route.edit(player, Orders.START, 0);
                courier.storage().setItem(0, new ItemStack(Items.COAL, 10));
                courier.storage().setItem(1, new ItemStack(Items.BREAD, 8));
            }).thenIdle(22).thenExecute(() -> {
                h.assertTrue(player.getInventory().countItem(Items.COAL) == 4 && Orders.delivered(route.data(), 0) == 3, "Pause lost progress");
                route.edit(player, Orders.START, 0);
            }).thenWaitUntil(() -> h.assertTrue(!route.data().getBoolean("active")
                    && player.getInventory().countItem(Items.COAL) == 8 && player.getInventory().countItem(Items.BREAD) == 3,
                    "Resume overshot the quotas"))
            .thenExecute(() -> { courier.discard(); player.discard(); }).thenSucceed();
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 900)
    public static void bringCoalWithoutArea(GameTestHelper h) {
        var player = owner(h);
        var bot = helper(h, player, JobType.MINER);
        bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
        h.setBlock(new BlockPos(8, 1, 5), Blocks.COAL_ORE);
        h.setBlock(new BlockPos(7, 1, 6), Blocks.IRON_ORE);
        bot.orders().bring.edit(com.bubie.job.BringOrder.TOGGLE, 0);
        h.succeedWhen(() -> {
            h.assertTrue(bot.getMode() == Mode.FOLLOW && player.getInventory().countItem(Items.COAL) == 1,
                    "Partial coal handoff " + bot.getStatus());
            h.assertBlockPresent(Blocks.IRON_ORE, new BlockPos(7, 1, 6));
            bot.discard();
            player.discard();
        });
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 900)
    public static void bringLogsStopsAtQuota(GameTestHelper h) {
        var player = owner(h);
        var bot = helper(h, player, JobType.LUMBERJACK);
        bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        BlockPos trunk = new BlockPos(8, 1, 5);
        h.setBlock(trunk.below(), Blocks.DIRT);
        for (int y = 0; y < 4; y++) h.setBlock(trunk.above(y), Blocks.OAK_LOG);
        h.setBlock(trunk.above(4), Blocks.OAK_LEAVES.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 1));
        bot.orders().bring.edit(com.bubie.job.BringOrder.QUANTITY, -62);
        bot.orders().bring.edit(com.bubie.job.BringOrder.TOGGLE, 0);
        h.succeedWhen(() -> {
            h.assertTrue(bot.getMode() == Mode.FOLLOW && player.getInventory().countItem(Items.OAK_LOG) == 2
                    && bot.count(Items.OAK_LOG) == 2, "Expected two logs and two spares " + bot.getStatus());
            bot.discard();
            player.discard();
        });
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 220)
    public static void bringRetriesWhenFull(GameTestHelper h) {
        var player = owner(h);
        var bot = helper(h, player, JobType.MINER);
        for (int i = 0; i < 36; i++) player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        player.getInventory().setItem(0, new ItemStack(Items.COAL, 62));
        bot.storage().setItem(0, new ItemStack(Items.COAL, 10));
        bot.storage().setItem(1, new ItemStack(Items.DIAMOND, 3));
        var order = bot.orders().bring;
        order.edit(com.bubie.job.BringOrder.QUANTITY, -57);
        order.edit(com.bubie.job.BringOrder.TOGGLE, 0);
        order.edit(com.bubie.job.BringOrder.RETURN, 0);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(order.delivered() == 2 && bot.count(Items.COAL) == 8
                && bot.getStatus() == com.bubie.entity.Status.CHEST_FULL, "Handoff failed to preserve remainder"))
            .thenExecute(() -> player.getInventory().setItem(1, ItemStack.EMPTY))
            .thenWaitUntil(() -> h.assertTrue(!order.active() && order.delivered() == 7 && bot.count(Items.COAL) == 3
                    && bot.count(Items.DIAMOND) == 3 && player.getInventory().countItem(Items.COAL) == 69, "Retry did not respect quota"))
            .thenExecute(() -> { bot.discard(); player.discard(); }).thenSucceed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void recipeViewerGhostTargets(GameTestHelper h) {
        var player = owner(h);
        var bot = helper(h, player, JobType.COLLECTOR);
        var original = player.containerMenu;
        player.containerMenu = new com.bubie.menu.BubieMenu(52, player.getInventory(), bot);
        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(Items.DIAMOND);
        int job = JobType.COLLECTOR.ordinal();
        var drop = new com.bubie.network.FilterDrop(52, bot.getId(), job, 4, key);
        drop.apply(player);
        h.assertTrue(bot.orders().sample(4).is(Items.DIAMOND) && bot.orders().sample(0).isEmpty(), "Wrong ghost slot");
        h.assertTrue(!bot.orders().matches(new ItemStack(Items.DIRT)) && bot.orders().matches(new ItemStack(Items.DIAMOND)),
                "Ghost did not enable Only");
        h.assertTrue(!bot.hasStoredItems() && player.getInventory().countItem(Items.DIAMOND) == 0, "Ghost created real items");
        var other = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(Items.COAL);
        new com.bubie.network.FilterDrop(51, bot.getId(), job, 4, other).apply(player);
        new com.bubie.network.FilterDrop(52, bot.getId(), job, -1, other).apply(player);
        new com.bubie.network.FilterDrop(52, bot.getId(), job, 5, other).apply(player);
        new com.bubie.network.FilterDrop(52, bot.getId(), JobType.MINER.ordinal(), 4, other).apply(player);
        h.assertTrue(bot.orders().sample(4).is(Items.DIAMOND), "Bad drop replaced sample");
        new com.bubie.network.FilterDrop(52, bot.getId(), job, 4, other).apply(player);
        h.assertTrue(bot.orders().sample(4).is(Items.COAL), "Replacement failed");
        bot.setOwnerUUID(UUID.randomUUID());
        drop.apply(player);
        h.assertTrue(bot.orders().sample(4).is(Items.COAL), "Foreign drop accepted");
        player.containerMenu = original;
        bot.discard();
        player.discard();
        h.succeed();
    }

    private static ServerPlayer owner(GameTestHelper h) {
        BubieGameTests.floor(h, Blocks.STONE);
        // Register in the level only. Simulating a real login triggers optional mod handshakes.
        ServerPlayer player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "EscortTest"));
        // Mods that sync on every player tick (AppleSkin) ask the connection for its channel: give it one that goes nowhere.
        new io.netty.channel.embedded.EmbeddedChannel(player.connection.getConnection());
        BlockPos pos = h.absolutePos(new BlockPos(5, 1, 5));
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        h.getLevel().addNewPlayer(player);
        return player;
    }

    private static BubieEntity helper(GameTestHelper h, ServerPlayer owner, JobType job) {
        var b = h.spawn(Bubie.BUBIE_ENTITY.get(), new BlockPos(6, 1, 5));
        b.setOwnerUUID(owner.getUUID());
        b.setEnergy(30000);
        b.setJob(job);
        b.setMode(Mode.FOLLOW);
        h.assertTrue(b.getWorkArea() == null && b.getHome() == null, "test requires no work area or station");
        return b;
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 120)
    public static void stayCancelsAnActiveEscort(GameTestHelper h) {
        var owner = owner(h);
        var guard = helper(h, owner, JobType.GUARD);
        guard.extra().setItem(1, new ItemStack(Bubie.CHIPS.get(ChipType.PROGRAM).get()));
        var attacker = h.spawn(EntityType.ZOMBIE, new BlockPos(7, 1, 5));
        attacker.setNoAi(true);
        attacker.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        // No current AI target: a recent attack alone should be enough.
        owner.setLastHurtByMob(attacker);
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(attacker.getHealth() < attacker.getMaxHealth(), "guard retaliates after the owner is hit");
        }).thenExecute(() -> {
            guard.setMode(Mode.STAY);
            attacker.setTarget(owner);
            attacker.setHealth(attacker.getMaxHealth());
        }).thenExecuteAfter(30, () -> {
            h.assertTrue(attacker.getHealth() == attacker.getMaxHealth(), "Stay cancels combat even when targeted");
            h.assertTrue(guard.getNavigation().isDone(), "Stay stops pursuit");
            guard.discard();
            owner.discard();
        }).thenSucceed();
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 180)
    public static void guardProtectsStationaryOwner(GameTestHelper h) {
        var owner = owner(h);
        var guard = helper(h, owner, JobType.GUARD);
        guard.extra().setItem(1, new ItemStack(Bubie.CHIPS.get(ChipType.PROGRAM).get()));
        guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        var idle = h.spawn(EntityType.ZOMBIE, new BlockPos(7, 1, 4));
        var hostile = h.spawn(EntityType.ZOMBIE, new BlockPos(10, 1, 5));
        for (var z : new net.minecraft.world.entity.monster.Zombie[]{idle, hostile}) {
            z.setNoAi(true);
            z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        }
        var creeper = h.spawn(EntityType.CREEPER, new BlockPos(6, 1, 6));
        creeper.setNoAi(true);
        creeper.setTarget(owner);
        hostile.setTarget(owner);
        h.succeedWhen(() -> {
            h.assertTrue(hostile.getHealth() < hostile.getMaxHealth(), "defend the owner even while stationary");
            h.assertTrue(guard.getTool().getDamageValue() > 0, "use the equipped sword");
            h.assertTrue(idle.getHealth() == idle.getMaxHealth() && creeper.getHealth() == creeper.getMaxHealth(),
                    "ignore bystanders and creepers");
            guard.discard();
            owner.discard();
        });
    }

    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 200)
    public static void collectorRetrievesOnlyNearbyDrops(GameTestHelper h) {
        var owner = owner(h);
        var robot = helper(h, owner, JobType.COLLECTOR);
        var privateDrop = h.spawnItem(Items.DIAMOND, new BlockPos(7, 1, 5));
        privateDrop.setTarget(java.util.UUID.randomUUID());
        h.spawnItem(Items.COAL, new BlockPos(10, 1, 5));
        h.spawnItem(Items.APPLE, new BlockPos(14, 1, 5));
        h.succeedWhen(() -> {
            h.assertTrue(robot.count(Items.COAL) == 1, "collector retrieves nearby coal without a chest");
            h.assertTrue(robot.count(Items.DIAMOND) == 0 && robot.count(Items.APPLE) == 0, "respect pickup targets and range");
            robot.discard();
            owner.discard();
        });
    }
}
