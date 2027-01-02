package com.bubie.client;

import com.bubie.Bubie;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.Face;
import com.bubie.entity.Look;
import com.bubie.entity.Outfit;
import com.bubie.entity.OutfitSet;
import com.bubie.entity.Personality;
import com.bubie.entity.Wardrobe;
import com.bubie.network.BubieCommandPayload;
import com.bubie.network.RenamePayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "Edit my Bubie": the My Bubie editor from bubie.gg, in the game. The Bubie on the left wears the look being tried
 * on (drag it to turn it); Save sends it to the server so every player sees it. Three tabs share the right side:
 * Appearance (casing, hoodie, light, eyes, mouth), Outfits (a wardrobe of little Bubies) and Firmware. The whole window follows the
 * casing colour being tried on, in real time.
 */
public class LookScreen extends Screen {
    private static final int W = 324, H = 212, STAGE_X = 8, STAGE_Y = 20, STAGE_W = 112, STAGE_H = 140, RIGHT = 130;
    private static final int NAME_Y = STAGE_Y + STAGE_H + 5, NAME_H = 14;
    private static final int TAB_Y = 4, TAB_H = 14, CONTENT_Y = 24, BOTTOM_Y = H - 24;

    private static final int GRID_Y = CONTENT_Y + 15, CARD_COLUMNS = 4, CARD_ROWS = 2, CARD_W = 43, CARD_H = 44;

    /** The wardrobe's filters: the sets are many and small, so they are shown in a few groups. */
    private enum OutfitGroup {
        ALL,
        COSTUMES(OutfitSet.CHRISTMAS, OutfitSet.MAID, OutfitSet.FANTASY, OutfitSet.SPACE, OutfitSet.SCIENCE),
        PAJAMAS(OutfitSet.PAJAMA, OutfitSet.CUTE),
        MOBS(OutfitSet.KIGURUMI),
        /** What the abandoned Bubies wear: dark shapes until found. */
        FOUND(OutfitSet.EXPLORATION);

        private final List<OutfitSet> sets;

        OutfitGroup(OutfitSet... sets) {
            this.sets = List.of(sets);
        }

        String key() {
            return "bubie.look.group." + name().toLowerCase(Locale.ROOT);
        }

        /** With no outfit first, in every group: taking it off is never a search. */
        List<Outfit> outfits() {
            return Arrays.stream(Outfit.values()).filter(o -> this == ALL || o == Outfit.NONE || sets.contains(o.set())).toList();
        }
    }

    private record Hit(int x, int y, int w, int h, Runnable action, Component tip) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final Screen parent;
    private final BubieEntity bubie;
    private final List<Hit> hits = new ArrayList<>();
    private final String initialName;
    private String draftName;
    private EditBox nameBox;
    private Look look;
    private Personality personality;
    private int left, top;
    private int tab;
    private OutfitGroup outfitGroup = OutfitGroup.ALL;
    /** The first row of cards on show. */
    private int outfitRow;
    /** The outfit under the mouse, as of the last frame. */
    private Outfit hoveredOutfit;
    /** The little Bubies on the cards: client only, never added to the world. */
    private final Map<Outfit, BubieEntity> models = new EnumMap<>(Outfit.class);
    private static final float DEFAULT_YAW = -25.0F;
    private float yaw = DEFAULT_YAW;
    private boolean dragging;
    private double lastX;
    private long spinPause;

    public LookScreen(Screen parent, BubieEntity bubie) {
        super(Component.translatable("bubie.look.title"));
        this.parent = parent;
        this.bubie = bubie;
        this.look = bubie.getSavedLook();
        this.personality = bubie.getPersonality();
        this.initialName = bubie.hasCustomName() ? bubie.getCustomName().getString() : "";
        this.draftName = initialName;
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        bubie.previewLook = look;
        nameBox = new EditBox(font, left + STAGE_X, top + NAME_Y, STAGE_W, NAME_H, Component.translatable("bubie.ui.rename"));
        nameBox.setMaxLength(BubieEntity.MAX_NAME);
        nameBox.setHint(Component.translatable("bubie.ui.rename"));
        nameBox.setValue(draftName);
        nameBox.setResponder(s -> draftName = s);
        addWidget(nameBox);
    }

    /** For the trailer director. */
    void setPersonality(Personality next) {
        personality = next;
    }

    private void set(Look next) {
        if (next.outfit() != look.outfit()) {
            yaw = DEFAULT_YAW;
            spinPause = 0;
        }
        look = next;
        bubie.previewLook = next;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        bubie.previewLook = null;
        minecraft.setScreen(parent);
    }

    @Override
    public void removed() {
        bubie.previewLook = null;
    }

    private void save() {
        PacketDistributor.sendToServer(new BubieCommandPayload(bubie.getId(), BubieCommandPayload.SET_LOOK, look.pack()));
        if (personality != bubie.getPersonality()) {
            PacketDistributor.sendToServer(new BubieCommandPayload(bubie.getId(), BubieCommandPayload.SET_PERSONALITY,
                    personality.ordinal()));
        }
        if (!draftName.trim().equals(initialName)) {
            PacketDistributor.sendToServer(new RenamePayload(bubie.getId(), draftName));
        }
        onClose();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        hits.clear();
        int mx = mouseX - left, my = mouseY - top;
        BubieUi.Theme theme = BubieUi.Theme.of(look);
        g.pose().pushPose();
        g.pose().translate(left, top, 0);
        BubieUi.casing(g, theme, 0, 0, W, H);
        g.drawString(font, title, 8, 7, theme.ink(), false);
        tabs(g, theme, mx, my);

        // stage
        BubieUi.screen(g, theme, STAGE_X, STAGE_Y, STAGE_W, STAGE_H);
        for (int i = 0; i < 6; i++) {
            int y = STAGE_Y + STAGE_H - 34 + i * 6;
            g.fill(STAGE_X + 2, y, STAGE_X + STAGE_W, y + 1, theme.stageGrid());
        }
        g.pose().popPose();
        if (!dragging && System.currentTimeMillis() > spinPause) yaw += partialTick * 0.8F;
        drawBubie(g, left + STAGE_X, top + STAGE_Y, STAGE_W, STAGE_H);
        g.pose().pushPose();
        g.pose().translate(left, top, 0);
        Component hint = Component.translatable("bubie.look.drag");
        g.drawString(font, hint, STAGE_X + (STAGE_W - font.width(hint)) / 2, STAGE_Y + STAGE_H - 11, theme.dim(), false);

        if (tab == 0) appearance(g, theme, mx, my);
        else if (tab == 1) outfits(g, theme, mx, my);
        else firmware(g, theme, mx, my);

        // bottom row
        int bw = 44;
        button(g, theme, mx, my, STAGE_X, BOTTOM_Y, 54, Component.translatable("bubie.look.random"), false,
                () -> set(Look.random(bubie.getRandom())));
        button(g, theme, mx, my, STAGE_X + 58, BOTTOM_Y, 54, Component.translatable("bubie.look.default"), false, () -> set(Look.DEFAULT));
        button(g, theme, mx, my, W - 8 - bw * 2 - 4, BOTTOM_Y, bw, Component.translatable("gui.cancel"), false, this::onClose);
        button(g, theme, mx, my, W - 8 - bw, BOTTOM_Y, bw, Component.translatable("bubie.look.save"), true, this::save);
        g.pose().popPose();

        if (nameBox != null) nameBox.render(g, mouseX, mouseY, partialTick);

        for (Hit hit : hits) {
            if (hit.tip() != null && hit.contains(mx, my)) g.renderTooltip(font, hit.tip(), mouseX, mouseY);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(g);
    }

    /** Appearance: casing, hoodie, light, eyes and mouth. */
    private void appearance(GuiGraphics g, BubieUi.Theme theme, int mx, int my) {
        int y = CONTENT_Y;
        y = swatches(g, theme, mx, my, y, "bubie.look.shell", Look.SHELLS, look.shell(), i -> set(look.withShell(i)), null);
        Component note = look.outfitType() != Outfit.NONE ? Component.translatable("bubie.look.cloth_overridden") : null;
        y = swatches(g, theme, mx, my, y, "bubie.look.cloth", Look.CLOTHS, look.cloth(), i -> set(look.withCloth(i)), note);
        y = swatches(g, theme, mx, my, y, "bubie.look.glow", Look.GLOWS, look.glow(), i -> set(look.withGlow(i)), null);
        y = picker(g, theme, mx, my, y, "bubie.look.eyes", "bubie.look.eyes." + Look.EYES.get(look.eyes()),
                () -> set(look.withEyes(look.eyes() - 1)), () -> set(look.withEyes(look.eyes() + 1)));
        picker(g, theme, mx, my, y, "bubie.look.mouth", "bubie.look.mouth." + Look.MOUTHS.get(look.mouth()),
                () -> set(look.withMouth(look.mouth() - 1)), () -> set(look.withMouth(look.mouth() + 1)));
    }

    /** The wardrobe: every outfit worn by a little copy of this Bubie, eight at a time, with what it is under them. */
    private void outfits(GuiGraphics g, BubieUi.Theme theme, int mx, int my) {
        int x = RIGHT, w = W - 8 - RIGHT;
        int gap = 3, groups = OutfitGroup.values().length, labels = 0;
        for (OutfitGroup group : OutfitGroup.values()) labels += font.width(Component.translatable(group.key())) + 8;
        int fx = x, room = w - 2 * (groups - 1);
        for (OutfitGroup group : OutfitGroup.values()) {
            // as wide as its label asks for; the last one takes what rounding left
            int fw = group.ordinal() == groups - 1 ? x + w - fx : (font.width(Component.translatable(group.key())) + 8) * room / labels;
            tabButton(g, theme, mx, my, fx, CONTENT_Y, fw, 12, Component.translatable(group.key()),
                    outfitGroup == group, () -> {
                        outfitGroup = group;
                        outfitRow = 0;
                    });
            fx += fw + 2;
        }

        List<Outfit> shown = outfitGroup.outfits();
        int rows = (shown.size() + CARD_COLUMNS - 1) / CARD_COLUMNS, maxRow = Math.max(0, rows - CARD_ROWS);
        outfitRow = Mth.clamp(outfitRow, 0, maxRow);
        Outfit hovered = null;
        for (int i = outfitRow * CARD_COLUMNS; i < Math.min(shown.size(), (outfitRow + CARD_ROWS) * CARD_COLUMNS); i++) {
            int cx = x + i % CARD_COLUMNS * (CARD_W + gap), cy = GRID_Y + (i / CARD_COLUMNS - outfitRow) * (CARD_H + gap);
            if (card(g, theme, mx, my, cx, cy, shown.get(i))) hovered = shown.get(i);
        }
        hoveredOutfit = hovered;
        if (maxRow > 0) {
            int sx = x + w - 3, viewH = CARD_ROWS * (CARD_H + gap) - gap, thumbH = viewH * CARD_ROWS / rows;
            int thumbY = GRID_Y + (viewH - thumbH) * outfitRow / maxRow;
            g.fill(sx, GRID_Y, sx + 3, GRID_Y + viewH, theme.screenDeep());
            g.fill(sx, thumbY, sx + 3, thumbY + thumbH, theme.accent());
            g.fill(sx, thumbY, sx + 3, thumbY + 1, theme.accentLight());
        }

        // the one under the mouse, or else the one it wears
        Outfit about = hovered != null ? hovered : look.outfitType();
        int y = GRID_Y + CARD_ROWS * (CARD_H + gap);
        boolean known = about == look.outfitType() || unlocked(about);
        g.drawString(font, Component.translatable(!known ? "bubie.look.locked"
                : "bubie." + (about == Outfit.NONE ? "look." : "") + "outfit." + about.id()), x, y, theme.ink(), false);
        if (outfitGroup == OutfitGroup.FOUND) {
            Outfit[] all = Outfit.of(OutfitSet.EXPLORATION);
            String count = Arrays.stream(all).filter(this::unlocked).count() + "/" + all.length;
            g.drawString(font, count, x + w - font.width(count), y, theme.ink(), false);
        }
        if (about != Outfit.NONE || outfitGroup == OutfitGroup.FOUND) {
            var lines = font.split(Component.translatable(about == Outfit.NONE ? "bubie.look.found_hint"
                    : "bubie.outfit." + about.id() + (known ? ".desc" : ".hint")), w);
            for (int i = 0; i < Math.min(3, lines.size()); i++) g.drawString(font, lines.get(i), x, y + 9 + i * 9, theme.inkSoft(), false);
        }
        hatToggle(g, theme, mx, my, x, H - 42, w);
    }

    /**
     * The profession hat toggle, under the outfits. In the bare hoodie it turns the job hat on or off; with an outfit
     * it puts the job hat in place of the outfit's own hat.
     */
    private void hatToggle(GuiGraphics g, BubieUi.Theme theme, int mx, int my, int x, int y, int w) {
        int h = 12;
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        Component tip = !BubieJobHatModel.hasHat(bubie.getJob()) ? Component.translatable("bubie.look.job_hat.tip_no_job")
                : look.outfitType() != Outfit.NONE ? Component.translatable("bubie.look.job_hat.tip_outfit") : null;
        // its own label: the shared one is made for the dark screen, not for the casing
        BubieUi.check(g, theme, font, x, y, w, h, Component.empty(), look.showsJobHat(), hover);
        g.drawString(font, Component.translatable("bubie.look.job_hat"), x + 11, y + 2, hover ? theme.ink() : theme.inkSoft(), false);
        hits.add(new Hit(x, y, w, h, () -> set(look.withShowsJobHat(!look.showsJobHat())), tip));
    }

    /** Whether the player may pick it: one not found yet still counts on the Bubie that came wearing it. */
    private boolean unlocked(Outfit outfit) {
        return outfit == bubie.getSavedLook().outfitType() || Wardrobe.unlocked(minecraft.player, outfit);
    }

    /** One outfit, on a small copy of this Bubie in the colours being tried on; returns whether the mouse is on it. */
    private boolean card(GuiGraphics g, BubieUi.Theme theme, int mx, int my, int x, int y, Outfit outfit) {
        boolean active = look.outfitType() == outfit, known = active || unlocked(outfit);
        boolean hover = mx >= x && mx < x + CARD_W && my >= y && my < y + CARD_H;
        g.fill(x, y, x + CARD_W, y + CARD_H, active ? theme.accent() : hover ? theme.accentDark() : theme.screenDeep());
        g.fill(x + 1, y + 1, x + CARD_W - 1, y + CARD_H - 1, !known ? theme.dim() : hover ? theme.screenHover() : theme.screenLine());
        BubieEntity model = models.computeIfAbsent(outfit, o -> Bubie.BUBIE_ENTITY.get().create(bubie.level()));
        if (model != null) {
            model.showAsItem(look.withOutfit(outfit), bubie.getJob(), ItemStack.EMPTY);
            g.enableScissor(left + x + 1, top + y + 1, left + x + CARD_W - 1, top + y + CARD_H - 1);
            if (!known) g.setColor(0.0F, 0.0F, 0.0F, 1.0F); // only its shape
            drawModel(g, model, x + CARD_W / 2.0F, y + CARD_H - 5, 24.0F, DEFAULT_YAW);
            g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            g.disableScissor();
        }
        if (active) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 200); // over the model
            g.fill(x + CARD_W - 11, y, x + CARD_W, y + 11, theme.accent());
            g.drawString(font, "✔", x + CARD_W - 9, y + 2, theme.screenDeep(), false);
            g.pose().popPose();
        }
        if (known) hits.add(new Hit(x, y, CARD_W, CARD_H, () -> set(look.withOutfit(outfit)), null));
        return hover;
    }

    /** Firmware personality picker: one card each, showing each temperament and its effect. */
    private void firmware(GuiGraphics g, BubieUi.Theme theme, int mx, int my) {
        int x = RIGHT, w = W - 8 - RIGHT, y = CONTENT_Y;
        g.drawString(font, Component.translatable("bubie.look.firmware.hint"), x, y, theme.inkSoft(), false);
        y += 12;
        for (Personality p : Personality.values()) {
            int h = 29;
            boolean active = personality == p;
            boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
            g.fill(x, y, x + w, y + h, active ? theme.accent() : hover ? theme.screenHover() : theme.screenLine());
            g.fill(x, y + h - 1, x + w, y + h, active ? theme.accentDark() : theme.screenDeep());
            int titleColor = active ? theme.screenDeep() : theme.accentLight();
            int descColor = active ? theme.screen() : theme.dim();
            g.drawString(font, Component.translatable(p.key()), x + 6, y + 2, titleColor, false);
            if (active) g.drawString(font, "✔", x + w - 12, y + 2, theme.screenDeep(), false);
            Component fullDesc = Component.translatable(p.descKey());
            var lines = font.split(fullDesc, w - 12);
            for (int li = 0; li < Math.min(2, lines.size()); li++) {
                g.drawString(font, lines.get(li), x + 6, y + 11 + li * 9, descColor, false);
            }
            final Personality chosen = p;
            hits.add(new Hit(x, y, w, h, () -> personality = chosen, lines.size() > 2 ? fullDesc : null));
            y += h + 1;
        }
    }

    private void tabs(GuiGraphics g, BubieUi.Theme theme, int mx, int my) {
        String[] keys = {"bubie.look.tab.appearance", "bubie.look.tab.outfits", "bubie.look.tab.firmware"};
        int gap = 3, x = RIGHT, total = W - 8 - RIGHT;
        int w = (total - gap * (keys.length - 1)) / keys.length;
        for (int i = 0; i < keys.length; i++) {
            int tw = i == keys.length - 1 ? total - (w + gap) * i : w;
            Component label = Component.translatable(keys[i]);
            boolean active = tab == i;
            final int index = i;
            tabButton(g, theme, mx, my, x, TAB_Y, tw, TAB_H, label, active, () -> selectTab(index));
            x += tw + gap;
        }
    }

    /** A tab, or a filter: its label shrinks to fit. */
    private void tabButton(GuiGraphics g, BubieUi.Theme theme, int mx, int my, int x, int y, int w, int h, Component label,
                           boolean active, Runnable action) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        BubieUi.button(g, theme, font, x, y, w, h, Component.empty(), active, hover);
        label(g, label, x, y, w, h, active ? theme.screenDeep() : hover ? theme.accentLight() : theme.accent());
        hits.add(new Hit(x, y, w, h, action, null));
    }

    /** Centered text that shrinks to fit: languages differ a lot in length. */
    private void label(GuiGraphics g, Component text, int x, int y, int w, int h, int color) {
        int lw = font.width(text);
        float scale = lw > w - 4 ? (w - 4) / (float) lw : 1.0F;
        g.pose().pushPose();
        g.pose().translate(x + w / 2.0F, y + (h - 8 * scale) / 2.0F, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.drawString(font, text, -lw / 2, 0, color, false);
        g.pose().popPose();
    }

    private void drawBubie(GuiGraphics g, int x, int y, int w, int h) {
        // an outfit under the mouse is tried on by the big one right away
        bubie.previewLook = tab == 1 && hoveredOutfit != null && unlocked(hoveredOutfit) ? look.withOutfit(hoveredOutfit) : look;
        g.enableScissor(x, y, x + w, y + h);
        drawModel(g, bubie, x + w / 2.0F, y + h - 24, 82.0F, yaw);
        g.disableScissor();
    }

    /** A Bubie standing with its feet at {@code x, y}, turned by {@code yaw}; its own rotation is given back. */
    private static void drawModel(GuiGraphics g, BubieEntity bubie, float x, float y, float scale, float yaw) {
        float bodyRot = bubie.yBodyRot, yRot = bubie.getYRot(), xRot = bubie.getXRot();
        float headO = bubie.yHeadRotO, head = bubie.yHeadRot, bodyO = bubie.yBodyRotO;
        float angle = 180.0F + yaw;
        bubie.yBodyRot = angle;
        bubie.yBodyRotO = angle;
        bubie.setYRot(angle);
        bubie.setXRot(0);
        bubie.yHeadRot = angle;
        bubie.yHeadRotO = angle;
        Quaternionf pose = new Quaternionf().rotateZ(Mth.PI).rotateX(-0.18F);
        Quaternionf camera = new Quaternionf().rotateX(-0.18F);
        InventoryScreen.renderEntityInInventory(g, x, y, scale, new Vector3f(0, 0, 0), pose, camera, bubie);
        bubie.yBodyRot = bodyRot;
        bubie.yBodyRotO = bodyO;
        bubie.setYRot(yRot);
        bubie.setXRot(xRot);
        bubie.yHeadRot = head;
        bubie.yHeadRotO = headO;
    }

    private int swatches(GuiGraphics g, BubieUi.Theme theme, int mx, int my, int y, String label, List<Look.Swatch> list,
                         int selected, java.util.function.IntConsumer pick, Component note) {
        Component text = Component.translatable(label);
        g.drawString(font, text, RIGHT, y, theme.inkSoft(), false);
        if (note != null) g.drawString(font, note, W - 8 - font.width(note), y, theme.dim(), false);
        y += 11;
        int size = 13, step = 15;
        for (int i = 0; i < list.size(); i++) {
            int sx = RIGHT + i * step;
            int[] ramp = list.get(i).ramp();
            boolean on = i == selected;
            boolean hover = mx >= sx && mx < sx + size && my >= y && my < y + size;
            if (on) g.fill(sx - 2, y - 2, sx + size + 2, y + size + 2, theme.accent());
            g.fill(sx - 1, y - 1, sx + size + 1, y + size + 1, on ? theme.outline() : hover ? theme.inkSoft() : theme.casingDeep());
            g.fill(sx, y, sx + size, y + size, 0xFF000000 | ramp[1]);
            g.fill(sx, y, sx + size, y + 2, 0xFF000000 | ramp[0]);
            g.fill(sx, y + size - 3, sx + size, y + size, 0xFF000000 | ramp[2]);
            final int index = i;
            hits.add(new Hit(sx, y, size, size, () -> pick.accept(index),
                    Component.translatable("bubie.color." + list.get(i).id())));
        }
        return y + size + 6;
    }

    private int picker(GuiGraphics g, BubieUi.Theme theme, int mx, int my, int y, String label, String nameKey, Runnable prev, Runnable next) {
        g.drawString(font, Component.translatable(label), RIGHT, y, theme.inkSoft(), false);
        y += 11;
        int w = W - 8 - RIGHT;
        BubieUi.screen(g, theme, RIGHT, y, w, 20);
        button(g, theme, mx, my, RIGHT + 3, y + 3, 14, Component.literal("◀"), false, prev);
        button(g, theme, mx, my, RIGHT + w - 17, y + 3, 14, Component.literal("▶"), false, next);
        BubieUi.face(g, look, Face.IDLE, RIGHT + 22, y + 3, 1);
        Component name = Component.translatable(nameKey);
        g.drawString(font, name, RIGHT + 56 + (w - 76 - font.width(name)) / 2, y + 6, theme.accent(), false);
        return y + 26;
    }

    private void button(GuiGraphics g, BubieUi.Theme theme, int mx, int my, int x, int y, int w, Component text, boolean active, Runnable action) {
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + 14;
        if (active) {
            g.fill(x - 1, y - 1, x + w + 1, y + 15, theme.accentDark());
            BubieUi.button(g, theme, font, x, y, w, 14, Component.empty(), true, hover);
            label(g, text, x, y, w, 14, theme.screenDeep());
        } else {
            g.fill(x, y, x + w, y + 14, hover ? theme.casingHi() : theme.casingShade());
            g.fill(x, y + 13, x + w, y + 14, theme.casingDeep());
            label(g, text, x, y, w, 14, theme.ink());
        }
        hits.add(new Hit(x, y, w, 14, action, null));
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (nameBox != null) {
            if (nameBox.mouseClicked(mouseX, mouseY, button)) {
                setFocused(nameBox);
                nameBox.setFocused(true);
                return true;
            }
            nameBox.setFocused(false);
            if (getFocused() == nameBox) setFocused(null);
        }
        double mx = mouseX - left, my = mouseY - top;
        if (button == 0) {
            for (Hit hit : List.copyOf(hits)) {
                if (hit.contains(mx, my)) {
                    hit.action().run();
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return true;
                }
            }
            if (mx >= STAGE_X && mx < STAGE_X + STAGE_W && my >= STAGE_Y && my < STAGE_Y + STAGE_H) {
                dragging = true;
                lastX = mouseX;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (nameBox != null && nameBox.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
                nameBox.setFocused(false);
                setFocused(null);
            } else {
                nameBox.keyPressed(key, scan, modifiers);
            }
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (tab == 1 && mouseX >= left + RIGHT) {
            outfitRow -= (int) Math.signum(scrollY); // kept in range when drawn
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragging) {
            yaw -= (float) (mouseX - lastX) * 2.0F;
            lastX = mouseX;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging) {
            dragging = false;
            spinPause = System.currentTimeMillis() + 3000;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /** For the screenshot director. */
    void setLook(Look next) {
        set(next);
    }

    /** For the screenshot director: the filter (0 = all) and the first row on show. */
    void showOutfits(int group, int row) {
        outfitGroup = OutfitGroup.values()[group];
        outfitRow = row;
    }

    /** 0 = appearance, 1 = outfits (opened where the one it wears is), 2 = firmware. */
    void selectTab(int index) {
        tab = Mth.clamp(index, 0, 2);
        hoveredOutfit = null;
        outfitGroup = OutfitGroup.ALL;
        outfitRow = Math.max(0, look.outfit() / CARD_COLUMNS - 1);
    }
}
