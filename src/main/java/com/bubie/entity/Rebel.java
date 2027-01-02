package com.bubie.entity;

import com.bubie.BubieConfig;
import com.bubie.BubieSounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

/**
 * The Rebel firmware, server side: now and then it says no to an order (asking again always works), brings less or more
 * than it was asked for, and very rarely slaps the owner it follows. Being petted makes it behave for a while. Jobs that
 * run on their own (farms, Couriers, builds) are never touched, and no item is ever lost to it.
 */
public final class Rebel {
    /** Chances, out of 100. */
    public static final int REFUSE = 10, SHORT = 25, OVERTIME = 15;
    /** Orders smaller than this are filled as asked: there is nothing to joke with. */
    public static final int SMALL_ORDER = 8;
    /** After a no, the next order within this many ticks is obeyed; after being petted, every order is. */
    private static final int ASK_AGAIN = 1200, TAMED = 3600;
    private static final int SLAP_EVERY = 1200;
    /** It never slaps an owner with this much health or less. */
    private static final float SAFE_HEALTH = 8.0F;

    private final BubieEntity bot;
    private long obeysUntil, tameUntil;

    Rebel(BubieEntity bot) {
        this.bot = bot;
    }

    private boolean active() {
        return bot.getPersonality() == Personality.REBEL;
    }

    private boolean tame() {
        return bot.level().getGameTime() < tameUntil;
    }

    /** Whether it says no to this order. The caller drops the order then; the same order again goes through. */
    public boolean refuses(Player player) {
        return refuses(player, bot.getRandom().nextInt(100));
    }

    public boolean refuses(Player player, int roll) {
        long now = bot.level().getGameTime();
        if (!active() || tame()) return false;
        if (now < obeysUntil) {
            obeysUntil = 0;
            return false;
        }
        if (roll >= REFUSE) return false;
        obeysUntil = now + ASK_AGAIN;
        bot.getLookControl().setLookAt(player, 30.0F, 30.0F);
        bot.playGesture(Gesture.REFUSE);
        bot.playSound(BubieSounds.ERROR.get(), 0.5F, 1.15F);
        say(player, "refuse", 3);
        return true;
    }

    /** How many it will really bring of the {@code asked}: some of them, all, or a few more out of spite. */
    public int goal(int asked) {
        RandomSource random = bot.getRandom();
        return goal(asked, random.nextInt(100), random.nextFloat());
    }

    public int goal(int asked, int roll, float share) {
        if (!active() || tame() || asked < SMALL_ORDER) return asked;
        if (roll < SHORT) return Math.max(1, Math.round(asked * Mth.lerp(share, 0.3F, 0.7F)));
        if (roll < SHORT + OVERTIME) return asked + Math.max(1, Math.round(asked * Mth.lerp(share, 0.1F, 0.25F)));
        return asked;
    }

    /** The order is done its way: a shrug when it fell short of what was asked, showing off when it brought more. */
    public void delivered(Player player, int asked, int sent) {
        if (!active() || sent == asked) return;
        bot.getLookControl().setLookAt(player, 30.0F, 30.0F);
        bot.playGesture(sent < asked ? Gesture.SHRUG : Gesture.CELEBRATE);
        say(player, sent < asked ? "short" : "extra", sent < asked ? 3 : 1);
    }

    /** Petted: it pretends not to care, and behaves for a few minutes. */
    void petted() {
        if (!active()) return;
        tameUntil = bot.level().getGameTime() + TAMED;
        bot.playGesture(Gesture.SULK);
    }

    void tick() {
        if (bot.tickCount % SLAP_EVERY != 0 || !active() || tame() || bot.getMode() != Mode.FOLLOW) return;
        if (bot.getRandom().nextInt(100) < BubieConfig.REBEL_SLAP_CHANCE.get() && bot.getOwner() instanceof Player owner) slap(owner);
    }

    /**
     * Half a heart, straight through armor and with no knockback, so it can't push anyone off a ledge. Not when the
     * owner is hurt, fighting, falling, burning or can't be hurt anyway. Returns whether it did.
     */
    public boolean slap(Player owner) {
        if (bot.distanceToSqr(owner) > 3.0 * 3.0 || !bot.hasEnergy() || bot.isBooting()) return false;
        if (!owner.isAlive() || owner.isCreative() || owner.isSpectator() || owner.getHealth() <= SAFE_HEALTH) return false;
        if (!owner.onGround() || owner.isOnFire() || owner.isInWater() || owner.isSleeping() || owner.hurtTime > 0
                || owner.tickCount - owner.getLastHurtByMobTimestamp() < 200 && owner.getLastHurtByMob() != null) return false;
        if (!bot.level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(12), m -> m instanceof Enemy && m.isAlive()).isEmpty()) return false;
        bot.getLookControl().setLookAt(owner, 90.0F, 90.0F);
        bot.swing(InteractionHand.MAIN_HAND, true);
        if (!owner.hurt(bot.damageSources().generic(), 1.0F)) return false;
        bot.playGesture(Gesture.CELEBRATE);
        bot.playSound(BubieSounds.CHIRP_HAPPY.get(), 0.8F, 1.2F);
        if (bot.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.CRIT, owner.getX(), owner.getY() + 0.8, owner.getZ(), 5, 0.2, 0.2, 0.2, 0.1);
        }
        say(owner, "slap", 1);
        return true;
    }

    /** In the chat, so it can still be read after the menu that gave the order is closed. */
    private void say(Player player, String what, int lines) {
        String key = "bubie.rebel." + what + (lines > 1 ? "." + bot.getRandom().nextInt(lines) : "");
        player.displayClientMessage(Component.translatable("bubie.rebel.says", bot.getDisplayName(), Component.translatable(key)), false);
    }
}
