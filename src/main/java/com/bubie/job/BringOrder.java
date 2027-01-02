package com.bubie.job;

import com.bubie.entity.BubieEntity;
import com.bubie.entity.JobType;
import com.bubie.entity.Mode;
import com.bubie.entity.Status;
import com.bubie.entity.WorkArea;
import com.bubie.item.ChipType;
import com.bubie.network.ReturnPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.network.PacketDistributor;

/** A one-time resource request. Its search origin never follows the player. */
public final class BringOrder {
    public static final int RESOURCE = 20, QUANTITY = 21, TOGGLE = 22, RETURN = 23;
    private record Resource(Item drop, TagKey<Block> blocks) {}
    private static final Resource[] ORES = {
        new Resource(Items.COAL, BlockTags.COAL_ORES),
        new Resource(Items.RAW_IRON, BlockTags.IRON_ORES),
        new Resource(Items.RAW_COPPER, BlockTags.COPPER_ORES),
        new Resource(Items.RAW_GOLD, BlockTags.GOLD_ORES),
        new Resource(Items.DIAMOND, BlockTags.DIAMOND_ORES),
        new Resource(Items.REDSTONE, BlockTags.REDSTONE_ORES),
        new Resource(Items.LAPIS_LAZULI, BlockTags.LAPIS_ORES),
        new Resource(Items.EMERALD, BlockTags.EMERALD_ORES)
    };
    private final BubieEntity bot;
    private long retry;

    public BringOrder(BubieEntity bot) { this.bot = bot; }

    public boolean supported() {
        return bot.getJob() == JobType.MINER || bot.getJob() == JobType.LUMBERJACK;
    }

    private String key() { return "Bring" + bot.getJob().name(); }
    private CompoundTag data() { return bot.orderData().getCompound(key()); }
    private void save(CompoundTag value) {
        CompoundTag all = bot.orderData().copy();
        all.put(key(), value);
        bot.setOrderData(all);
    }

    public boolean active() { return supported() && data().getBoolean("active"); }
    public boolean returning() { return active() && data().getBoolean("return"); }
    public int amount() { return data().contains("qty") ? data().getInt("qty") : 64; }
    /** How many it really goes for: what was asked, unless a Rebel made up its own mind. */
    public int goal() { return active() && data().contains("goal") ? data().getInt("goal") : amount(); }
    public int delivered() { return data().getInt("sent"); }
    private Resource resource() { return ORES[Math.floorMod(data().getInt("ore"), ORES.length)]; }
    public Item icon() {
        if (bot.getJob() == JobType.LUMBERJACK) return Items.OAK_LOG;
        Item drop = resource().drop();
        if (bot.chipCount(ChipType.SMELTING) > 0) {
            if (drop == Items.RAW_IRON) return Items.IRON_INGOT;
            if (drop == Items.RAW_GOLD) return Items.GOLD_INGOT;
            if (drop == Items.RAW_COPPER) return Items.COPPER_INGOT;
        }
        return drop;
    }

    public boolean accepts(BlockState state) {
        return bot.getJob() == JobType.LUMBERJACK ? state.is(BlockTags.LOGS) : state.is(resource().blocks());
    }

    public boolean accepts(ItemStack stack) {
        return bot.getJob() == JobType.LUMBERJACK ? stack.is(ItemTags.LOGS) : stack.is(icon());
    }

    public int carried() {
        int count = 0;
        for (int i = 0; i < bot.getUnlockedSlots(); i++) {
            ItemStack stack = bot.storage().getItem(i);
            if (accepts(stack)) count += stack.getCount();
        }
        return count;
    }

    public void cancel() { finish("cancel"); }

    private void finish(String event) {
        if (!active()) return;
        CompoundTag d = data().copy();
        bot.activity.add(event);
        d.remove("active");
        d.remove("return");
        d.remove("goal");
        save(d);
        bot.setMode(Mode.FOLLOW);
        bot.getNavigation().stop();
        bot.runner().reset();
    }

    public void edit(int action, int value) {
        if (!supported()) return;
        if (action == RETURN && active()) { goBack(); return; }
        if (action == TOGGLE && active()) { cancel(); return; }
        if (active()) return;
        CompoundTag d = data().copy();
        d.remove("sent");
        switch (action) {
            case RESOURCE -> d.putInt("ore", (d.getInt("ore") + 1) % ORES.length);
            case QUANTITY -> d.putInt("qty", Math.clamp(amount() + Math.clamp(value, -64, 64), 1, 4096));
            case TOGGLE -> {
                if (bot.getOwnerUUID() == null || bot.runner().isDelivering()) return;
                bot.activity.add("request", bot.getJob() == JobType.MINER ? icon() : null, amount());
                d.putLong("origin", bot.blockPosition().asLong());
                d.putString("dimension", bot.level().dimension().location().toString());
                d.putUUID("owner", bot.getOwnerUUID());
                int goal = bot.rebel().goal(amount());
                if (goal != amount()) d.putInt("goal", goal);
                d.putBoolean("active", true);
                d.remove("return");
                retry = 0;
                bot.setMode(Mode.WORK);
                bot.runner().reset();
            }
            default -> { return; }
        }
        save(d);
    }

    public WorkArea area() {
        WorkArea marked = bot.getMarkedArea();
        return marked != null ? marked : bot.areaAround(BlockPos.of(data().getLong("origin")), bot.getWorkRadius(), bot.getJob());
    }

    // Preserve the leading item's actual quantity. A plus sign indicates other variants.
    private final class Notice {
        ItemStack first = ItemStack.EMPTY;
        int count;
        boolean mixed;

        void add(ItemStack stack, int amount) {
            if (first.isEmpty()) first = stack.copyWithCount(1);
            if (ItemStack.isSameItemSameComponents(stack, first)) count += amount;
            else mixed = true;
        }

        void send(net.minecraft.server.level.ServerPlayer player, boolean delivered) {
            if (first.isEmpty()) return;
            var payload = ReturnPayload.delivered(bot, first, count);
            PacketDistributor.sendToPlayer(player, new ReturnPayload(payload.sender(), payload.name(), payload.look(),
                    payload.face(), first, count, mixed, delivered));
        }
    }

    public void goBack() {
        if (!active() || returning()) return;
        CompoundTag d = data().copy();
        bot.activity.add("returning", bot.getJob() == JobType.MINER ? icon() : null, Math.min(carried(), goal()));
        d.putBoolean("return", true);
        if (bot.level() instanceof ServerLevel level && bot.getOwnerUUID() != null) {
            var player = level.getServer().getPlayerList().getPlayer(bot.getOwnerUUID());
            if (player != null && player.level() == level && bot.distanceToSqr(player) > 16) {
                Notice notice = new Notice();
                int left = goal() - delivered();
                for (int i = 0; i < bot.getUnlockedSlots() && left > 0; i++) {
                    ItemStack cargo = bot.storage().getItem(i);
                    if (!accepts(cargo)) continue;
                    int count = Math.min(left, cargo.getCount());
                    notice.add(cargo, count);
                    left -= count;
                }
                notice.send(player, false);
            }
        }
        save(d);
        retry = 0;
        bot.getNavigation().stop();
        bot.runner().reset();
    }

    /** Called before the normal work loop. A missing owner suspends harvesting as well as handoff. */
    public boolean tick(ServerLevel level) {
        if (!active()) return false;
        if (!data().hasUUID("owner") || !data().getUUID("owner").equals(bot.getOwnerUUID())
                || !data().getString("dimension").equals(level.dimension().location().toString())) {
            cancel();
            return true;
        }
        var owner = level.getPlayerByUUID(bot.getOwnerUUID());
        if (owner == null || !owner.isAlive() || owner.isSpectator() || bot.distanceToSqr(owner) > 128 * 128) {
            bot.getNavigation().stop();
            bot.setStatus(Status.STUCK);
            return true;
        }
        if (!returning()) return false;
        long now = level.getGameTime();
        if (now < retry) return true;
        retry = now + 10;
        bot.setStatus(Status.DEPOSITING);
        if (bot.distanceToSqr(owner) > 2.8 * 2.8) {
            if (!bot.getNavigation().moveTo(owner, 1.0)) bot.setStatus(Status.STUCK);
            return true;
        }
        bot.getNavigation().stop();
        var target = new PlayerMainInvWrapper(owner.getInventory());
        int goal = goal(), remaining = goal - delivered();
        Notice notice = new Notice();
        for (int i = 0; i < bot.getUnlockedSlots() && remaining > 0; i++) {
            ItemStack cargo = bot.storage().getItem(i);
            if (!accepts(cargo)) continue;
            int count = Math.min(remaining, cargo.getCount());
            int moved = count - ItemHandlerHelper.insertItemStacked(target, cargo.copyWithCount(count), false).getCount();
            if (moved == 0) continue;
            bot.activity.add("delivered", cargo.getItem(), moved);
            notice.add(cargo, moved);
            remaining -= moved;
            bot.storage().removeItem(i, moved);
        }
        if (!notice.first.isEmpty()) {
            CompoundTag d = data().copy();
            d.putInt("sent", goal - remaining);
            save(d);
            var online = level.getServer().getPlayerList().getPlayer(owner.getUUID());
            if (online != null) notice.send(online, true);
        }
        if (remaining > 0 && carried() > 0) {
            bot.setStatus(Status.CHEST_FULL);
            retry = now + 40;
        } else {
            finish(delivered() >= amount() ? "complete" : "partial");
            if (remaining == 0) bot.rebel().delivered(owner, amount(), delivered());
        }
        return true;
    }
}
