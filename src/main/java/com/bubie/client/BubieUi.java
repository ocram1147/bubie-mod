package com.bubie.client;

import com.bubie.entity.Face;
import com.bubie.entity.Look;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The look of the bubie.gg windows: a cream casing with a bevel, a dark "screen" inside and amber light.
 * The colours of the casing, slots, buttons and highlights follow the Bubie shown in the window ({@link Theme}),
 * while the editor and the Station keep {@link Theme#DEFAULT}.
 */
public final class BubieUi {
    public static final int SLOT = 18, ICON = 16, GAP = 2, PAD = 4, ROW = 15, TIP_WIDTH = 170;
    public static final int POWER = 0xFF53D9B4, WARNING = 0xFFFFCB64;
    public static final int RED = 0xFFE86A5A, GREEN = 0xFF8FD18A;
    /** On the move, and waiting on something that is full: with the four above, the fixed colours that carry meaning. */
    public static final int BLUE = 0xFF6FA8E8, ORANGE = 0xFFF0924A;
    /** Side of the little camera button, in pixels. */
    public static final int CAM_ICON = 12;
    /** The default (ivory/amber) palette, for windows with no Bubie of their own. */
    public static final int OUTLINE = 0xFF3B3537;
    public static final int CREAM_HI = 0xFFFFF9EE, CREAM = 0xFFF3E7D5, CREAM_SHADE = 0xFFDDCBB2, CREAM_DEEP = 0xFFBFA586;
    public static final int SCREEN_HOVER = 0xFF49424B;
    public static final int SCREEN = 0xFF2A2629, SCREEN_DEEP = 0xFF1B181E, SCREEN_LINE = 0xFF3A3436;
    public static final int AMBER = 0xFFF4BF69, AMBER_LIGHT = 0xFFFFE6B0, AMBER_DARK = 0xFFC98F3A;
    public static final int INK = 0xFF3B3537, INK_SOFT = 0xFF605B54, DIM = 0xFF9E978C;

    /**
     * Every colour a window draws with, derived from the casing ramp of one Bubie. Precomputed per casing colour,
     * so drawing never allocates. {@link #DEFAULT} is the classic ivory casing with amber light.
     */
    public record Theme(
            int outline,
            int casingHi, int casing, int casingShade, int casingDeep,
            int slotBg, int lockedSlotBg, int slotShade, int slotLight,
            int ink, int inkSoft, int inkMuted,
            int screen, int screenDeep, int screenLine, int screenHover,
            int accentLight, int accent, int accentDark,
            int dim, int stageGrid) {

        public static final Theme DEFAULT = new Theme(
                0xFF3B3537,
                0xFFFFF9EE, 0xFFF3E7D5, 0xFFDDCBB2, 0xFFBFA586,
                0xFFE8DEC9, 0xFFE2D6C2, 0xFFBFA586, 0xFFFFF9EE,
                0xFF3B3537, 0xFF514A45, 0xFF66584D,
                0xFF2A2629, 0xFF1B181E, 0xFF3A3436, 0xFF4A4347,
                0xFFFFE6B0, 0xFFF4BF69, 0xFFC98F3A,
                0xFFC1B9B1, 0x22F4BF69);

        private static final Theme[] BY_SHELL = new Theme[Look.SHELLS.size()];

        static {
            for (int i = 0; i < BY_SHELL.length; i++) BY_SHELL[i] = i == 0 ? DEFAULT : build(i);
        }

        public static Theme of(Look look) {
            return forShell(look == null ? 0 : look.shell());
        }

        public static Theme forShell(int shell) {
            return shell < 0 || shell >= BY_SHELL.length ? DEFAULT : BY_SHELL[shell];
        }

        private static Theme build(int shell) {
            int[] ramp = Look.SHELLS.get(shell).ramp();
            // shell ramps are RGB; every window colour needs an opaque alpha
            int casingHi = 0xFF000000 | ramp[0], casing = 0xFF000000 | ramp[1];
            int casingShade = 0xFF000000 | ramp[2], casingDeep = 0xFF000000 | ramp[3];
            boolean dark = luminance(casing) < 140;
            int outline = dark ? 0xFF1F1C24 : 0xFF3B3537;
            int ink = dark ? 0xFFF3F0F7 : 0xFF3B3537;
            int inkSoft = dark ? 0xFFD2CDD9 : 0xFF605B54;
            casing = lerp(casing, dark ? 0xFF24242D : CREAM_HI, dark ? 0.35F : 0.22F);
            inkSoft = dark ? 0xFFE4DFEB : 0xFF4A4145;
            int inkMuted = inkSoft;
            int accentLight, accent, accentDark;
            if (dark) {
                // charcoal: lift the graphite ramp so the buttons stay readable on the dark screen
                accentLight = 0xFFDDD9E3;
                accent = 0xFFB8B2C2;
                accentDark = 0xFF8A8590;
            } else {
                accentLight = 0xFF000000 | ramp[0];
                accent = 0xFF000000 | ramp[1];
                accentDark = 0xFF000000 | ramp[2];
            }
            int slotBg = lerp(casing, dark ? 0xFF292732 : 0xFF958E92, 0.33F);
            int lockedSlotBg = lerp(casing, casingDeep, 0.45F);
            int stageGrid = 0x22000000 | (accent & 0xFFFFFF);
            // A slot is a pocket: a clear dark edge up and left, a faint light one down and right. The light casings get
            // that from their own ramp. On the dark one the ramp's light is far brighter than the pocket, which turned the
            // grid into bright lines, so its two edges are set from the pocket itself.
            int slotShade = dark ? lerp(slotBg, 0xFF000000, 0.40F) : casingDeep;
            int slotLight = dark ? lerp(slotBg, casingHi, 0.22F) : casingHi;
            return new Theme(outline, casingHi, casing, casingShade, casingDeep, slotBg, lockedSlotBg, slotShade, slotLight,
                    ink, inkSoft, inkMuted, lerp(SCREEN, casingDeep, 0.055F), SCREEN_DEEP, SCREEN_LINE, SCREEN_HOVER,
                    accentLight, accent, accentDark, 0xFFC1BBC5, stageGrid);
        }
    }

    public static int energy(float fraction) {
        return fraction < 0.1F ? RED : fraction < 0.25F ? WARNING : POWER;
    }

    public static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }

    public static void centered(GuiGraphics g, Font font, Component text, int x, int y, int w, int h, int color) {
        if (text.getString().isEmpty()) return;
        String shown = fit(font, text.getString(), w - 4);
        g.drawString(font, shown, x + (w - font.width(shown)) / 2, y + (h - 8) / 2, color, false);
    }

    public static void ghost(GuiGraphics g, Theme t, int x, int y, net.minecraft.world.item.ItemStack stack,
                             boolean selected, boolean hover, boolean tag) {
        g.fill(x, y, x + 19, y + 19, selected ? t.accent() : hover ? t.accentLight() : t.screenHover());
        g.fill(x + 1, y + 1, x + 18, y + 18, selected ? t.screenHover() : t.screenDeep());
        if (stack.isEmpty()) {
            g.fill(x + 7, y + 9, x + 12, y + 10, t.screenHover());
            g.fill(x + 9, y + 7, x + 10, y + 12, t.screenHover());
        } else g.renderItem(stack, x + 2, y + 2);
        if (tag) g.fill(x + 1, y + 1, x + 5, y + 4, WARNING);
    }

    public static void indicator(GuiGraphics g, Theme t, Font font, int x, int y, int w, Component label,
                                 String counter, int color) {
        int right = x + w - font.width(counter);
        g.fill(x, y + 2, x + 4, y + 6, color);
        g.drawString(font, fit(font, label.getString(), right - x - 9), x + 7, y, color, false);
        g.drawString(font, counter, right, y, t.accentLight(), false);
    }

    public static int maxScroll(int rows, int pitch, int height) {
        return Math.max(0, rows * pitch - height);
    }

    public static void tooltip(GuiGraphics g, Font font, Component text, int x, int y) {
        g.renderTooltip(font, font.split(text, TIP_WIDTH), x, y);
    }

    private BubieUi() {
    }

    /** The cream casing: outline, light top-left edge, shaded bottom-right edge, stepped corners. */
    public static void casing(GuiGraphics g, int x, int y, int w, int h) {
        casing(g, Theme.DEFAULT, x, y, w, h);
    }

    public static void casing(GuiGraphics g, Theme t, int x, int y, int w, int h) {
        g.fill(x + 2, y, x + w - 2, y + h, t.outline());
        g.fill(x, y + 2, x + w, y + h - 2, t.outline());
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, t.outline());
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, t.casing());
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, t.casing());
        g.fill(x + 2, y + 2, x + w - 2, y + 3, t.casingHi());
        g.fill(x + 2, y + 2, x + 3, y + h - 2, t.casingHi());
        g.fill(x + 2, y + h - 3, x + w - 2, y + h - 2, t.casingShade());
        g.fill(x + w - 3, y + 2, x + w - 2, y + h - 2, t.casingShade());
    }

    /** The recessed dark screen. */
    public static void screen(GuiGraphics g, int x, int y, int w, int h) {
        screen(g, Theme.DEFAULT, x, y, w, h);
    }

    public static void screen(GuiGraphics g, Theme t, int x, int y, int w, int h) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, t.casingDeep());
        g.fill(x, y, x + w + 1, y + h + 1, t.casingHi());
        g.fill(x, y, x + w, y + h, t.screen());
        g.fill(x, y, x + w, y + 2, t.screenDeep());
        g.fill(x, y, x + 2, y + h, t.screenDeep());
    }

    /** A slot pocket on the casing. */
    public static void slot(GuiGraphics g, int x, int y) {
        slot(g, Theme.DEFAULT, x, y);
    }

    public static void slot(GuiGraphics g, Theme t, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, t.slotShade());
        g.fill(x, y, x + 17, y + 17, t.slotLight());
        g.fill(x, y, x + 16, y + 16, t.slotBg());
    }

    /** A locked slot (needs a Storage Chip). */
    public static void lockedSlot(GuiGraphics g, int x, int y) {
        lockedSlot(g, Theme.DEFAULT, x, y);
    }

    public static void lockedSlot(GuiGraphics g, Theme t, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, t.casingShade());
        g.fill(x, y, x + 16, y + 16, t.lockedSlotBg());
        g.fill(x + 6, y + 7, x + 10, y + 9, t.casingDeep());
    }

    public static void bar(GuiGraphics g, int x, int y, int w, int h, float fraction, int color) {
        bar(g, Theme.DEFAULT, x, y, w, h, fraction, color);
    }

    public static void bar(GuiGraphics g, Theme t, int x, int y, int w, int h, float fraction, int color) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, t.outline());
        g.fill(x, y, x + w, y + h, t.screenDeep());
        int filled = Math.round(w * Math.max(0, Math.min(1, fraction)));
        if (filled > 0) {
            g.fill(x, y, x + filled, y + h, color);
            // health and alerts keep a lighter shade of their own colour; the rest use the theme's light
            int shine = mix(color, 0xFFFFFFFF, 0.36F);
            g.fill(x, y, x + filled, y + 1, shine);
        }
    }

    /** A flat button on the dark screen; the active one lights up in the theme's accent. */
    public static void button(GuiGraphics g, Font font, int x, int y, int w, int h, Component text, boolean active, boolean hover) {
        button(g, Theme.DEFAULT, font, x, y, w, h, text, active, hover);
    }

    public static void button(GuiGraphics g, Theme t, Font font, int x, int y, int w, int h, Component text, boolean active, boolean hover) {
        int bg = active ? t.accent() : hover ? t.screenHover() : t.screenLine();
        g.fill(x, y, x + w, y + h, bg);
        if (hover) g.fill(x, y, x + w, y + 1, t.accentLight());
        if (!active) g.fill(x, y + h - 1, x + w, y + h, t.screenDeep());
        else g.fill(x, y + h - 1, x + w, y + h, t.accentDark());
        int color = active ? t.screenDeep() : hover ? t.accentLight() : t.accent();
        centered(g, font, text, x, y, w, h, color);
    }

    /**
     * A chosen value, sunk into the screen: it says what is set, where a {@link #button} says what a click does. The
     * text sits on the left; {@code mark} on the right ("▾" opens a list, "›" steps to the next value, "" for a value
     * that cannot be changed here) is what tells the player a click changes it.
     */
    public static void field(GuiGraphics g, Theme t, Font font, int x, int y, int w, int h, Component text, String mark,
                             boolean hover) {
        boolean live = !mark.isEmpty();
        g.fill(x, y, x + w, y + h, live && hover ? t.accentDark() : t.screenLine());
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, t.screenDeep());
        int markW = live ? font.width(mark) + 4 : 0;
        String shown = fit(font, text.getString(), w - 7 - markW);
        g.drawString(font, shown, x + 4, y + (h - 8) / 2, t.accentLight(), false);
        if (live) g.drawString(font, mark, x + w - markW, y + (h - 8) / 2, hover ? t.accentLight() : t.accentDark(), false);
    }

    /** An on/off option: a small box that fills when on, with its name beside it. No frame, so it never reads as a button. */
    public static void check(GuiGraphics g, Theme t, Font font, int x, int y, int w, int h, Component text, boolean on,
                             boolean hover) {
        int by = y + (h - 7) / 2;
        g.fill(x, by, x + 7, by + 7, hover ? t.accentLight() : on ? t.accent() : t.accentDark());
        g.fill(x + 1, by + 1, x + 6, by + 6, on ? t.accent() : t.screenDeep());
        if (on) {
            g.fill(x + 2, by + 3, x + 3, by + 5, t.screenDeep());
            g.fill(x + 3, by + 4, x + 4, by + 5, t.screenDeep());
            g.fill(x + 4, by + 3, x + 5, by + 4, t.screenDeep());
            g.fill(x + 5, by + 2, x + 6, by + 3, t.screenDeep());
        }
        g.drawString(font, fit(font, text.getString(), w - 10), x + 10, y + (h - 8) / 2,
                hover ? t.accentLight() : on ? t.accent() : t.dim(), false);
    }

    /** A storage slot that an upgrade opens: an empty outline on the casing, so the room it adds can be counted. */
    public static void lockedSlot(GuiGraphics g, Theme t, int x, int y, boolean dashed) {
        if (!dashed) {
            lockedSlot(g, t, x, y);
            return;
        }
        int c = faint(t);
        for (int i = 0; i < 16; i += 4) {
            g.fill(x + i, y, x + i + 2, y + 1, c);
            g.fill(x + i + 2, y + 15, x + i + 4, y + 16, c);
            g.fill(x, y + i + 2, x + 1, y + i + 4, c);
            g.fill(x + 15, y + i, x + 16, y + i + 2, c);
        }
    }

    /** A faint line on the casing, between the casing and its ink, so it shows on light and dark casings alike. */
    public static int faint(Theme t) {
        return mix(t.casing(), t.ink(), 0.24F);
    }

    /** The inside of a slot that shows an item away from a menu: vanilla's slot grey with a little of the casing in it. */
    public static int pocket(Theme t) {
        return mix(0xFF8B8B8B, t.casing(), 0.25F);
    }

    /** A small padlock, 7 by 9, for the label over locked slots. */
    public static void padlock(GuiGraphics g, int x, int y, int color) {
        g.fill(x + 1, y, x + 6, y + 1, color);
        g.fill(x + 1, y + 1, x + 2, y + 4, color);
        g.fill(x + 5, y + 1, x + 6, y + 4, color);
        g.fill(x, y + 4, x + 7, y + 9, color);
    }

    /** The little camera button used by the tracker rows and by the camera view's close button. */
    public static void camIcon(GuiGraphics g, int x, int y, boolean active, boolean hover, boolean live) {
        int cam = CAM_ICON;
        int body = active ? AMBER_LIGHT : live ? (hover ? AMBER_LIGHT : AMBER) : SCREEN_LINE;
        g.fill(x, y, x + cam, y + cam, active ? RED : hover && live ? AMBER : SCREEN_DEEP);
        g.fill(x + 1, y + 1, x + cam - 1, y + cam - 1, SCREEN);
        g.fill(x + 4, y + 2, x + 8, y + 4, body); // viewfinder
        g.fill(x + 2, y + 4, x + 10, y + 10, body); // camera body
        g.fill(x + 5, y + 6, x + 8, y + 9, SCREEN_DEEP); // lens
        if (active) g.fill(x + 9, y + 2, x + 11, y + 4, RED);
    }

    /** The little "i" info button beside the camera button in the tracker. */
    public static void infoIcon(GuiGraphics g, int x, int y, boolean hover) {
        int s = CAM_ICON;
        int fg = hover ? AMBER_LIGHT : AMBER;
        g.fill(x, y, x + s, y + s, hover ? AMBER : SCREEN_DEEP);
        g.fill(x + 1, y + 1, x + s - 1, y + s - 1, SCREEN);
        g.fill(x + 5, y + 2, x + 7, y + 4, fg); // dot of 'i'
        g.fill(x + 5, y + 5, x + 7, y + 9, fg); // stem of 'i'
        g.fill(x + 4, y + 9, x + 8, y + 10, fg); // base serif
    }

    /** The Bubie's screen with its face, at any size (scale = GUI pixels per site pixel). */
    public static void face(GuiGraphics g, Look look, Face face, int x, int y, int scale) {
        int w = LookTextures.SCREEN_W * scale, h = LookTextures.SCREEN_H * scale;
        g.fill(x - scale, y - scale, x + w + scale, y + h + scale, Theme.DEFAULT.screenDeep());
        g.fill(x, y, x + w, y + h, Theme.DEFAULT.screen());
        g.blit(LookTextures.face(look, face, false), x, y, w, h, LookTextures.SCREEN_X, LookTextures.SCREEN_Y,
                LookTextures.SCREEN_W, LookTextures.SCREEN_H, LookTextures.FACE_SIZE, LookTextures.FACE_SIZE);
    }

    /** Shared compact portrait for tracker markers and vanilla toasts. */
    public static void portrait(GuiGraphics g, int packed, int expression, int x, int y) {
        Look look = Look.unpack(packed);
        int shell = 0xFF000000 | Look.SHELLS.get(look.shell()).ramp()[1];
        g.fill(x, y + 1, x + 18, y + 14, OUTLINE);
        g.fill(x + 1, y, x + 17, y + 15, OUTLINE);
        g.fill(x + 1, y + 1, x + 17, y + 14, shell);
        g.pose().pushPose();
        g.pose().translate(x + 2, y + 4, 0);
        g.pose().scale(14f / LookTextures.SCREEN_W, 7f / LookTextures.SCREEN_H, 1);
        face(g, look, Face.byId(expression), 0, 0, 1);
        g.pose().popPose();
    }

    /** Perceived brightness of an 0xRRGGBB colour. */
    private static int luminance(int rgb) {
        int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF;
        return (299 * r + 587 * g + 114 * b) / 1000;
    }

    private static int lerp(int a, int b, float t) {
        return 0xFF000000 | mix(a, b, t);
    }

    /** Blends the RGB channels of two colours (alpha ignored). */
    private static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 0xFF) * (1 - t) + (b >> 16 & 0xFF) * t);
        int g = Math.round((a >> 8 & 0xFF) * (1 - t) + (b >> 8 & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }
}
