package com.bubie.job;

import com.bubie.data.DeliveryConsent;
import java.util.UUID;
import com.bubie.entity.*;
import com.bubie.network.ReturnPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.PacketDistributor;

/** Each job has its own rule set. Only the Courier owns a route. */
public final class Orders {
    public static final int SET_FILTER = -1, SAMPLE = 0, CLEAR = 1, FILTER = 2, TAG = 3, EXACT = 4,
            TARGET = 5, PLAYER = 6, AMOUNT = 7, KIND = 8, START = 9, SPLIT = 10, SLOT_AMOUNT = 11,
            MIN = 16;
    /** How far from the destination to look for other Couriers with cargo for it. */
    private static final double ROUTE_RANGE = 128;
    /** Cargo that has come no closer for this long is not counted on by the others. */
    private static final int STALLED = 200;
    private final BubieEntity bot;
    private CompoundTag cached;
    private final ItemStack[] samples = new ItemStack[5];
    private long nextTick, nextToast;
    /** Where it is walking, how close it has been and when it last got closer. */
    private Vec3 goal;
    private double closest;
    private long closerAt;
    /** Why the delivery waits, already told to the owner in a toast (a ReturnPayload kind), or 0. */
    private int told;
    /** The player waiting for this cargo knows it is coming; and when the next trip may be announced. */
    private boolean announced;
    private long nextAnnounce;
    /** Closer than this the player sees it coming. */
    private static final double ANNOUNCE_FROM = 16;

    public final BringOrder bring;
    public Orders(BubieEntity bot) {
        this.bot = bot;
        bring = new BringOrder(bot);
    }

    public static boolean supported(JobType job) {
        return switch (job) {
            case COURIER, GUARD, COLLECTOR, LUMBERJACK, FARMER, MINER, QUARRY, RANCHER -> true;
            default -> false;
        };
    }

    public boolean delivery() {
        return bot.getJob() == JobType.COURIER && bot.getCourierMode() == CourierMode.DELIVERY;
    }

    public CompoundTag data() { return bot.orderData().getCompound(bot.getJob().name()); }

    private void save(CompoundTag rule) {
        CompoundTag all = bot.orderData().copy();
        all.put(bot.getJob().name(), rule);
        bot.setOrderData(all);
    }

    public ItemStack sample(int i) {
        CompoundTag rule = data();
        if (cached != rule) {
            cached = rule;
            for (int j = 0; j < samples.length; j++)
                samples[j] = ItemStack.parseOptional(bot.registryAccess(), rule.getCompound("slot" + j));
        }
        return samples[i];
    }

    // A stack counts toward one quota only. Individual samples take precedence over broad tags.
    private int matchSlot(ItemStack stack) {
        CompoundTag rule = data();
        int group = -1;
        for (int i = 0; i < samples.length; i++) {
            ItemStack ref = sample(i);
            if (ref.isEmpty()) continue;
            String tag = rule.getString("tag" + i);
            if (tag.isEmpty()) {
                if (rule.getBoolean("exact") ? ItemStack.isSameItemSameComponents(stack, ref) : stack.is(ref.getItem())) return i;
            } else if (group < 0 && stack.is(TagKey.create(Registries.ITEM, ResourceLocation.parse(tag)))) group = i;
        }
        return group;
    }

    public boolean matches(ItemStack stack) {
        if (stack.isEmpty()) return false;
        int mode = data().getInt("filter");
        return mode == 0 || (matchSlot(stack) >= 0) == (mode == 1);
    }

    public static boolean split(CompoundTag d) {
        return d.getBoolean("split") && d.getInt("filter") == 1;
    }

    public static int quota(CompoundTag d, int slot) {
        return slot < 0 || !d.contains("amount" + slot) ? amount(d) : d.getInt("amount" + slot);
    }

    private static String counter(int slot) { return slot < 0 ? "done" : "done" + slot; }

    public static int delivered(CompoundTag d, int slot) { return d.getInt(counter(slot)); }

    private static void resetProgress(CompoundTag d) {
        for (int i = -1; i < 5; i++) d.remove(counter(i));
        d.remove("filling");
    }

    private static boolean complete(CompoundTag d) {
        if (!split(d)) return delivered(d, -1) >= amount(d);
        boolean any = false;
        for (int i = 0; i < 5; i++) {
            if (!d.contains("slot" + i)) continue;
            if (delivered(d, i) < quota(d, i)) return false;
            any = true;
        }
        return any;
    }

    // Bucket zero belongs to shared orders, buckets 1-5 to individual samples.
    private int bucket(CompoundTag d, ItemStack stack) {
        if (stack.isEmpty()) return -1;
        if (!split(d)) return matches(stack) ? 0 : -1;
        int i = matchSlot(stack);
        return i < 0 ? -1 : i + 1;
    }

    private int[] remaining(CompoundTag d, IItemHandler target) {
        int[] left = new int[6];
        boolean stock = d.getInt("kind") == 2;
        for (int i = 0; i < left.length; i++) {
            if (i == 0 ? split(d) : !split(d) || !d.contains("slot" + (i - 1))) continue;
            left[i] = quota(d, i - 1) - (stock ? 0 : delivered(d, i - 1));
        }
        if (stock) {
            for (int i = 0; i < target.getSlots(); i++) {
                ItemStack stack = target.getStackInSlot(i);
                int index = bucket(d, stack);
                if (index >= 0) left[index] = Math.max(0, left[index] - stack.getCount());
            }
        }
        return left;
    }

    /**
     * What other Couriers already carry to this chest, per line of this order, so nobody fetches it twice. It is read
     * from the cargo itself: a Courier that is paused, stalled, out of energy or unloaded holds nothing back.
     */
    private int[] incoming(ServerLevel level, CompoundTag d, BlockPos dest, IItemHandler target) {
        int[] coming = new int[6];
        for (BubieEntity other : level.getEntitiesOfClass(BubieEntity.class, new AABB(dest).inflate(ROUTE_RANGE),
                b -> b != bot && b.orders().bringingTo(level, dest))) {
            Orders route = other.orders();
            CompoundTag theirs = route.data();
            int[] due = route.remaining(theirs, target);
            for (int i = 0; i < other.getUnlockedSlots(); i++) {
                ItemStack cargo = other.storage().getItem(i);
                int line = route.bucket(theirs, cargo), mine = bucket(d, cargo);
                if (line < 0 || mine < 0) continue;
                int count = Math.min(due[line], cargo.getCount());
                if (count <= 0) continue;
                due[line] -= count;
                coming[mine] += count;
            }
        }
        return coming;
    }

    private boolean bringingTo(ServerLevel level, BlockPos dest) {
        if (!bot.isAlive() || bot.getMode() != Mode.WORK || !delivery() || !bot.hasStoredItems() || !bot.hasEnergy()
                || bot.jobLocked() || goal != null && level.getGameTime() - closerAt >= STALLED) return false;
        Status status = bot.getStatus();
        // one missed path, in the middle of a jump for instance, says STUCK too: only the lack of progress counts
        if (status.problem && status != Status.STUCK) return false;
        switch (status) {
            case GOING_HOME, CHARGING, RESTING, FLEEING -> { return false; }
            default -> { }
        }
        CompoundTag d = data();
        return d.getBoolean("active") && d.contains("target")
                && level.dimension().location().toString().equals(d.getString("dimension"))
                && sameChest(level, dest, BlockPos.of(d.getLong("target")));
    }

    public boolean block(BlockState state) {
        if (bring.active()) return bring.accepts(state);
        return data().getInt("filter") == 0 || matches(state.getBlock().asItem().getDefaultInstance());
    }

    public boolean acceptDrop(ItemStack stack) {
        if (bring.active()) return !bring.returning() && bring.accepts(stack);
        return switch (bot.getJob()) {
            case COURIER -> !delivery() && matches(stack);
            case GUARD, COLLECTOR -> matches(stack);
            default -> true;
        };
    }

    public static int amount(CompoundTag d) { return d.contains("amount") ? d.getInt("amount") : 64; }

    /** Keep in stock with one total: refill only once the stock is down to this many. 0 refills right away. */
    public static int minimum(CompoundTag d) {
        return d.getInt("kind") != 2 || split(d) ? 0 : Math.clamp(d.getInt("min"), 0, amount(d) - 1);
    }

    /** Whether stock that is short by this much is being refilled; remembers it until the target is reached. */
    private boolean filling(CompoundTag d, int missing) {
        int min = minimum(d);
        if (min == 0) return true;
        boolean was = d.getBoolean("filling");
        boolean now = missing > 0 && (was || amount(d) - missing <= min);
        if (now != was) {
            CompoundTag changed = d.copy();
            changed.putBoolean("filling", now);
            save(changed);
        }
        return now;
    }

    public boolean duplicateQuota() {
        CompoundTag d = data();
        if (!split(d)) return false;
        for (int i = 0; i < samples.length; i++) {
            if (sample(i).isEmpty()) continue;
            String tag = d.getString("tag" + i);
            for (int j = 0; j < i; j++) {
                if (sample(j).isEmpty() || !tag.equals(d.getString("tag" + j))) continue;
                if (!tag.isEmpty() || (d.getBoolean("exact") ? ItemStack.isSameItemSameComponents(sample(i), sample(j))
                        : sample(i).is(sample(j).getItem()))) return true;
            }
        }
        return false;
    }

    public void pause() {
        if (!delivery() || !data().getBoolean("active")) return;
        CompoundTag d = data().copy();
        d.remove("active");
        save(d);
        bot.getNavigation().stop();
    }

    public void destination(BlockPos pos) {
        CompoundTag d = data().copy();
        d.remove("active");
        resetProgress(d);
        d.putLong("target", pos.asLong());
        d.putString("dimension", bot.level().dimension().location().toString());
        d.remove("recipient");
        d.remove("name");
        save(d);
        bot.getNavigation().stop();
        bot.runner().reset();
    }

    public void setSample(int slot, ItemStack stack) {
        if (!supported(bot.getJob()) || bring.active() || slot < 0 || slot >= samples.length || stack.isEmpty()) return;
        var encoded = stack.copyWithCount(1).save(bot.registryAccess());
        if (encoded.sizeInBytes() > 8192) return;
        var d = data().copy();
        if (encoded.equals(d.get("slot" + slot)) && !d.contains("tag" + slot) && d.getInt("filter") != 0) return;
        d.put("slot" + slot, encoded);
        d.remove("tag" + slot);
        if (d.getInt("filter") == 0) d.putInt("filter", 1);
        d.remove("active");
        resetProgress(d);
        save(d);
        bot.getNavigation().stop();
        bot.runner().reset();
        nextTick = 0;
    }

    public void edit(ServerPlayer owner, int action, int value) {
        if (action >= BringOrder.RESOURCE) {
            // only a new request can be refused: calling one off always works
            boolean request = action == BringOrder.TOGGLE && bring.supported() && !bring.active() && !bot.runner().isDelivering();
            if (!request || !bot.rebel().refuses(owner)) bring.edit(action, value);
            return;
        }
        if (bring.active()) return;
        if (!supported(bot.getJob()) || (action >= TARGET && !delivery())) return;
        CompoundTag d = data().copy();
        if (action != START) {
            d.remove("active");
            resetProgress(d);
        }
        // a changed or restarted order speaks for itself again
        nextToast = 0;
        told = 0;
        switch (action) {
            case SAMPLE -> {
                if (value < 0 || value >= owner.containerMenu.slots.size()) return;
                ItemStack stack = owner.containerMenu.getSlot(value).getItem();
                int i = 0;
                while (i < samples.length && !sample(i).isEmpty()) i++;
                setSample(i, stack);
                return;
            }
            case CLEAR, TAG -> {
                if (value < 0 || value >= samples.length) return;
                String key = "tag" + value;
                if (action == CLEAR) {
                    d.remove("slot" + value);
                    d.remove("amount" + value);
                    d.remove(key);
                } else {
                    var tags = sample(value).getTags().map(t -> t.location().toString()).sorted().toList();
                    int index = tags.indexOf(d.getString(key)) + 1;
                    if (index < tags.size()) d.putString(key, tags.get(index));
                    else d.remove(key);
                }
            }
            case SET_FILTER -> { if (value < 0 || value > 2) return; d.putInt("filter", value); }
            case FILTER -> d.putInt("filter", (d.getInt("filter") + 1) % 3);
            case EXACT -> d.putBoolean("exact", !d.getBoolean("exact"));
            case TARGET -> {
                if (bot.getChest() == null) return;
                destination(bot.getChest());
                return;
            }
            case PLAYER -> {
                // anyone here may be picked; a player who cannot command this Bubie is asked before anything reaches them
                // The owner comes first, then whoever is nearest, so the first presses offer the likely choices.
                var players = owner.serverLevel().players().stream().filter(p -> !p.isSpectator())
                        .sorted(java.util.Comparator.comparingDouble(p -> p == owner ? -1 : p.distanceToSqr(owner))).toList();
                if (players.isEmpty()) return;
                int index = d.hasUUID("recipient") ? players.indexOf(owner.serverLevel().getPlayerByUUID(d.getUUID("recipient"))) : -1;
                var player = players.get((index + 1) % players.size());
                d.putUUID("recipient", player.getUUID());
                d.putString("name", player.getGameProfile().getName());
                d.remove("target");
                if (d.getInt("kind") == 2) d.putInt("kind", 0);
            }
            case SPLIT -> {
                if (d.getInt("filter") != 1) return;
                d.putBoolean("split", !split(d));
            }
            case SLOT_AMOUNT, SLOT_AMOUNT + 1, SLOT_AMOUNT + 2, SLOT_AMOUNT + 3, SLOT_AMOUNT + 4 -> {
                int slot = action - SLOT_AMOUNT;
                if (!split(d) || !d.contains("slot" + slot)) return;
                d.putInt("amount" + slot, Math.clamp(quota(d, slot) + Math.clamp(value, -64, 64), 1, 4096));
            }
            case AMOUNT -> {
                d.putInt("amount", Math.clamp(amount(d) + Math.clamp(value, -64, 64), 1, 4096));
                if (d.contains("min")) d.putInt("min", Math.min(d.getInt("min"), amount(d) - 1));
            }
            case MIN -> {
                if (d.getInt("kind") != 2 || split(d)) return;
                d.putInt("min", Math.clamp(minimum(d) + Math.clamp(value, -64, 64), 0, amount(d) - 1));
            }
            case KIND -> d.putInt("kind", (d.getInt("kind") + 1) % (d.hasUUID("recipient") ? 2 : 3));
            case START -> {
                if (!d.hasUUID("recipient") && !d.contains("target")) return;
                if (!d.getBoolean("active")) {
                    if (duplicateQuota()) return;
                    if (d.hasUUID("recipient")) DeliveryConsent.get(owner.server).retry(d.getUUID("recipient"), owner.getUUID());
                    if (complete(d)) resetProgress(d);
                    bot.setMode(Mode.WORK);
                }
                bot.activity.add(d.getBoolean("active") ? "paused" : "route");
                d.putBoolean("active", !d.getBoolean("active"));
            }
            default -> { return; }
        }
        save(d);
        bot.getNavigation().stop();
        bot.runner().reset();
        nextTick = 0;
        announced = false;
    }

    /** Tells the player who will get the cargo that it is on its way and about when it arrives: once a trip, not for short ones. */
    private void announce(ServerPlayer player, CompoundTag d, long now) {
        if (announced || bot.getStatus() != Status.DEPOSITING) return;
        announced = true;
        double distance = Math.sqrt(bot.distanceToSqr(player));
        if (distance < ANNOUNCE_FROM || now < nextAnnounce) return;
        nextAnnounce = now + 600;
        ItemStack icon = ItemStack.EMPTY;
        int count = 0;
        boolean mixed = false;
        for (int i = 0; i < bot.getUnlockedSlots(); i++) {
            ItemStack cargo = bot.storage().getItem(i);
            if (bucket(d, cargo) < 0) continue;
            if (icon.isEmpty()) icon = cargo.copyWithCount(1);
            if (ItemStack.isSameItemSameComponents(icon, cargo)) count += cargo.getCount();
            else mixed = true;
        }
        var path = bot.getNavigation().getPath();
        if (path != null && path.canReach()) distance = Math.max(distance, path.getNodeCount() - path.getNextNodeIndex());
        PacketDistributor.sendToPlayer(player, ReturnPayload.onTheWay(bot, icon, count, mixed, secondsFor(distance)));
    }

    /** About how long this Bubie walks that far, in seconds. A mob covers 2.16 times its speed squared each tick. */
    public int secondsFor(double blocks) {
        double speed = bot.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        return (int) Math.ceil(blocks / Math.max(0.1, 20 * 2.16 * speed * speed));
    }

    /** A player gets a delivery if they could command this Bubie anyway, or have accepted deliveries from its owner. */
    private boolean mayReceive(ServerLevel level, net.minecraft.world.entity.player.Player player) {
        UUID owner = bot.getOwnerUUID();
        return bot.canCommand(player) || owner != null && DeliveryConsent.get(level.getServer()).allows(player.getUUID(), owner);
    }

    private static String ownerName(ServerLevel level, UUID owner) {
        var online = level.getServer().getPlayerList().getPlayer(owner);
        if (online != null) return online.getGameProfile().getName();
        var cache = level.getServer().getProfileCache();
        return cache == null ? "" : cache.get(owner).map(com.mojang.authlib.GameProfile::getName).orElse("");
    }

    /** Every line of the order together: how many it asks for and how many have arrived. */
    private static int total(CompoundTag d) {
        if (!split(d)) return quota(d, -1);
        int n = 0;
        for (int i = 0; i < 5; i++) if (d.contains("slot" + i)) n += quota(d, i);
        return n;
    }

    private static int sent(CompoundTag d) {
        if (!split(d)) return delivered(d, -1);
        int n = 0;
        for (int i = 0; i < 5; i++) if (d.contains("slot" + i)) n += delivered(d, i);
        return n;
    }

    /**
     * The delivery to a player cannot go on. The status says why, and the owner gets one toast per reason: without it
     * they would only find out by opening the menu.
     */
    private void waiting(ServerLevel level, CompoundTag d, Status status, int reason) {
        waitFor(status);
        if (told == reason || bot.getOwnerUUID() == null) return;
        told = reason;
        var owner = level.getServer().getPlayerList().getPlayer(bot.getOwnerUUID());
        int goal = d.getInt("kind") == 2 ? 0 : total(d);
        if (owner != null) {
            PacketDistributor.sendToPlayer(owner, ReturnPayload.player(bot, reason, d.getString("name"), ItemStack.EMPTY, 0,
                    goal == 0 ? 0 : sent(d), goal));
        }
    }

    private void waitFor(Status status) {
        bot.getNavigation().stop();
        bot.setStatus(status);
        if (status != Status.STUCK) goal = null;
        nextTick = bot.level().getGameTime() + 40;
    }

    private boolean approach(Vec3 pos, Status status) {
        bot.setStatus(status);
        double distance = Math.sqrt(bot.distanceToSqr(pos));
        if (!pos.equals(goal) || distance < closest - 1) {
            goal = pos;
            closest = distance;
            closerAt = bot.level().getGameTime();
        }
        if (distance <= 2.8) {
            goal = null;
            bot.getNavigation().stop();
            return true;
        }
        if (!bot.getNavigation().moveTo(pos.x, pos.y, pos.z, 1.0)) waitFor(Status.STUCK);
        return false;
    }

    private boolean sameChest(ServerLevel level, BlockPos src, BlockPos dest) {
        if (dest == null) return false;
        BlockState state = level.getBlockState(src);
        return src.equals(dest) || state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && src.relative(ChestBlock.getConnectedDirection(state)).equals(dest);
    }

    public void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (now < nextTick) return;
        nextTick = now + 10;
        CompoundTag d = data();
        if (!d.getBoolean("active")) { waitFor(complete(d) ? Status.DONE : Status.IDLE); return; }
        BlockPos dest = d.contains("target") ? BlockPos.of(d.getLong("target")) : null;
        var player = d.hasUUID("recipient") ? level.getPlayerByUUID(d.getUUID("recipient")) : null;
        IItemHandler target = null;
        if (dest != null) {
            if (!level.dimension().location().toString().equals(d.getString("dimension")) || !level.isLoaded(dest)
                    || (target = CourierJob.destinationHandler(level, dest)) == null) { waitFor(Status.NO_TARGET); return; }
        } else if (player == null || player.level() != level || !player.isAlive() || player.isSpectator()
                || bot.distanceToSqr(player) > 128 * 128) {
            waiting(level, d, Status.NO_RECIPIENT, ReturnPayload.AWAY);
            return;
        } else if (!mayReceive(level, player)) {
            UUID owner = bot.getOwnerUUID();
            DeliveryConsent consent = DeliveryConsent.get(level.getServer());
            if (owner != null && consent.declined(player.getUUID(), owner)) {
                // a "no" pauses the order; pressing Start again asks again
                waiting(level, d, Status.NEEDS_CONSENT, ReturnPayload.DECLINED);
                CompoundTag paused = d.copy();
                paused.remove("active");
                save(paused);
                bot.activity.add("paused");
                return;
            }
            if (owner != null) consent.ask((ServerPlayer) player, owner, ownerName(level, owner), now);
            waiting(level, d, Status.NEEDS_CONSENT, ReturnPayload.CONSENT);
            return;
        }

        if (target == null) target = new PlayerMainInvWrapper(player.getInventory());
        int[] left = remaining(d, target);
        boolean refill = filling(d, left[0]);
        d = data();
        if (!refill || java.util.Arrays.stream(left).noneMatch(n -> n > 0)) { waitFor(Status.DONE); return; }
        boolean blocked = false;
        for (int i = 0; i < bot.getUnlockedSlots(); i++) {
            ItemStack cargo = bot.storage().getItem(i);
            int index = bucket(d, cargo);
            if (index < 0 || left[index] <= 0) continue;
            if (!approach(dest == null ? player.position() : Vec3.atCenterOf(dest), Status.DEPOSITING)) {
                if (player instanceof ServerPlayer to) announce(to, d, now);
                return;
            }
            int count = Math.min(left[index], cargo.getCount());
            ItemStack offer = cargo.copyWithCount(count);
            offer = ItemHandlerHelper.insertItemStacked(target, offer, false);
            int moved = count - offer.getCount();
            if (moved <= 0) { blocked = true; continue; }
            ItemStack icon = cargo.copyWithCount(1);
            bot.activity.add("delivered", icon.getItem(), moved);
            bot.storage().removeItem(i, moved);
            bot.spendEnergy(1);
            boolean finished = false;
            if (d.getInt("kind") != 2) {
                CompoundTag progress = d.copy();
                progress.putInt(counter(index - 1), delivered(d, index - 1) + moved);
                if (complete(progress)) {
                    if (d.getInt("kind") == 0) {
                        finished = true;
                        progress.remove("active");
                    } else resetProgress(progress);
                }
                save(progress);
            }
            told = 0;
            if ((finished || now >= nextToast) && bot.getOwnerUUID() != null) {
                var owner = level.getServer().getPlayerList().getPlayer(bot.getOwnerUUID());
                boolean other = player != null && !player.getUUID().equals(bot.getOwnerUUID());
                int goal = d.getInt("kind") == 2 ? 0 : total(d), done = goal == 0 ? 0 : Math.min(goal, sent(d) + moved);
                if (owner != null) {
                    PacketDistributor.sendToPlayer(owner, other
                            ? ReturnPayload.player(bot, ReturnPayload.TO_PLAYER, d.getString("name"), icon, moved, done, goal)
                            : ReturnPayload.delivered(bot, icon, moved));
                }
                // the player who gets the items is told too, and by whom
                if (other) {
                    PacketDistributor.sendToPlayer((ServerPlayer) player, ReturnPayload.player(bot, ReturnPayload.RECEIVED,
                            ownerName(level, bot.getOwnerUUID()), icon, moved, 0, 0));
                }
                nextToast = now + 200;
            }
            return;
        }
        if (blocked) {
            if (dest == null) waiting(level, d, Status.RECIPIENT_FULL, ReturnPayload.FULL);
            else waitFor(Status.TARGET_FULL);
            return;
        }
        if (dest != null && d.getInt("kind") == 2) {
            int[] coming = incoming(level, d, dest, target);
            for (int i = 0; i < left.length; i++) left[i] -= coming[i];
            if (java.util.Arrays.stream(left).noneMatch(n -> n > 0)) { waitFor(Status.NOTHING_TO_DO); return; }
        }
        BlockPos src = bot.getChest();
        if (src == null || !level.isLoaded(src) || sameChest(level, src, dest)) { waitFor(Status.NO_SOURCE); return; }
        if (!approach(Vec3.atCenterOf(src), Status.FETCHING)) return;
        IItemHandler source = CourierJob.source(level, src);
        if (source == null) { waitFor(Status.NO_SOURCE); return; }
        int free = 0;
        while (free < bot.getUnlockedSlots() && !bot.storage().getItem(free).isEmpty()) free++;
        if (free == bot.getUnlockedSlots()) { waitFor(Status.INVENTORY_FULL); return; }
        // Fill up before leaving, up to five stacks. Reserve one accepting destination slot per stack in this trip.
        boolean full = false, loaded = false;
        var reserved = new java.util.HashSet<Integer>();
        for (int i = 0; i < source.getSlots(); i++) {
            ItemStack peek = source.extractItem(i, 64, true);
            int index = bucket(d, peek);
            if (index < 0 || left[index] <= 0) continue;
            int count = Math.min(left[index], Math.min(peek.getCount(), peek.getMaxStackSize()));
            int destinationSlot = -1, accepted = 0;
            for (int slot = 0; slot < target.getSlots(); slot++) {
                if (reserved.contains(slot)) continue;
                int fits = count - target.insertItem(slot, peek.copyWithCount(count), true).getCount();
                if (fits > accepted) {
                    accepted = fits;
                    destinationSlot = slot;
                    if (fits == count) break;
                }
            }
            count = accepted;
            if (count <= 0) { full = true; continue; }
            ItemStack taken = source.extractItem(i, count, false);
            if (taken.isEmpty()) continue;
            bot.storage().setItem(free, taken);
            bot.spendEnergy(1);
            loaded = true;
            announced = false;
            reserved.add(destinationSlot);
            left[index] -= taken.getCount();
            do { free++; } while (free < bot.getUnlockedSlots() && !bot.storage().getItem(free).isEmpty());
            if (free == bot.getUnlockedSlots() || reserved.size() >= samples.length || !bot.hasEnergy()) return;
            i--; // the same slot may hold more: part of the stack went to another place, or it is a deep one
        }
        if (loaded) return;
        if (full && dest == null) waiting(level, d, Status.RECIPIENT_FULL, ReturnPayload.FULL);
        else waitFor(full ? Status.TARGET_FULL : Status.NOTHING_TO_DO);
    }
}
