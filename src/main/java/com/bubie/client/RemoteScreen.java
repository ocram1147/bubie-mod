package com.bubie.client;

import com.bubie.entity.JobType;
import com.bubie.entity.Status;
import com.bubie.item.WirelessStationItem;
import com.bubie.job.StopReason;
import com.bubie.job.BringOrder;
import com.bubie.network.RemoteRequest;
import com.bubie.network.RemoteState;
import com.bubie.network.StationBubiesPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.ArrayList;
import java.util.List;

public final class RemoteScreen extends Screen {
    private static final int W = 220, H = 220;
    private final Screen parent;
    private final InteractionHand hand;
    private final StationBubiesPayload.Entry entry;
    private CompoundTag state;
    private int left, top, ticks, scroll;
    private boolean history;
    private BubieUi.Theme theme = BubieUi.Theme.DEFAULT;
    private final List<Hit> buttons = new ArrayList<>();
    private record Hit(int x, int y, int w, Runnable action) {
        boolean over(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + 15; }
    }

    RemoteScreen(Screen parent, InteractionHand hand, StationBubiesPayload.Entry entry) {
        super(Component.literal(entry.name()));
        this.parent = parent;
        this.hand = hand;
        this.entry = entry;
    }

    public static void receive(RemoteState packet) {
        if (Minecraft.getInstance().screen instanceof RemoteScreen screen && packet.id().equals(screen.entry.uuid()))
            screen.state = packet.data();
    }

    private void send(int action, int value) {
        PacketDistributor.sendToServer(new RemoteRequest(entry.uuid(), hand, action, value));
    }

    @Override protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        send(RemoteRequest.READ, 0);
    }

    @Override public void tick() {
        if (minecraft.player == null || WirelessStationItem.link(minecraft.player.getItemInHand(hand)) == null) {
            minecraft.setScreen(null);
            return;
        }
        if (++ticks % 20 == 0) send(RemoteRequest.READ, 0);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    private Component label(String key, Object... args) { return Component.translatable("bubie.remote." + key, args); }

    private void button(GuiGraphics g, int x, int y, int w, Component caption, boolean selected, Runnable action) {
        Hit hit = new Hit(x, y, w, action);
        buttons.add(hit);
        BubieUi.button(g, theme, font, x, y, w, BubieUi.ROW, caption,
                selected, hit.over(mx, my));
    }

    private int mx, my;
    private void line(GuiGraphics g, Component message, int x, int y, int w, int color) {
        g.drawString(font, BubieUi.fit(font, message.getString(), w), x, y, color, false);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        mx = mouseX;
        my = mouseY;
        buttons.clear();
        int x = left + 10, y = top + 7;
        theme = BubieUi.Theme.of(com.bubie.entity.Look.unpack(state != null && state.getBoolean("ok") ? state.getInt("look") : entry.look()));
        BubieUi.casing(g, theme, left, top, W, H);
        button(g, x, y, 20, Component.literal("←"), false, this::onClose);
        boolean ok = state != null && state.getBoolean("ok");
        BubieUi.portrait(g, ok ? state.getInt("look") : entry.look(), ok ? state.getInt("face") : entry.face(), x + 26, y);
        line(g, entry.name().isBlank() ? Component.translatable("entity.bubie.bubie") : title, x + 47, y + 4, 152, theme.ink());
        y += 21;
        button(g, x, y, 99, label("orders"), !history, () -> history = false);
        button(g, x + 101, y, 99, label("log"), history, () -> history = true);
        y += 19;
        BubieUi.screen(g, theme, x - 2, y, 204, 164);
        y += 6;
        if (!ok) {
            for (var part : font.split(label(state == null ? "loading" : "offline"), 186)) {
                g.drawString(font, part, x + 5, y, theme.accent(), false);
                y += 11;
            }
            return;
        }
        if (history) drawHistory(g, x + 4, y);
        else drawOrders(g, x + 4, y);
    }

    private static ItemStack item(CompoundTag data) {
        var key = ResourceLocation.tryParse(data.getString("item"));
        return key == null ? ItemStack.EMPTY : BuiltInRegistries.ITEM.get(key).getDefaultInstance();
    }

    private void drawOrders(GuiGraphics g, int x, int y) {
        JobType job = JobType.byId(state.getInt("job"));
        Status status = Status.byId(state.getInt("status"));
        line(g, Component.translatable(job.key()).append(" · ").append(Component.translatable(status.key())), x, y, 192,
                status.problem ? BubieUi.RED : theme.accentLight());
        boolean active = state.getBoolean("active"), busy = state.getBoolean("busy");
        boolean far = state.getBoolean("far");
        if (!busy && !(active && far))
            button(g, x, y + 15, 192, label("recall"), false, () -> send(RemoteRequest.RECALL, 0));
        else line(g, label(busy ? "busy" : "far"), x, y + 18, 192, BubieUi.RED);
        g.fill(x, y + 35, x + 192, y + 36, BubieUi.SCREEN_LINE);
        if (!state.getBoolean("supported")) {
            int row = y + 45;
            for (var part : font.split(label("jobs"), 188)) {
                g.drawString(font, part, x, row, theme.dim(), false);
                row += 11;
            }
            return;
        }
        line(g, Component.translatable("bubie.order.bring"), x, y + 42, 192, theme.accent());
        ItemStack stack = item(state);
        g.renderItem(stack, x, y + 56);
        Component name = job == JobType.MINER ? stack.getHoverName() : Component.translatable("bubie.order.logs");
        if (!active && job == JobType.MINER)
            button(g, x + 21, y + 56, 171, name.copy().append("  >"), false, () -> send(BringOrder.RESOURCE, 0));
        else line(g, name, x + 22, y + 60, 170, theme.accentLight());
        int qty = state.getInt("qty");
        if (!active) {
            for (int step : new int[]{-64, -1, 1, 64}) {
                int offset = switch (step) { case -64 -> 0; case -1 -> 34; case 1 -> 126; default -> 160; };
                button(g, x + offset, y + 78, 32, Component.literal((step > 0 ? "+" : "") + step), false,
                        () -> send(BringOrder.QUANTITY, step));
            }
            String value = Integer.toString(qty);
            g.drawString(font, value, x + 96 - font.width(value) / 2, y + 82, theme.accentLight(), false);
        } else line(g, label(state.getBoolean("returning") ? "inbound" : "collecting",
                state.getInt("cargo"), qty), x, y + 81, 192, BubieUi.GREEN);
        line(g, Component.translatable("bubie.order.sent", state.getInt("sent"), qty), x, y + 100, 192, theme.accentLight());
        if (active) button(g, x, y + 116, 192, Component.translatable("bubie.order.cancel"), false,
                () -> send(RemoteRequest.CANCEL, 0));
        else if (busy || far || state.getBoolean("locked") || !state.getBoolean("energy")) {
            Component reason = busy || far ? label(busy ? "busy" : "far")
                    : Component.translatable((state.getBoolean("locked") ? Status.NEEDS_PROGRAM : Status.NO_ENERGY).key());
            line(g, reason, x, y + 119, 192, BubieUi.RED);
        } else button(g, x, y + 116, 192, Component.translatable("bubie.order.start"), false,
                () -> send(RemoteRequest.START, job.ordinal()));
        line(g, label("hint"), x, y + 139, 192, theme.dim());
        if (status.problem && mx >= x && mx < x + 192 && my >= y && my < y + 12)
            g.renderTooltip(font, font.split(StopReason.full(status, Component.translatable(status.key()), null), 180), mx, my);
    }

    private void drawHistory(GuiGraphics g, int x, int y) {
        var rows = state.getList("Activity", Tag.TAG_COMPOUND);
        scroll = Math.clamp(scroll, 0, Math.max(0, rows.size() - 7));
        if (rows.isEmpty()) line(g, label("empty"), x, y, 190, theme.dim());
        Component tip = null;
        for (int i = 0; i < 7 && i + scroll < rows.size(); i++) {
            var row = rows.getCompound(i + scroll);
            String event = row.getString("event");
            boolean problem = event.startsWith("status.");
            Component text, help = null;
            if (problem) {
                int status;
                try { status = Integer.parseInt(event.substring(7)); }
                catch (NumberFormatException ignored) { continue; }
                text = Component.translatable(Status.byId(status).key());
                help = Component.translatable(Status.byId(status).helpKey());
            } else text = label(event.equals("recall") ? "recalled" : event);
            var stack = item(row);
            if (!stack.isEmpty()) g.renderItem(stack, x, y);
            if (!stack.isEmpty() || event.equals("request") || event.equals("returning")) {
                Component name = stack.isEmpty() ? Component.translatable("bubie.order.logs") : stack.getHoverName();
                text = text.copy().append(" " + row.getInt("count") + "× ").append(name);
            }
            long age = Math.max(0, state.getLong("time") - row.getLong("time")) / 20;
            String stamp = age < 60 ? age + "s" : age < 3600 ? age / 60 + "m" : age / 3600 + "h";
            int right = x + 192 - font.width(stamp);
            g.drawString(font, stamp, right, y + 4, theme.dim(), false);
            line(g, text, x + 19, y + 4, right - x - 22, problem ? BubieUi.RED : theme.accentLight());
            if (mx >= x && mx < x + 192 && my >= y && my < y + 20) tip = help == null ? text : text.copy().append("\n").append(help);
            y += 20;
        }
        if (rows.size() > 7) line(g, Component.literal("↕ " + (scroll + 1) + "–" + (scroll + 7) + " / " + rows.size()), x, y, 192, theme.dim());
        if (tip != null) g.renderTooltip(font, font.split(tip, 180), mx, my);
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 0) for (Hit hit : buttons) if (hit.over(x, y)) {
            hit.action.run();
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!history) return false;
        scroll -= (int) Math.signum(dy);
        return true;
    }
}
