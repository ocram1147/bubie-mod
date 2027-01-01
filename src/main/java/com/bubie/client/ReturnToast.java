package com.bubie.client;

import com.bubie.BubieClientConfig;
import com.bubie.entity.Face;
import com.bubie.entity.Look;
import com.bubie.network.ReturnPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * News from a Bubie. The toast is a small piece of that Bubie's own casing: a state light on the left edge, its face,
 * its name with one line saying what happened, and the item it carried in a slot with the count on it.
 *
 * <p>One toast per Bubie: while it is on screen, more news from the same Bubie rewrites it (and adds up transfers of
 * the same item) instead of stacking another. Layout is worked out when the news arrives, never while drawing.
 */
public final class ReturnToast implements Toast {
    /** What kind of news, for the state light and the face. */
    private enum State {
        DELIVERED(BubieUi.GREEN, Face.HAPPY), MOVING(BubieUi.BLUE, Face.WORK), ASKING(BubieUi.WARNING, Face.LOST),
        FULL(BubieUi.ORANGE, Face.WORRIED), FAILED(BubieUi.RED, Face.ERROR);

        final int light;
        final Face face;

        State(int light, Face face) {
            this.light = light;
            this.face = face;
        }

        static State of(ReturnPayload p) {
            return switch (p.kind()) {
                case ReturnPayload.FULL -> FULL;
                case ReturnPayload.CONSENT -> ASKING;
                case ReturnPayload.AWAY, ReturnPayload.DECLINED -> FAILED;
                default -> p.delivered() ? DELIVERED : MOVING;
            };
        }
    }

    /** Routine news is dropped when this many Bubie toasts were started within {@link #BUSY_MS}: a busy base is not a feed. */
    private static final int BUSY = 4;
    private static final long BUSY_MS = 6000;
    private static final long[] started = new long[BUSY];
    private static int startedAt;

    private ReturnPayload payload;
    private State state;
    private BubieUi.Theme theme;
    private ToastLayout layout;
    private ItemStack icon;
    private int count;
    private boolean changed = true;
    private long since;

    /** Shows the news, or rewrites the toast this Bubie already has on screen. Honours the player's toast settings. */
    public static void show(ReturnPayload payload) {
        boolean wanted = payload.waiting() ? BubieClientConfig.TOAST_PROBLEMS.get()
                : payload.delivered() ? BubieClientConfig.TOAST_DELIVERIES.get() : BubieClientConfig.TOAST_RETURNS.get();
        if (!wanted) return;
        var toasts = Minecraft.getInstance().getToasts();
        ReturnToast shown = toasts.getToast(ReturnToast.class, payload.sender());
        if (shown != null) {
            shown.update(payload);
            return;
        }
        long now = System.currentTimeMillis();
        boolean routine = payload.kind() == ReturnPayload.PLAIN;
        if (routine && now - started[startedAt] < BUSY_MS) return;
        started[startedAt] = now;
        startedAt = (startedAt + 1) % BUSY;
        toasts.addToast(new ReturnToast(payload));
    }

    private ReturnToast(ReturnPayload payload) {
        set(payload, payload.count());
    }

    private void update(ReturnPayload next) {
        boolean sameKind = next.kind() == payload.kind() && next.delivered() == payload.delivered() && next.other().equals(payload.other());
        boolean sameItem = !next.icon().isEmpty() && ItemStack.isSameItemSameComponents(next.icon(), icon);
        set(next, ToastLayout.merged(sameKind, sameItem, count, next.count()));
        changed = true;
    }

    private void set(ReturnPayload p, int total) {
        payload = p;
        count = total;
        icon = p.waiting() ? ItemStack.EMPTY : p.icon();
        state = State.of(p);
        theme = BubieUi.Theme.forShell(Look.unpack(p.look()).shell());
        Font font = Minecraft.getInstance().font;
        String name = p.name().isBlank() ? Component.translatable("entity.bubie.bubie").getString() : p.name();
        // the order so far, when this is only a part of it
        boolean partial = p.goal() > 0 && (p.waiting() ? p.done() > 0 : p.done() < p.goal() || p.done() != total);
        String progress = partial ? " · " + p.done() + "/" + p.goal() : "";
        String detail = Component.translatable(switch (p.kind()) {
            case ReturnPayload.TO_PLAYER -> "bubie.toast.to";
            case ReturnPayload.RECEIVED -> "bubie.toast.from";
            case ReturnPayload.FULL -> "bubie.toast.reason.full";
            case ReturnPayload.AWAY -> "bubie.toast.reason.away";
            case ReturnPayload.CONSENT -> "bubie.toast.reason.consent";
            case ReturnPayload.DECLINED -> "bubie.toast.reason.declined";
            default -> p.delivered() ? "bubie.toast.delivered" : "bubie.toast.returning";
        }, p.other()).getString();
        layout = ToastLayout.of(name, detail, progress, !icon.isEmpty(), total, p.mixed(), font::width);
    }

    public ReturnPayload payload() {
        return payload;
    }

    @Override
    public Object getToken() {
        return payload.sender();
    }

    @Override
    public int width() {
        return layout.width();
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long elapsed) {
        if (changed) {
            // news while on screen: the time starts over, so the new line can be read
            since = elapsed;
            changed = false;
        }
        Font font = toasts.getMinecraft().font;
        int w = layout.width();
        BubieUi.casing(g, theme, 0, 0, w, ToastLayout.HEIGHT);
        // the state light: a short lamp set into the left edge
        g.fill(4, 6, 8, 26, theme.outline());
        g.fill(5, 7, 7, 25, state.light);
        BubieUi.portrait(g, payload.look(), state.face.ordinal(), 11, 8);
        g.drawString(font, layout.name(), ToastLayout.TEXT_X, 7, theme.ink(), false);
        g.drawString(font, layout.detail(), ToastLayout.TEXT_X, 18, theme.inkSoft(), false);
        if (!icon.isEmpty()) {
            int x = w - ToastLayout.MARGIN - 17;
            // a slot like the menu's with a mid-grey pocket, as in a vanilla slot: dark items, light items and the
            // white count all read on it, whatever the casing
            BubieUi.slot(g, theme, x, 8);
            g.fill(x, 8, x + 16, 24, BubieUi.pocket(theme));
            g.renderItem(icon, x, 8);
            g.renderItemDecorations(font, icon, x, 8, layout.count());
        }
        // something to act on stays a little longer than good news
        long shown = payload.waiting() ? 6500L : 4500L;
        return elapsed - since >= shown * toasts.getNotificationDisplayTimeMultiplier() ? Visibility.HIDE : Visibility.SHOW;
    }
}
