package com.bubie.client;

import com.bubie.Bubie;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.CourierMode;
import com.bubie.entity.JobType;
import com.bubie.entity.Status;
import com.bubie.job.Orders;
import com.bubie.menu.BubieMenu;
import com.bubie.network.BubieCommandPayload;
import com.bubie.network.OrderPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * DEV ONLY: a delivery to another player, played by two real clients on a real server
 * (-Dbubie.duo=alice on the owner's client, -Dbubie.duo=bob on the receiver's). Alice places a Bubie, loads it through
 * the menu and sends the same packets the menu's buttons send; both clients log what they see ("DUO ...") and take
 * screenshots when a toast shows. Needs an operator Alice; she sets the rest up with commands, and answers for Bob with
 * {@code execute as Bob run bubie accept Alice}, the command his [Accept] in chat runs.
 */
@EventBusSubscriber(modid = Bubie.MOD_ID, value = Dist.CLIENT)
public final class DuoTest {
    private static final Logger LOG = LoggerFactory.getLogger("DUO");
    private static final String ROLE = System.getProperty("bubie.duo", "");

    private record Step(String name, int timeout, BooleanSupplier done) {
    }

    private static final List<Step> steps = new ArrayList<>();
    private static int index, waited, tick, shotAt = -1, toasts;
    private static String shotName;
    private static com.bubie.network.ReturnPayload lastNews;
    private static BubieEntity bot;
    private static String lastSeen = "";

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    private static void shot(String name) {
        Screenshot.grab(mc().gameDirectory, name + ".png", mc().getMainRenderTarget(), c -> {});
        LOG.info("DUO {} shot {}", ROLE, name);
    }

    private static int count(Item item) {
        int n = 0;
        var inv = mc().player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
        return n;
    }

    @SubscribeEvent
    static void update(ClientTickEvent.Post event) {
        if (ROLE.isEmpty()) return;
        var mc = mc();
        if (mc.player == null || mc.level == null) return;
        mc.options.pauseOnLostFocus = false;
        tick++;
        // every toast of ours, on either client: what it says, and a picture of it (a toast is keyed by its Bubie, and
        // rewritten in place while it is up, so it is the payload that tells news apart)
        ReturnToast toast = null;
        for (var e : mc.level.entitiesForRendering()) {
            if (toast == null && e instanceof BubieEntity b) toast = mc.getToasts().getToast(ReturnToast.class, b.getUUID());
        }
        if (toast != null && toast.payload() != lastNews) {
            lastNews = toast.payload();
            var p = toast.payload();
            LOG.info("DUO {} TOAST kind={} other='{}' count={} item={} progress={}/{}", ROLE, p.kind(), p.other(), p.count(),
                    p.icon().getItem(), p.done(), p.goal());
            shotAt = tick + 14;
            shotName = "toast_" + ROLE + "_" + ++toasts;
        }
        if (tick == shotAt) shot(shotName);
        if (ROLE.equals("bob")) {
            if (tick % 150 == 75 && tick != shotAt) shot("bob_every_" + tick);
            if (tick % 10 == 0) {
                String seen = "coal=" + count(Items.COAL) + " glowstone=" + count(Items.GLOWSTONE_DUST) + " stone=" + count(Items.STONE)
                        + " creative=" + mc.player.isCreative();
                if (!seen.equals(lastSeen)) {
                    LOG.info("DUO bob {}", lastSeen = seen);
                    shotAt = tick + 14;
                    shotName = "bob_" + tick;
                }
            }
            return;
        }
        if (steps.isEmpty()) script(mc.player);
        if (index >= steps.size()) return;
        Step step = steps.get(index);
        if (step.done().getAsBoolean()) {
            LOG.info("DUO alice ok   {} ({} ticks){}", step.name(), waited, state());
            index++;
            waited = 0;
        } else if (++waited > step.timeout()) {
            LOG.info("DUO alice FAIL {} (gave up after {} ticks){}", step.name(), waited, state());
            index++;
            waited = 0;
        }
    }

    private static String state() {
        if (bot == null) return "";
        var d = bot.orders().data();
        return " | status=" + bot.getStatus() + " mode=" + bot.getMode() + " to=" + d.getString("name") + " active=" + d.getBoolean("active")
                + " sent=" + Orders.delivered(d, -1) + "/" + Orders.quota(d, -1);
    }

    private static void cmd(String... commands) {
        for (String c : commands) mc().player.connection.sendCommand(c);
    }

    private static void then(String name, Runnable action) {
        steps.add(new Step(name, 1, () -> {
            action.run();
            return true;
        }));
    }

    private static void until(String name, int timeout, BooleanSupplier done) {
        steps.add(new Step(name, timeout, done));
    }

    private static void pause(int ticks) {
        int[] left = {ticks};
        steps.add(new Step("wait " + ticks, ticks + 5, () -> --left[0] <= 0));
    }

    private static void order(int action, int value) {
        PacketDistributor.sendToServer(new OrderPayload(bot.getId(), bot.getJob().ordinal(), action, value));
    }

    private static void command(int command, int value) {
        PacketDistributor.sendToServer(new BubieCommandPayload(bot.getId(), command, value));
    }

    private static BubieMenu menu() {
        return mc().player.containerMenu instanceof BubieMenu m ? m : null;
    }

    /** Moves a whole stack from the player's inventory into a cargo slot, with the two clicks a player makes. */
    private static void load(Item item, int cargoSlot) {
        var menu = menu();
        for (var slot : menu.slots) {
            if (slot.container == mc().player.getInventory() && slot.getItem().is(item)) {
                mc().gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0, ClickType.PICKUP, mc().player);
                mc().gameMode.handleInventoryMouseClick(menu.containerId, cargoSlot, 0, ClickType.PICKUP, mc().player);
                return;
            }
        }
    }

    private static void openMenu() {
        // walk up to it first, as a player would: the menu only opens within reach
        then("go to the Bubie", () -> cmd("tp @s @e[type=bubie:bubie,limit=1,sort=nearest]"));
        pause(15);
        int[] tries = {0};
        until("open the menu", 300, () -> {
            if (menu() != null && mc().screen instanceof BubieScreen) return true;
            if (tries[0]++ % 40 == 0) mc().gameMode.interact(mc().player, bot, InteractionHand.MAIN_HAND);
            return false;
        });
        then("show the orders", () -> {
            BubieScreen.selectTab(1);
            try {
                var edit = BubieScreen.class.getDeclaredField("editing");
                edit.setAccessible(true);
                edit.set(mc().screen, bot.getJob());
            } catch (ReflectiveOperationException ignored) {
            }
        });
    }

    private static void script(LocalPlayer p) {
        until("be an operator, with Bob online", 2400, () -> p.hasPermissions(2) && mc().level.players().size() >= 2);
        then("set the scene", () -> cmd("gamemode survival", "tp @s 0.5 -60 0.5 0 25", "clear @s", "kill @e[type=bubie:bubie]",
                "kill @e[type=item]", "gamemode survival Bob", "tp Bob 0.5 -60 7.5 180 10", "clear Bob", "give @s bubie:bubie",
                "give @s coal 64", "give @s glowstone_dust 16", "time set noon", "gamerule doDaylightCycle false",
                "gamerule doMobSpawning false", "weather clear", "difficulty peaceful"));
        until("have the Bubie item", 200, () -> count(Bubie.BUBIE_ITEM.get()) == 1 && count(Items.COAL) == 64);
        then("place the Bubie", () -> {
            var inv = p.getInventory();
            for (int i = 0; i < 9; i++) if (inv.getItem(i).is(Bubie.BUBIE_ITEM.get())) inv.selected = i;
            BlockPos pos = p.blockPosition().below().south(2);
            mc().gameMode.useItemOn(p, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false));
        });
        until("see the Bubie", 200, () -> {
            for (var e : mc().level.entitiesForRendering()) {
                if (e instanceof BubieEntity b && b.isOwnedBy(p)) bot = b;
            }
            return bot != null;
        });
        pause(60);

        // A: 40 of its 64 coal to Bob, an ordinary survival player who has to accept first
        openMenu();
        then("load coal and glowstone", () -> {
            LOG.info("DUO alice open cargo slots={}", menu().openSlots());
            load(Items.COAL, 0);
            load(Items.GLOWSTONE_DUST, 1);
        });
        until("cargo arrived", 100, () -> menu().getSlot(0).getItem().is(Items.COAL) && menu().getSlot(1).getItem().is(Items.GLOWSTONE_DUST));
        then("job: Courier", () -> command(BubieCommandPayload.SET_JOB, JobType.COURIER.ordinal()));
        until("is a Courier", 100, () -> bot.getJob() == JobType.COURIER);
        then("mode: Delivery", () -> command(BubieCommandPayload.SET_COURIER_MODE, CourierMode.DELIVERY.ordinal()));
        until("delivers", 100, () -> bot.getCourierMode() == CourierMode.DELIVERY);
        then("sample: coal", () -> order(Orders.SAMPLE, 0));
        until("coal is the sample", 100, () -> bot.orders().sample(0).is(Items.COAL));
        pickBob("A");
        then("amount 40", () -> order(Orders.AMOUNT, -24));
        until("amount is 40", 100, () -> Orders.quota(bot.orders().data(), -1) == 40);
        then("Start", () -> order(Orders.START, 0));
        until("A: waits for Bob to accept", 200, () -> bot.getStatus() == Status.NEEDS_CONSENT);
        pause(10);
        then("picture", () -> shot("a1_alice_waiting_for_consent"));
        then("close", p::closeContainer);
        pause(100);
        then("A: before Bob answers", () -> LOG.info("DUO alice A unanswered{}", state()));
        then("Bob accepts", () -> cmd("execute as Bob run bubie accept Alice"));
        until("A: 40 delivered", 1200, () -> Orders.delivered(bot.orders().data(), -1) == 40);
        pause(100);
        then("A: after", () -> LOG.info("DUO alice A done{}", state()));

        // B: Bob has room for 12 only; the order asks for 24
        then("fill Bob's inventory", () -> {
            cmd("clear Bob", "item replace entity Bob container.0 with coal 52");
            for (int i = 1; i < 36; i++) cmd("item replace entity Bob container." + i + " with stone 64");
        });
        pause(40);
        openMenu();
        then("amount 24", () -> order(Orders.AMOUNT, -16));
        until("amount is 24", 100, () -> Orders.quota(bot.orders().data(), -1) == 24 && Orders.delivered(bot.orders().data(), -1) == 0);
        then("Start", () -> order(Orders.START, 0));
        until("order is active", 100, () -> bot.orders().data().getBoolean("active"));
        then("close", p::closeContainer);
        until("B: 12 delivered", 1200, () -> Orders.delivered(bot.orders().data(), -1) == 12);
        until("B: says Bob is full", 400, () -> bot.getStatus() == Status.RECIPIENT_FULL);
        pause(160);
        then("B: while Bob is full", () -> LOG.info("DUO alice B full{}", state()));
        then("free Bob's inventory", () -> cmd("clear Bob stone"));
        until("B: the other 12 delivered", 1200, () -> Orders.delivered(bot.orders().data(), -1) == 24);
        pause(100);
        then("B: after", () -> LOG.info("DUO alice B done{}", state()));

        // C: Bob takes his yes back and walks away; then comes back, says no, and finally yes
        then("Bob declines and leaves", () -> cmd("execute as Bob run bubie decline Alice", "clear Bob", "tp Bob 300.5 -60 0.5"));
        pause(40);
        openMenu();
        then("sample: glowstone too", () -> order(Orders.SAMPLE, 1));
        until("two samples", 100, () -> bot.orders().sample(1).is(Items.GLOWSTONE_DUST));
        then("amount 16", () -> order(Orders.AMOUNT, -8));
        until("amount is 16", 100, () -> Orders.quota(bot.orders().data(), -1) == 16);
        then("Start", () -> order(Orders.START, 0));
        then("close", p::closeContainer);
        until("C: says Bob is away", 300, () -> bot.getStatus() == Status.NO_RECIPIENT);
        pause(100);
        then("Bob comes back", () -> cmd("tp Bob 0.5 -60 7.5 180 10"));
        until("C: waits for Bob to accept", 300, () -> bot.getStatus() == Status.NEEDS_CONSENT);
        pause(100);
        then("Bob says no", () -> cmd("execute as Bob run bubie decline Alice"));
        until("C: the order is paused", 300, () -> !bot.orders().data().getBoolean("active"));
        pause(100);
        then("C: after the no", () -> LOG.info("DUO alice C declined{}", state()));
        openMenu();
        pause(5);
        then("picture", () -> shot("c1_alice_declined"));
        then("Start again", () -> order(Orders.START, 0));
        until("C: waits for Bob again", 300, () -> bot.getStatus() == Status.NEEDS_CONSENT && bot.orders().data().getBoolean("active"));
        then("close", p::closeContainer);
        pause(60);
        then("Bob accepts", () -> cmd("execute as Bob run bubie accept Alice"));
        until("C: 16 delivered", 1200, () -> Orders.delivered(bot.orders().data(), -1) == 16);
        pause(100);
        then("C: after", () -> LOG.info("DUO alice C done{}", state()));
        then("the end", () -> {
            LOG.info("DUO alice END");
            mc().stop();
        });
    }

    private static void pickBob(String phase) {
        for (int i = 0; i < 3; i++) {
            steps.add(new Step(phase + ": Player", 30, new BooleanSupplier() {
                private int t;

                @Override
                public boolean getAsBoolean() {
                    if ("Bob".equals(bot.orders().data().getString("name"))) return true;
                    if (t++ == 0) order(Orders.PLAYER, 0);
                    if (t == 20) LOG.info("DUO alice {} offered '{}'", phase, bot.orders().data().getString("name"));
                    return false;
                }
            }));
        }
        until(phase + ": Bob is the recipient", 20, () -> "Bob".equals(bot.orders().data().getString("name")));
    }

    private DuoTest() {
    }
}
