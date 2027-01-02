package com.bubie.gametest;

import com.bubie.Bubie;
import com.bubie.entity.BubieBackpack;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.JobType;
import com.bubie.entity.Mode;
import com.bubie.entity.Personality;
import com.bubie.entity.Rebel;
import com.bubie.job.BringOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Rebel firmware: what it may do, and above all what it must never do. */
@GameTestHolder(Bubie.MOD_ID)
@PrefixGameTestTemplate(false)
public class RebelGameTests {
    private static BubieEntity rebel(GameTestHelper h, Player owner) {
        BubieGameTests.floor(h, Blocks.STONE);
        BubieEntity bot = h.spawn(Bubie.BUBIE_ENTITY.get(), new BlockPos(5, 1, 5));
        bot.setOwnerUUID(owner.getUUID());
        bot.setEnergy(30000);
        bot.setPersonality(Personality.REBEL);
        owner.setPos(bot.getX() + 1.5, bot.getY(), bot.getZ());
        owner.setOnGround(true);
        return bot;
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void rebelIsNeverRolledForANewBubie(GameTestHelper h) {
        RandomSource random = RandomSource.create(7);
        java.util.EnumSet<Personality> seen = java.util.EnumSet.noneOf(Personality.class);
        for (int i = 0; i < 500; i++) seen.add(Personality.random(random));
        h.assertTrue(!seen.contains(Personality.REBEL) && seen.size() == Personality.values().length - 1, "rolled " + seen);
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void rebelRefusesOnceThenObeys(GameTestHelper h) {
        Player owner = h.makeMockPlayer(GameType.SURVIVAL);
        BubieEntity bot = rebel(h, owner);
        h.assertTrue(!bot.rebel().refuses(owner, Rebel.REFUSE), "a good roll must be obeyed");
        h.assertTrue(bot.rebel().refuses(owner, 0), "a bad roll must be refused");
        h.assertTrue(!bot.rebel().refuses(owner, 0), "asking again must always work");
        h.assertTrue(bot.pet(owner), "the owner pets it");
        h.assertTrue(!bot.rebel().refuses(owner, 0) && bot.rebel().goal(64, 0, 0) == 64, "petted, it behaves");
        bot.setPersonality(Personality.COZY);
        h.assertTrue(!bot.rebel().refuses(owner, 0), "other firmwares never refuse");
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void rebelGoalStaysInRange(GameTestHelper h) {
        BubieEntity bot = rebel(h, h.makeMockPlayer(GameType.SURVIVAL));
        for (int asked : new int[]{1, 7, 8, 64, 4096}) {
            for (int roll = 0; roll < 100; roll++) {
                for (float share : new float[]{0, 0.5F, 0.999F}) {
                    int goal = bot.rebel().goal(asked, roll, share);
                    boolean fine = asked < Rebel.SMALL_ORDER || roll >= Rebel.SHORT + Rebel.OVERTIME ? goal == asked
                            : roll < Rebel.SHORT ? goal >= 1 && goal < asked : goal > asked && goal <= asked * 1.25 + 1;
                    h.assertTrue(fine, asked + " roll " + roll + " gave " + goal);
                }
            }
        }
        h.succeed();
    }

    /** It hands over its own number, the order ends, and everything else it carried is still there. */
    @GameTest(template = BubieGameTests.FIELD, timeoutTicks = 300)
    public static void rebelShortOrderLosesNothing(GameTestHelper h) {
        var owner = CompanionGameTests.owner(h);
        BubieEntity bot = CompanionGameTests.helper(h, owner, JobType.MINER);
        bot.setPersonality(Personality.REBEL);
        bot.storage().setItem(0, new ItemStack(Items.COAL, 64));
        BringOrder order = bot.orders().bring;
        order.edit(BringOrder.TOGGLE, 0);
        CompoundTag all = bot.orderData().copy();
        all.getCompound("BringMINER").putInt("goal", 20);
        bot.setOrderData(all);
        h.succeedWhen(() -> {
            h.assertTrue(!order.active() && bot.getMode() == Mode.FOLLOW, "still busy: " + bot.getStatus());
            h.assertTrue(owner.getInventory().countItem(Items.COAL) == 20 && bot.count(Items.COAL) == 44,
                    "handed " + owner.getInventory().countItem(Items.COAL) + ", kept " + bot.count(Items.COAL));
            h.assertTrue(order.delivered() == 20 && order.goal() == 64, "the next order must start clean");
            bot.discard();
            owner.discard();
        });
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void rebelSlapIsHarmless(GameTestHelper h) {
        Player owner = h.makeMockPlayer(GameType.SURVIVAL);
        BubieEntity bot = rebel(h, owner);
        owner.setHealth(8.0F);
        h.assertTrue(!bot.rebel().slap(owner), "never an owner low on health");
        owner.setHealth(20.0F);
        var zombie = h.spawn(EntityType.ZOMBIE, new BlockPos(8, 1, 8));
        h.assertTrue(!bot.rebel().slap(owner), "never with a monster around");
        zombie.discard();
        var before = owner.getDeltaMovement();
        h.assertTrue(bot.rebel().slap(owner), "a healthy owner standing by gets it");
        h.assertTrue(owner.getHealth() == 19.0F, "half a heart, got " + owner.getHealth());
        h.assertTrue(owner.getDeltaMovement().equals(before), "it must not push");
        h.assertTrue(!bot.rebel().slap(owner), "not twice in a row");
        h.succeed();
    }

    @GameTest(template = BubieGameTests.FIELD)
    public static void rebelBackpackHitsBack(GameTestHelper h) {
        Player owner = h.makeMockPlayer(GameType.SURVIVAL);
        BubieEntity bot = rebel(h, owner);
        CompoundTag tag = new CompoundTag();
        bot.writeBubieData(tag);
        owner.setData(BubieBackpack.ATTACHMENT, tag);
        var pig = h.spawn(EntityType.PIG, new BlockPos(7, 1, 7));
        float health = pig.getHealth();
        var hit = h.getLevel().damageSources().mobAttack(pig);
        h.assertTrue(BubieBackpack.tryPayback(owner, hit) && pig.getHealth() == health - 2, "it should hit back for a heart");
        h.assertTrue(!BubieBackpack.tryPayback(owner, hit), "not again right away");
        Player other = h.makeMockPlayer(GameType.SURVIVAL);
        BubieBackpack.clearPlayerState(owner);
        h.assertTrue(!BubieBackpack.tryPayback(owner, h.getLevel().damageSources().playerAttack(other)), "never another player");
        BubieBackpack.clearPlayerState(owner);
        h.succeed();
    }
}
