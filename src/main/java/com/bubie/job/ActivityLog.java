package com.bubie.job;

import com.bubie.entity.BubieEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;

public final class ActivityLog {
    /** A blocked Bubie tries again every few seconds: within this many ticks it is still the same stop, told once. */
    private static final int SAME_STOP = 600;
    private final BubieEntity bot;
    private ListTag entries = new ListTag();
    public ActivityLog(BubieEntity bot) { this.bot = bot; }

    public void add(String event) { add(event, null, 0); }

    public void add(String event, Item item, int count) {
        if (bot.level().isClientSide || bot.getOwnerUUID() == null) return;
        long now = bot.level().getGameTime();
        String id = item == null ? "" : BuiltInRegistries.ITEM.getKey(item).toString();
        if (!entries.isEmpty()) {
            var last = entries.getCompound(0);
            if (event.startsWith("status.") && event.equals(last.getString("event"))
                    && now - Math.max(last.getLong("time"), last.getLong("seen")) < SAME_STOP) {
                last.putLong("seen", now);
                return;
            }
            if (event.equals(last.getString("event")) && id.equals(last.getString("item")) && now - last.getLong("time") < 100) {
                if (event.equals("delivered")) {
                    last.putInt("count", last.getInt("count") + count);
                    last.putLong("time", now);
                    return;
                }
            }
        }
        CompoundTag row = new CompoundTag();
        row.putString("event", event);
        row.putLong("time", now);
        row.putString("item", id);
        row.putInt("count", count);
        entries.add(0, row);
        if (entries.size() > 24) entries.remove(24);
    }

    public void clear() { entries.clear(); }
    public void save(CompoundTag tag) { tag.put("Activity", entries.copy()); }
    public void load(CompoundTag tag) {
        entries = tag.getList("Activity", Tag.TAG_COMPOUND).copy();
        while (entries.size() > 24) entries.remove(entries.size() - 1);
    }
}
