package com.bubie.client;

import com.bubie.Bubie;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.CourierMode;
import com.bubie.entity.JobType;
import com.bubie.entity.Look;
import com.bubie.entity.Mode;
import com.bubie.entity.Status;
import com.bubie.menu.BubieMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.bubie.network.ReturnPayload;
import java.util.UUID;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;

/**
 * DEV ONLY: the Bubie menu in every state worth looking at, one screenshot each (-Dbubie.uiShots=true, in the
 * disposable BubieUiQa world). The Bubies are client-side fixtures: no packets and no world changes.
 * A shot is a casing colour, a GUI scale, a tab, and what the Bubie is doing.
 */
@EventBusSubscriber(modid = Bubie.MOD_ID, value = Dist.CLIENT)
public final class UiShots {
    private record Shot(String name, int shell, int scale, int tab, JobType job, String state) {
    }

    /** Tabs: 0 Status, 1 Job, 2 Area, 3 DJ. Shells: 0 ivory, 2 lavender, 6 lemon, 7 charcoal (see Look.SHELLS). */
    private static final List<Shot> SHOTS = List.of(
            new Shot("delivery_done_lavender_x3", 2, 3, 1, JobType.COURIER, "done"),
            new Shot("delivery_paused_charcoal", 7, 2, 1, JobType.COURIER, "paused"),
            new Shot("delivery_no_target_lemon", 6, 2, 1, JobType.COURIER, "no_target"),
            new Shot("delivery_split_running_mint", 4, 2, 1, JobType.COURIER, "split"),
            new Shot("delivery_stock_minimum_ivory", 0, 2, 1, JobType.COURIER, "stock_min"),
            new Shot("delivery_stock_minimum_pink_x3", 1, 3, 1, JobType.COURIER, "stock_min"),
            new Shot("delivery_stock_blue", 3, 2, 1, JobType.COURIER, "stock"),
            new Shot("delivery_full_ivory", 0, 2, 1, JobType.COURIER, "target_full"),
            new Shot("delivery_full_minimum_pink_x3", 1, 3, 1, JobType.COURIER, "stock_target_full"),
            new Shot("delivery_no_source_blue_x3", 3, 3, 1, JobType.COURIER, "no_source"),
            new Shot("status_full_ivory_x3", 0, 3, 0, JobType.COURIER, "target_full"),
            new Shot("status_no_source_lemon", 6, 2, 0, JobType.COURIER, "no_source"),
            new Shot("bring_idle_ivory", 0, 2, 1, JobType.MINER, "idle"),
            new Shot("bring_active_blue", 3, 2, 1, JobType.MINER, "active"),
            new Shot("filters_farmer_peach", 5, 2, 1, JobType.FARMER, "filters"),
            new Shot("jobs_digger_lemon", 6, 2, 1, JobType.DIGGER, "grid"),
            new Shot("jobs_grid_pink", 1, 2, 1, JobType.COURIER, "grid"),
            new Shot("status_ivory", 0, 2, 0, JobType.MINER, "idle"),
            new Shot("status_charcoal_x3", 7, 3, 0, JobType.GUARD, "idle"),
            new Shot("area_lavender", 2, 2, 2, JobType.LUMBERJACK, "idle"),
            new Shot("dj_mint", 4, 2, 3, JobType.NONE, "idle"));

    private static final int SETTLE = 12;
    private static int tick;

    @SubscribeEvent
    static void update(ClientTickEvent.Post event) throws ReflectiveOperationException {
        if (!Boolean.getBoolean("bubie.uiShots")) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
        mc.options.pauseOnLostFocus = false;
        tick++;
        int step = tick - 50, index = step / SETTLE;
        if (step < 0) return;
        if (index >= SHOTS.size()) {
            toasts(mc, step - SHOTS.size() * SETTLE);
            return;
        }
        Shot shot = SHOTS.get(index);
        if (step % SETTLE == 0) open(mc, shot);
        if (step % SETTLE == SETTLE - 2) {
            Screenshot.grab(mc.gameDirectory, shot.name() + ".png", mc.getMainRenderTarget(), c -> {});
        }
    }

    private static ReturnPayload toast(String name, int shell, ItemStack icon, int count, boolean mixed, boolean delivered, int kind,
                                       String other, int done, int goal) {
        return new ReturnPayload(UUID.randomUUID(), name, new Look(shell, 1, 0, 3, 4).pack(), 0, icon, count, mixed, delivered, kind,
                other, done, goal);
    }

    /**
     * After the menus: every kind of toast as screenshots. Batches: the good news, the problems, the hard layouts
     * (long names, other scripts, big counts, one toast updated twice), then the same at GUI scale 3 and 4.
     */
    private static void toasts(Minecraft mc, int t) {
        if (t == 0) mc.setScreen(null);
        ItemStack none = ItemStack.EMPTY, coal = new ItemStack(Items.COAL);
        int plain = ReturnPayload.PLAIN;
        List<List<ReturnPayload>> batches = List.of(
                List.of(toast("Bubao", 0, coal, 34, false, true, plain, "", 0, 0),
                        toast("Bubao", 4, coal, 12, false, true, ReturnPayload.TO_PLAYER, "Bob", 12, 24),
                        toast("Bubao", 7, new ItemStack(Items.GLOWSTONE_DUST), 16, false, true, ReturnPayload.RECEIVED, "Alice", 0, 0)),
                List.of(toast("Bubao", 5, new ItemStack(Items.OAK_LOG), 24, false, false, ReturnPayload.ON_THE_WAY, "", 18, 0),
                        toast("", 2, new ItemStack(Items.RAW_IRON), 64, true, false, plain, "", 0, 0),
                        toast("Bubao", 6, new ItemStack(Items.DIAMOND), 1, false, true, plain, "", 0, 0),
                        toast("Bubao", 1, new ItemStack(Items.OAK_LOG), 24, false, true, ReturnPayload.RECEIVED, "ocram1147", 0, 0)),
                List.of(toast("Bubao", 0, none, 0, false, false, ReturnPayload.FULL, "Bob", 12, 24),
                        toast("Bubao", 7, none, 0, false, false, ReturnPayload.AWAY, "Bob", 0, 16),
                        toast("Bubao", 1, none, 0, false, false, ReturnPayload.DECLINED, "Bob", 0, 16),
                        toast("", 2, none, 0, false, false, ReturnPayload.CONSENT, "a_very_long_name16", 0, 40)),
                List.of(toast("Ronaldinha Gaucha da Silva Sauro", 2, new ItemStack(Items.POLISHED_BLACKSTONE_BRICK_STAIRS), 1280, false, true,
                                ReturnPayload.TO_PLAYER, "a_very_long_name16", 1280, 4096),
                        toast("\u0411\u0443\u0431\u0438 \u30d6\u30d3\u30a8 \u5c0f\u52a9\u624b", 5, new ItemStack(Items.COBBLESTONE), 40960, true, true, plain, "", 0, 0)),
                List.of(toast("Bubao", 0, coal, 34, false, true, plain, "", 0, 0),
                        toast("Bubao", 7, none, 0, false, false, ReturnPayload.FULL, "Bob", 12, 24),
                        toast("Bubao", 2, coal, 12, false, true, ReturnPayload.TO_PLAYER, "Bob", 12, 24)),
                List.of(toast("Bubao", 0, coal, 34, false, true, plain, "", 0, 0),
                        toast("Bubao", 7, none, 0, false, false, ReturnPayload.FULL, "Bob", 12, 24),
                        toast("Bubao", 2, coal, 12, false, true, ReturnPayload.TO_PLAYER, "Bob", 12, 24)));
        int[] scale = {2, 2, 2, 2, 3, 4};
        for (int i = 0; i < batches.size(); i++) {
            int at = i * 170;
            if (t == at) {
                mc.options.guiScale().set(scale[i]);
                mc.resizeDisplay();
            }
            if (t == at + 5) batches.get(i).forEach(ReturnToast::show);
            if (i == 3 && (t == at + 12 || t == at + 20)) {
                // one Bubie, three transfers of the same item while its toast is up: one toast, counting 12, 24, 36
                UUID same = new UUID(7, 7);
                int n = t == at + 12 ? 24 : 36;
                if (t == at + 12) ReturnToast.show(new ReturnPayload(same, "Trio", new Look(4, 1, 0, 3, 4).pack(), 0, coal, 12, false, true,
                        ReturnPayload.TO_PLAYER, "Bob", 12, 36));
                ReturnToast.show(new ReturnPayload(same, "Trio", new Look(4, 1, 0, 3, 4).pack(), 0, coal, 12, false, true,
                        ReturnPayload.TO_PLAYER, "Bob", n, 36));
            }
            if (t == at + 45) Screenshot.grab(mc.gameDirectory, "toasts_" + (i + 1) + ".png", mc.getMainRenderTarget(), c -> {});
        }
        if (t == batches.size() * 170) mc.stop();
    }

    private static void open(Minecraft mc, Shot shot) throws ReflectiveOperationException {
        mc.options.guiScale().set(shot.scale());
        mc.resizeDisplay();
        BubieEntity bot = Bubie.BUBIE_ENTITY.get().create(mc.level);
        bot.setOwnerUUID(mc.player.getUUID());
        bot.setLook(new Look(shot.shell(), 1, 0, 3, 4));
        bot.setCustomName(Component.literal("Bubao"));
        bot.setJob(shot.job());
        bot.setCourierMode(CourierMode.DELIVERY);
        bot.setEnergy(40000);
        bot.setOrderData(orders(mc, bot, shot));
        for (Status stop : Status.values()) {
            if (!stop.problem || !shot.state().endsWith(stop.name().toLowerCase())) continue;
            bot.setMode(Mode.WORK);
            bot.setStatus(stop);
        }
        var menu = new BubieMenu(0, mc.player.getInventory(), bot);
        if (bot.getStatus().problem) menu.getSlot(0).set(new ItemStack(Items.OAK_LOG, 24));
        var screen = new BubieScreen(menu, mc.player.getInventory(), bot.getDisplayName());
        BubieScreen.selectTab(shot.tab());
        if (shot.tab() == 1 && !shot.state().equals("grid")) {
            var edit = BubieScreen.class.getDeclaredField("editing");
            edit.setAccessible(true);
            edit.set(screen, bot.getJob());
        }
        mc.setScreen(screen);
    }

    private static CompoundTag orders(Minecraft mc, BubieEntity bot, Shot shot) {
        var all = new CompoundTag();
        var d = new CompoundTag();
        String state = shot.state();
        if (shot.job() == JobType.COURIER) {
            if (!state.equals("no_target")) {
                d.putString("name", "ocram1147");
                d.putUUID("recipient", mc.player.getUUID());
            }
            d.putInt("filter", 1);
            d.putInt("done", state.equals("done") ? 64 : 24);
            d.put("slot0", Items.COAL.getDefaultInstance().save(bot.registryAccess()));
            d.put("slot1", Items.GLOWSTONE_DUST.getDefaultInstance().save(bot.registryAccess()));
            if (state.equals("split")) {
                d.putBoolean("split", true);
                d.putBoolean("active", true);
                d.putInt("kind", 2);
            }
            if (state.endsWith("full") || state.endsWith("source")) d.putBoolean("active", true);
            if (state.startsWith("stock")) {
                d.putBoolean("active", true);
                d.putInt("kind", 2);
                d.putInt("amount", 256);
                if (!state.equals("stock")) d.putInt("min", 224);
            }
            all.put("COURIER", d);
        } else if (state.equals("active")) {
            d.putBoolean("active", true);
            d.putInt("qty", 64);
            d.putInt("sent", 37);
            all.put("BringMINER", d);
        } else if (state.equals("filters")) {
            d.putInt("filter", 2);
            d.put("slot0", Items.WHEAT_SEEDS.getDefaultInstance().save(bot.registryAccess()));
            all.put(shot.job().name(), d);
        }
        return all;
    }

    private UiShots() {
    }
}
