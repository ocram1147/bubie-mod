package com.bubie.client;

import com.bubie.Bubie;
import com.bubie.BubieClientConfig;
import com.bubie.BubieConfig;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.CourierMode;
import com.bubie.job.StopReason;
import com.bubie.job.Orders;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.client.renderer.Rect2i;
import com.bubie.network.FilterDrop;
import net.minecraft.core.registries.BuiltInRegistries;
import com.bubie.job.BringOrder;
import com.bubie.network.OrderPayload;
import com.bubie.entity.DigFilter;
import com.bubie.entity.Dj;
import com.bubie.entity.DamageLog;
import com.bubie.entity.JobType;
import com.bubie.entity.MineMode;
import com.bubie.entity.Mode;
import com.bubie.entity.Status;
import com.bubie.entity.WorkArea;
import com.bubie.compat.BlueprintCompat;
import com.bubie.item.ChipItem;
import com.bubie.item.ChipType;
import com.bubie.menu.BubieMenu;
import com.bubie.network.BubieCommandPayload;
import com.bubie.network.DummyLogPayload;
import com.bubie.network.RenamePayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The Bubie's menu. Left: a dark "screen" with four tabs (Job, Area, Status, DJ). Right: the Bubie's storage, its tool,
 * fuel and chips, and the player's inventory, on the cream casing.
 */
public class BubieScreen extends AbstractContainerScreen<BubieMenu> {
    /** Status first: the menu opens on the Bubie itself, with its mode one click away. */
    private enum Tab { STATUS, JOB, AREA, DJ }

    private static final int PANEL_X = 7, PANEL_Y = 7, PANEL_W = 108, PANEL_H = 214;
    private static Tab tab = Tab.STATUS;

    /** For the screenshot director. */
    static void selectTab(int index) {
        tab = Tab.values()[index];
    }

    /** Opens the orders of a job, as its button does. */
    void editOrders(JobType job) {
        tab = Tab.values()[1];
        editing = job;
    }

    private record Hit(int x, int y, int w, int h, Runnable action, Component tip) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final List<Hit> hits = new ArrayList<>();
    private int mouseX, mouseY;

    public BubieScreen(BubieMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = BubieMenu.GRID_X + 162 + 7;
        imageHeight = 228;
        inventoryLabelX = BubieMenu.GRID_X;
        inventoryLabelY = BubieMenu.INV_Y - 11;
    }

    private void send(int command, int value) {
        BubieEntity bubie = menu.bubie();
        if (bubie != null) PacketDistributor.sendToServer(new BubieCommandPayload(bubie.getId(), command, value));
    }

    /** The window follows the shell colour of the Bubie it shows. */
    private BubieUi.Theme theme() {
        BubieEntity bubie = menu.bubie();
        return bubie != null ? BubieUi.Theme.of(bubie.getLook()) : BubieUi.Theme.DEFAULT;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        BubieMenu.djTabOpen = tab == Tab.DJ;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        // what a panel button does
        double rx = mouseX - leftPos, ry = mouseY - topPos;
        for (Hit hit : hits) {
            if (hit.tip() != null && hit.contains(rx, ry)) {
                BubieUi.tooltip(g, font, hit.tip(), mouseX, mouseY);
                break;
            }
        }
        // a hit in the Dummy's log, in full
        if (tab == Tab.JOB) {
            for (DummyRow row : dummyRows) {
                if (row.contains(rx, ry)) {
                    g.renderComponentTooltip(font, row.tip(), mouseX, mouseY);
                    break;
                }
            }
        }
        // what goes in an empty equipment slot
        if (hoveredSlot != null && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            int index = hoveredSlot.index;
            String key = index == BubieMenu.TOOL ? "bubie.ui.hint.tool" : index == BubieMenu.FUEL ? "bubie.ui.hint.fuel"
                    : index == BubieMenu.DRIVE ? "bubie.ui.hint.drive"
                    : index >= BubieMenu.CHIPS && index < BubieMenu.DISC ? "bubie.ui.hint.chip"
                    : index == BubieMenu.DISC ? "bubie.ui.hint.disc" : null;
            if (key != null) g.renderTooltip(font, font.split(Component.translatable(key), 160), mouseX, mouseY);
        }
    }

    private int chips(ChipType type) {
        int n = 0;
        for (int i = BubieMenu.CHIPS; i < BubieMenu.DISC; i++) {
            if (menu.getSlot(i).getItem().getItem() instanceof ChipItem chip && chip.type() == type) n++;
        }
        return n;
    }

    private int maxAreaSide() {
        return BubieConfig.AREA_SIZE.get() * (1 + chips(ChipType.RANGE));
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        int x = leftPos, y = topPos;
        BubieUi.casing(g, theme(), x, y, imageWidth, imageHeight);
        BubieUi.screen(g, theme(), x + PANEL_X, y + PANEL_Y, PANEL_W, PANEL_H);
        for (int sy = y + PANEL_Y + 2; sy < y + PANEL_Y + PANEL_H - 1; sy += 4) {
            g.fill(x + PANEL_X + 1, sy, x + PANEL_X + PANEL_W - 1, sy + 1, 0x12000000);
        }
        int open = menu.openSlots();
        for (int i = 0; i < BubieEntity.STORAGE_SLOTS; i++) {
            int sx = x + BubieMenu.GRID_X + (i % 9) * 18, sy = y + BubieMenu.GRID_Y + (i / 9) * 18;
            if (i < open) BubieUi.slot(g, theme(), sx, sy);
            else BubieUi.lockedSlot(g, theme(), sx, sy, true);
        }
        if (tab == Tab.DJ) BubieUi.slot(g, theme(), x + BubieMenu.DISC_X, y + BubieMenu.DISC_Y);
        BubieUi.slot(g, theme(), x + BubieMenu.GRID_X, y + BubieMenu.EQUIP_Y);
        BubieUi.slot(g, theme(), x + BubieMenu.GRID_X + 24, y + BubieMenu.EQUIP_Y);
        BubieUi.slot(g, theme(), x + BubieMenu.GRID_X + BubieMenu.DRIVE_X, y + BubieMenu.EQUIP_Y);
        for (int i = 0; i < BubieEntity.CHIP_SLOTS; i++) BubieUi.slot(g, theme(), x + BubieMenu.GRID_X + 72 + i * 18, y + BubieMenu.EQUIP_Y);
        for (int i = 0; i < 27; i++) BubieUi.slot(g, theme(), x + BubieMenu.GRID_X + (i % 9) * 18, y + BubieMenu.INV_Y + (i / 9) * 18);
        for (int i = 0; i < 9; i++) BubieUi.slot(g, theme(), x + BubieMenu.GRID_X + i * 18, y + BubieMenu.INV_Y + 58);
        BubieEntity bubie = menu.bubie();
        // energy bar
        if (bubie != null) {
            int bx = x + BubieMenu.GRID_X + 44, by = y + 126;
            BubieUi.bar(g, theme(), bx, by, 90, 5, bubie.energyFraction(), BubieUi.energy(bubie.energyFraction()));
        }
    }

    // ------------------------------------------------------------- renaming (click the name over the storage)

    /** The name being typed; hidden unless renaming. */
    @Nullable
    private EditBox nameBox;

    @Override
    protected void init() {
        super.init();
        nameBox = new EditBox(font, leftPos + BubieMenu.GRID_X - 2, topPos + 4, 140, 13, Component.translatable("bubie.ui.rename"));
        nameBox.setMaxLength(BubieEntity.MAX_NAME);
        nameBox.setVisible(false);
        addRenderableWidget(nameBox);
    }

    private boolean renaming() {
        return nameBox != null && nameBox.isVisible();
    }

    private void startRename() {
        BubieEntity bubie = menu.bubie();
        if (bubie == null || nameBox == null) return;
        nameBox.setValue(bubie.hasCustomName() ? bubie.getCustomName().getString() : "");
        nameBox.setVisible(true);
        setFocused(nameBox);
        nameBox.setFocused(true);
    }

    private void endRename(boolean save) {
        if (!renaming()) return;
        BubieEntity bubie = menu.bubie();
        if (save && bubie != null) PacketDistributor.sendToServer(new RenamePayload(bubie.getId(), nameBox.getValue()));
        nameBox.setFocused(false);
        nameBox.setVisible(false);
        setFocused(null);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (renaming()) {
            // typing a name: Enter keeps it, Esc drops it, and no key closes the menu (E is the inventory key)
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) endRename(true);
            else if (key == GLFW.GLFW_KEY_ESCAPE) endRename(false);
            else nameBox.keyPressed(key, scan, modifiers);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    /** Its name now (it changes while the menu is open), with a pencil: click to rename. */
    private void drawName(GuiGraphics g, @Nullable BubieEntity bubie) {
        if (renaming()) return;
        Component name = bubie != null ? bubie.getDisplayName() : title;
        String shown = BubieUi.fit(font, name.getString(), 86);
        g.drawString(font, shown, BubieMenu.GRID_X, 7, theme().ink(), false);
        if (bubie == null) return;
        int w = font.width(shown);
        String cargo = orderLabel("load", menu.openSlots()).getString();
        g.drawString(font, cargo, BubieMenu.GRID_X + 162 - font.width(cargo), 7, theme().inkSoft(), false);
        boolean hover = hover(BubieMenu.GRID_X - 1, 5, w + 13, 11);
        g.drawString(font, "✎", BubieMenu.GRID_X + w + 4, 7, hover ? theme().accentDark() : theme().inkMuted(), false);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        drawName(g, menu.bubie());
        g.drawString(font, Component.translatable("bubie.ui.tool"), BubieMenu.GRID_X, BubieMenu.EQUIP_Y - 10, theme().inkSoft(), false);
        g.drawString(font, Component.translatable("bubie.ui.chips"), BubieMenu.GRID_X + 72, BubieMenu.EQUIP_Y - 10, theme().inkSoft(), false);
        g.drawString(font, Component.translatable("bubie.ui.energy"), BubieMenu.GRID_X, 124, theme().inkSoft(), false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, theme().inkSoft(), false);
        BubieEntity bubie = menu.bubie();
        if (bubie != null) {
            String pct = Math.round(bubie.energyFraction() * 100) + "%";
            g.drawString(font, pct, BubieMenu.GRID_X + 162 - font.width(pct), 124, theme().inkSoft(), false);
        }
        hits.clear();
        steps.clear();
        if (bubie == null) return;
        drawLocked(g, bubie);
        if (!renaming()) {
            hits.add(new Hit(BubieMenu.GRID_X - 1, 5, Math.min(86, font.width(bubie.getDisplayName())) + 13, 11, this::startRename,
                    Component.translatable("bubie.ui.rename.tip")));
        }
        drawTabs(g, bubie);
        int cx = PANEL_X + 4, cy = PANEL_Y + 22;
        switch (tab) {
            case JOB -> drawJob(g, bubie, cx, cy);
            case AREA -> drawArea(g, bubie, cx, cy);
            case STATUS -> drawStatus(g, bubie, cx, cy);
            case DJ -> drawDj(g, bubie, cx, cy);
        }
    }

    /**
     * The storage rows its drive does not open yet: their outlines stay, and a plate over them names the item that
     * opens them. The whole sentence is the tooltip, so no language has to fit it in.
     */
    private void drawLocked(GuiGraphics g, BubieEntity bubie) {
        int open = menu.openSlots();
        if (open >= BubieEntity.STORAGE_SLOTS) return;
        boolean none = bubie.drive().isEmpty();
        int x = BubieMenu.GRID_X, y = BubieMenu.GRID_Y + open / 9 * 18;
        int w = 160, h = (BubieEntity.STORAGE_SLOTS - open) / 9 * 18 - 2;
        Component item = Component.translatable(none ? "item.bubie.hard_drive" : "item.bubie.solid_state_drive");
        String name = BubieUi.fit(font, item.getString(), w - 30);
        int pw = font.width(name) + 19, px = x + (w - pw) / 2, py = y + (h - 13) / 2;
        g.fill(px, py, px + pw, py + 13, BubieUi.faint(theme()));
        g.fill(px + 1, py + 1, px + pw - 1, py + 12, theme().casing());
        BubieUi.padlock(g, px + 4, py + 2, theme().inkSoft());
        g.drawString(font, name, px + 14, py + 3, theme().inkSoft(), false);
        tipArea(x, y, w, h, Component.translatable(none ? "bubie.ui.locked.no_drive" : "bubie.ui.locked"));
    }

    // ------------------------------------------------------------- panel parts (coordinates relative to the GUI)

    private boolean hover(int x, int y, int w, int h) {
        int mx = mouseX - leftPos, my = mouseY - topPos;
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, Component text, boolean active, Runnable action) {
        button(g, x, y, w, h, text, active, action, null);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, Component text, boolean active, Runnable action, Component tip) {
        BubieUi.button(g, theme(), font, x, y, w, h, text, active, hover(x, y, w, h));
        hits.add(new Hit(x, y, w, h, action, tip));
    }

    private void fittedButton(GuiGraphics g, int x, int y, int w, int h, Component label, boolean active, Runnable action,
                              @Nullable Component tip) {
        if (font.width(label) > w - 4) tip = tip == null ? label : label.copy().append("\n").append(tip);
        button(g, x, y, w, h, label, active, action, tip);
    }

    /** A chosen value (see {@link BubieUi#field}); with an action, a click changes it. */
    private void field(GuiGraphics g, int x, int y, int w, int h, Component text, String mark, @Nullable Runnable action,
                       @Nullable Component tip) {
        if (font.width(text) > w - 7 - (mark.isEmpty() ? 0 : font.width(mark) + 4)) {
            tip = tip == null ? text : text.copy().append("\n").append(tip);
        }
        BubieUi.field(g, theme(), font, x, y, w, h, text, action == null ? "" : mark, hover(x, y, w, h));
        hits.add(new Hit(x, y, w, h, action, tip));
    }

    private void check(GuiGraphics g, int x, int y, int w, int h, Component text, boolean on, Runnable action, Component tip) {
        if (font.width(text) > w - 10) tip = text.copy().append("\n").append(tip);
        BubieUi.check(g, theme(), font, x, y, w, h, text, on, hover(x, y, w, h));
        hits.add(new Hit(x, y, w, h, action, tip));
    }

    /** A square button with an item as its picture; the tooltip says what it does. */
    private void iconButton(GuiGraphics g, int x, int y, int w, ItemStack icon, Runnable action, Component tip) {
        button(g, x, y, w, 18, Component.empty(), false, action, tip);
        g.renderItem(icon, x + (w - 16) / 2, y + 1);
    }

    private static Component tip(String key, Object... args) {
        return Component.translatable("bubie.ui.tip." + key, args);
    }

    /** A tooltip over a spot of the panel that is not a button. */
    private void tipArea(int x, int y, int w, int h, Component tip) {
        hits.add(new Hit(x, y, w, h, null, tip));
    }

    /**
     * "Show in world": closes the menu and flies the camera out around the Bubie's area, where a click picks its chest
     * or Station (WorldViewScreen). With the 3D view off in the client config, only outlines it for ten seconds.
     */
    private void showInWorld(BubieEntity bubie) {
        if (!BubieClientConfig.WORLD_VIEW.get() || minecraft == null || minecraft.player == null) {
            preview(bubie);
            return;
        }
        minecraft.player.closeContainer();
        minecraft.setScreen(new WorldViewScreen(bubie, maxAreaSide()));
    }

    /** Shows the work area in the world for ten seconds. */
    private static void preview(BubieEntity bubie) {
        bubie.previewUntil = bubie.level().getGameTime() + 200;
    }

    private void label(GuiGraphics g, Component text, int x, int y) {
        g.drawString(font, text, x, y, theme().dim(), false);
    }

    private int paragraph(GuiGraphics g, Component text, int x, int y, int color) {
        for (FormattedCharSequence line : font.split(text, PANEL_W - 8)) {
            g.drawString(font, line, x, y, color, false);
            y += 10;
        }
        return y;
    }

    /** The same, but never below {@code bottom}: the last line that fits ends with "…" when there is more. */
    private int paragraph(GuiGraphics g, Component text, int x, int y, int color, int bottom) {
        int w = PANEL_W - 8, fits = Math.max(0, (bottom - y) / 10);
        if (font.split(text, w).size() <= fits) return paragraph(g, text, x, y, color);
        var lines = font.getSplitter().splitLines(text, w, net.minecraft.network.chat.Style.EMPTY);
        for (int i = 0; i < fits; i++, y += 10) {
            String line = lines.get(i).getString();
            g.drawString(font, i < fits - 1 ? line : BubieUi.fit(font, line + " " + lines.get(i + 1).getString(), w), x, y, color, false);
        }
        return y;
    }

    /** What this Bubie carries, from the menu's own slots. */
    private Component cargo() {
        return StopReason.cargo(menu.slots.subList(0, BubieEntity.STORAGE_SLOTS).stream().map(net.minecraft.world.inventory.Slot::getItem).toList());
    }

    /** A how-to at the bottom of a tab, left out when it would run past the panel. */
    private void helpIfFits(GuiGraphics g, Component help, int x, int y) {
        if (y + font.split(help, PANEL_W - 8).size() * 10 <= PANEL_Y + PANEL_H - 2) paragraph(g, help, x, y, theme().dim());
    }

    private static final ItemStack AREA_ICON = new ItemStack(Items.FILLED_MAP), DJ_ICON = new ItemStack(Items.JUKEBOX);
    private static final ItemStack CHEST_ICON = new ItemStack(Items.CHEST), PLAYER_ICON = new ItemStack(Items.PLAYER_HEAD);

    /** Four pictures, named on hover: this Bubie's face for Status and the job it has for Job, so both say whose menu it is. */
    private void drawTabs(GuiGraphics g, BubieEntity bubie) {
        for (Tab t : Tab.values()) {
            int x = PANEL_X + 4 + t.ordinal() * 25, y = PANEL_Y + 2;
            var label = Component.translatable("bubie.ui.tab." + t.name().toLowerCase(java.util.Locale.ROOT));
            button(g, x, y, 24, 18, Component.empty(), tab == t,
                    () -> { tab = t; editing = null; choosing = false; }, label);
            switch (t) {
                case STATUS -> BubieUi.portrait(g, bubie.getLook().pack(), bubie.getFace().ordinal(), x + 3, y + 1);
                case JOB -> g.renderItem(JobIcons.of(bubie.getJob()), x + 4, y + 1);
                case AREA -> g.renderItem(AREA_ICON, x + 4, y + 1);
                case DJ -> g.renderItem(DJ_ICON, x + 4, y + 1);
            }
        }
    }

    private static final int STAGE_H = 52, CELL_H = 20, COLS = 4;

    /** The Bubie the Job tab shows, made on the client and never added to the world. */
    @Nullable
    private BubieEntity stage;

    /** Every job the menu offers, in its order: no job first. The Builder only where Base Blueprint is installed. */
    private static List<JobType> pickable() {
        List<JobType> list = new ArrayList<>();
        JobType j = JobType.NONE;
        do {
            if (j != JobType.BUILDER || BlueprintCompat.loaded()) list.add(j);
            j = j.step(1);
        } while (j != JobType.NONE);
        return list;
    }

    /**
     * The Bubie, big and in 3D, wearing the hat of {@code job} and looking at the mouse. Hovering a job in the grid
     * shows it on the Bubie before it is picked.
     */
    private void drawStage(GuiGraphics g, BubieEntity bubie, JobType job, int x, int y, int w, int h) {
        if (minecraft == null || minecraft.level == null) return;
        if (stage == null || stage.level() != minecraft.level) {
            stage = Bubie.BUBIE_ENTITY.get().create(minecraft.level);
            if (stage == null) return;
        }
        stage.showAsItem(bubie.getLook(), job, bubie.getMainHandItem());
        stage.tickCount = (int) (Util.getMillis() / 50L);
        g.fill(x, y, x + w, y + h, 0x40000000);
        g.fill(x + 12, y + h - 6, x + w - 12, y + h - 5, 0x30FFFFFF);
        float look = (float) Math.atan((x + w / 2.0F - (mouseX - leftPos)) / 40.0F);
        float angle = 180.0F + look * 40.0F;
        stage.yBodyRot = angle;
        stage.yBodyRotO = angle;
        stage.setYRot(angle);
        stage.setXRot(0);
        stage.yHeadRot = angle;
        stage.yHeadRotO = angle;
        Quaternionf pose = new Quaternionf().rotateZ(Mth.PI).rotateX(-0.12F);
        Quaternionf camera = new Quaternionf().rotateX(-0.12F);
        g.enableScissor(leftPos + x, topPos + y, leftPos + x + w, topPos + y + h);
        InventoryScreen.renderEntityInInventory(g, x + w / 2.0F, y + h - 7, (h - 12) * 0.85F,
                new Vector3f(0, 0, 0), pose, camera, stage);
        g.disableScissor();
    }

    /**
     * The job: the Bubie in 3D on top, then one picture per job to pick from (hover to see it on the Bubie, the
     * tooltip says what it does), then the options that belong to the picked job.
     */
    private JobType editing;
    /** The steppers drawn this frame, so the wheel works over each of them. */
    private record Step(int y, int height, int action) {
    }
    private final List<Step> steps = new ArrayList<>();
    private boolean choosing;
    private static final int SAMPLE_Y = PANEL_Y + 38;

    public boolean acceptsGhost() {
        var bot = menu.bubie();
        return tab == Tab.JOB && bot != null && editing == bot.getJob() && !renaming()
                && bot.isOwnedBy(minecraft.player) && !bot.orders().bring.active();
    }

    public Rect2i ghostArea(int slot) {
        return new Rect2i(leftPos + PANEL_X + BubieUi.PAD + slot * 20, topPos + SAMPLE_Y, 19, 19);
    }

    public boolean dropGhost(int slot, ItemStack stack) {
        if (!acceptsGhost() || stack.isEmpty() || slot < 0 || slot >= 5) return false;
        PacketDistributor.sendToServer(new FilterDrop(menu.containerId, menu.bubie().getId(), editing.ordinal(), slot,
                BuiltInRegistries.ITEM.getKey(stack.getItem())));
        selectedQuota = slot;
        playClick();
        return true;
    }

    private int increment() { return hasShiftDown() ? 64 : hasControlDown() ? 8 : 1; }

    private void stepper(GuiGraphics g, int x, int y, int qty, int action) {
        stepper(g, x, y, 15, Component.literal(String.valueOf(qty)), action, orderLabel("step"));
    }

    private void stepper(GuiGraphics g, int x, int y, int h, Component value, int action, Component tip) {
        steps.add(new Step(y, h, action));
        for (int direction = -1; direction <= 1; direction += 2) {
            int sign = direction;
            int bx = direction < 0 ? x : x + 77;
            button(g, bx, y, 23, h, Component.literal(direction < 0 ? "−" : "+"), false,
                    () -> order(action, sign * increment()), tip);
        }
        g.fill(x + 25, y, x + 75, y + h, theme().screenDeep());
        BubieUi.centered(g, font, value, x + 25, y, 50, h, theme().accentLight());
        tipArea(x + 25, y, 50, h, tip);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy != 0 && x >= leftPos + PANEL_X + 4 && x < leftPos + PANEL_X + 104) {
            for (Step step : steps) {
                if (y < topPos + step.y() || y >= topPos + step.y() + step.height()) continue;
                order(step.action(), (int) Math.signum(dy) * increment());
                return true;
            }
        }
        return super.mouseScrolled(x, y, dx, dy);
    }
    private int selectedQuota;

    private Component orderLabel(String key, Object... args) {
        return Component.translatable("bubie.order." + key, args);
    }

    private void order(int action, int value) {
        if (editing != null && menu.bubie() != null)
            PacketDistributor.sendToServer(new OrderPayload(menu.bubie().getId(), editing.ordinal(), action, value));
    }

    /**
     * The orders of the picked job, top to bottom in the order they are decided: which items, from where to where,
     * how many, then the one button that starts it and a line saying how it is going. Values are fields, options are
     * check boxes, and only things that act are buttons.
     */
    private void drawOrders(GuiGraphics g, BubieEntity bot, int x, int y, int w) {
        Orders orders = bot.orders();
        var d = orders.data();
        boolean split = orders.delivery() && Orders.split(d);
        if (split && orders.sample(selectedQuota).isEmpty()) {
            for (int i = 0; i < 5; i++) {
                if (!orders.sample(i).isEmpty()) { selectedQuota = i; break; }
            }
        }
        int selected = split ? selectedQuota : -1;
        Component back = orderLabel("back");
        int backW = Math.min(w, font.width(back) + 8);
        button(g, x, y, backW, 13, back, false, () -> { editing = null; choosing = false; });
        Component job = Component.translatable(bot.getJob().key());
        if (font.width(job) <= w - backW - 4) g.drawString(font, job, x + w - font.width(job), y + 3, theme().dim(), false);
        y += 16;
        for (int i = 0; i < 5; i++) {
            int slot = i, sx = x + 20 * i;
            var stack = orders.sample(i);
            String tag = d.getString("tag" + i);
            var tip = Component.empty().append(tag.isEmpty() ? stack.getHoverName() : Component.literal("#" + tag))
                    .append("\n").append(orderLabel(split ? "eachHelp" : "help"));
            if (split && !stack.isEmpty()) tip.append("\n").append(orderLabel("quota", Orders.quota(d, slot)));
            BubieUi.ghost(g, theme(), sx, y, stack, split && slot == selected, hover(sx, y, 19, 19), !tag.isEmpty());
            hits.add(new Hit(sx, y, 19, 19, () -> {
                if (split && !hasShiftDown()) selectedQuota = slot;
                else order(Orders.TAG, slot);
            }, stack.isEmpty() ? orderLabel("help") : tip));
        }
        y += 22;
        int filter = d.getInt("filter");
        Component exact = orderLabel("exact");
        int exactW = Math.min(48, font.width(exact) + 12);
        field(g, x, y, w - exactW - 3, 13, orderLabel("filter" + filter), "▾", () -> choosing = !choosing, orderLabel("help"));
        check(g, x + w - exactW, y, exactW, 13, exact, d.getBoolean("exact"), () -> order(Orders.EXACT, 0), orderLabel("match"));
        y += 15;
        if (choosing) {
            for (int i = 0; i < 3; i++) {
                int choice = i;
                button(g, x, y + i * 15, w, 13, orderLabel("filter" + i), filter == i, () -> {
                    choosing = false;
                    if (choice != d.getInt("filter")) order(Orders.SET_FILTER, choice);
                }, orderLabel("help"));
            }
            return;
        }
        boolean allow = filter == 1;
        if (orders.bring.supported()) {
            drawBring(g, bot, orders.bring, x, y, w);
            return;
        }
        if (!orders.delivery()) {
            paragraph(g, orderLabel("help"), x, y + 2, theme().dim());
            return;
        }
        Component source = bot.getChest() == null ? orderLabel("cargo") : pos(bot.getChest());
        boolean missing = !d.contains("target") && !d.hasUUID("recipient");
        Component target = missing ? Component.literal("…")
                : d.contains("target") ? pos(BlockPos.of(d.getLong("target"))) : Component.literal(d.getString("name"));
        // the route reads as two plain lines; the three ways to set it are the buttons under them
        field(g, x, y, w, 13, orderLabel("from", source), "", null, null);
        y += 14;
        field(g, x, y, w, 13, orderLabel("to", target), "", null, null);
        y += 15;
        int third = (w - 4) / 3;
        iconButton(g, x, y, third, AREA_ICON, () -> showInWorld(bot), orderLabel("pick").copy().append("\n").append(orderLabel("routeHelp")));
        iconButton(g, x + third + 2, y, third, CHEST_ICON, () -> order(Orders.TARGET, 0), orderLabel("chest"));
        iconButton(g, x + w - third, y, third, PLAYER_ICON, () -> order(Orders.PLAYER, 0),
                orderLabel("player").copy().append("\n").append(orderLabel("team")));
        y += 21;
        field(g, x, y, w, 13, orderLabel("kind" + d.getInt("kind")), "›", () -> order(Orders.KIND, 0), orderLabel("total"));
        y += 15;
        if (allow) {
            check(g, x, y, w, 11, orderLabel("each"), split, () -> order(Orders.SPLIT, 0), orderLabel("eachHelp"));
            y += 12;
        }
        int qty = Orders.quota(d, selected);
        stepper(g, x, y, qty, split ? Orders.SLOT_AMOUNT + selected : Orders.AMOUNT);
        boolean stock = d.getInt("kind") == 2;
        if (stock && !split) {
            // one more row than the other kinds, so the rows sit closer together
            int min = Orders.minimum(d);
            stepper(g, x, y + 16, 13, min == 0 ? orderLabel("minOff") : orderLabel("min", min), Orders.MIN,
                    orderLabel("minHelp").copy().append("\n").append(orderLabel("step")));
            y += 31;
        } else y += 18;
        boolean active = d.getBoolean("active");
        int sent = Orders.delivered(d, selected);
        boolean done = !active && !stock && sent >= qty;
        boolean empty = allow;
        for (int i = 0; i < 5 && empty; i++) empty = orders.sample(i).isEmpty();
        String issue = orders.duplicateQuota() ? "duplicate" : missing ? "selectTarget" : empty ? "selectItem" : null;
        if (issue != null && !active) {
            // nothing to press until the order is whole: say what is missing where the button will be
            BubieUi.indicator(g, theme(), font, x, y + 3, w, orderLabel(issue), "", BubieUi.WARNING);
            tipArea(x, y, w, 15, orderLabel(missing ? "routeHelp" : "help"));
            return;
        }
        fittedButton(g, x, y, w, 15, orderLabel(active ? "pause" : done ? "again" : sent > 0 ? "resume" : "start"),
                !active, () -> order(Orders.START, 0), orderLabel("routeHelp"));
        y += stock && !split ? 17 : 19;
        boolean error = active && bot.getStatus().problem;
        // stopped: the reason takes the counter's room, and the bar still shows how far it got
        var status = error ? bot.statusText() : orderLabel(done ? "complete" : active ? "running" : sent > 0 ? "paused" : "ready");
        int color = error ? BubieUi.WARNING : done ? BubieUi.GREEN : theme().accentLight();
        BubieUi.indicator(g, theme(), font, x, y, w, status, stock || error ? "" : sent + "/" + qty, color);
        if (!stock) BubieUi.bar(g, theme(), x + 1, y + 11, w - 2, 3, (float) sent / qty, color);
        tipArea(x, y, w, 16, active ? StopReason.full(bot.getStatus(), bot.statusText(), cargo()) : status);
    }

    /** Bring Me: what, how many, one button, and how it is going. */
    private void drawBring(GuiGraphics g, BubieEntity bot, BringOrder bring, int x, int y, int w) {
        boolean active = bring.active();
        boolean miner = bot.getJob() == JobType.MINER;
        Component help = orderLabel("bringHelp");
        label(g, orderLabel("bring"), x, y + 1);
        y += 12;
        Component name = miner ? bring.icon().getDescription() : orderLabel("logs");
        field(g, x, y, w, 18, Component.literal("     ").append(name), "›",
                miner && !active ? () -> order(BringOrder.RESOURCE, 0) : null, help);
        g.renderItem(bring.icon().getDefaultInstance(), x + 2, y + 1);
        y += 21;
        int amount = Math.max(1, bring.amount());
        if (!active) {
            stepper(g, x, y, bring.amount(), BringOrder.QUANTITY);
            y += 18;
            fittedButton(g, x, y, w, 15, orderLabel("start"), true, () -> order(BringOrder.TOGGLE, 0), help);
            y += 19;
            if (bring.delivered() > 0) {
                BubieUi.indicator(g, theme(), font, x, y, w, orderLabel("complete"), bring.delivered() + "/" + bring.amount(),
                        bring.delivered() >= bring.amount() ? BubieUi.GREEN : theme().accentLight());
            }
            return;
        }
        boolean error = bot.getStatus().problem;
        int color = error ? BubieUi.WARNING : theme().accentLight();
        BubieUi.indicator(g, theme(), font, x, y, w, orderLabel(error ? "blocked" : "running"),
                bring.delivered() + "/" + bring.amount(), color);
        BubieUi.bar(g, theme(), x + 1, y + 11, w - 2, 3, bring.delivered() / (float) amount, color);
        y += 18;
        int top = y;
        y = paragraph(g, bot.statusText(), x, y, theme().dim()) + 3;
        tipArea(x, top, w, y - top, StopReason.full(bot.getStatus(), bot.statusText(), cargo()));
        if (!bring.returning()) {
            fittedButton(g, x, y, w, 13, orderLabel("recall"), false, () -> order(BringOrder.RETURN, 0), help);
            y += 15;
        }
        fittedButton(g, x, y, w, 13, orderLabel("cancel"), false, () -> order(BringOrder.TOGGLE, 0), help);
    }

    private void drawJob(GuiGraphics g, BubieEntity bubie, int x, int y) {
        int w = PANEL_W - 8;
        dummyRows.clear();
        JobType job = bubie.getJob();
        if (editing == job) {
            drawOrders(g, bubie, x, y, w);
            return;
        }
        editing = null;
        // the Dummy's log needs the room, so it gets no 3D stage
        int stageH = job == JobType.DUMMY ? 0 : Orders.supported(job) ? 39 : STAGE_H;
        int nameY = y + (stageH > 0 ? stageH + 3 : 0);
        int gridY = nameY + 13;
        List<JobType> jobs = pickable();
        int cw = (w - (COLS - 1)) / COLS;
        JobType shown = job;
        for (int i = 0; i < jobs.size(); i++) {
            if (hover(x + (i % COLS) * (cw + 1), gridY + (i / COLS) * (CELL_H + 1), cw, CELL_H)) shown = jobs.get(i);
        }
        if (stageH > 0) drawStage(g, bubie, shown, x, y, w, stageH);
        Component name = Component.translatable(shown.key());
        g.drawString(font, name, x + (w - font.width(name)) / 2, nameY + 2, shown == job ? theme().accentLight() : theme().accent(), false);
        for (int i = 0; i < jobs.size(); i++) {
            JobType j = jobs.get(i);
            int cx = x + (i % COLS) * (cw + 1), cy = gridY + (i / COLS) * (CELL_H + 1);
            BubieUi.button(g, theme(), font, cx, cy, cw, CELL_H, Component.empty(), j == job, hover(cx, cy, cw, CELL_H));
            g.renderItem(JobIcons.of(j), cx + (cw - 16) / 2, cy + (CELL_H - 16) / 2);
            Component tip = Component.translatable(j.key()).append("\n").append(Component.translatable(j.descriptionKey()));
            hits.add(new Hit(cx, cy, cw, CELL_H, () -> send(BubieCommandPayload.SET_JOB, j.ordinal()), tip));
        }
        y = gridY + ((jobs.size() + COLS - 1) / COLS) * (CELL_H + 1) + 3;
        if (job == JobType.DUMMY) {
            drawDummyLog(g, bubie, x, y, w);
            return;
        }
        if (job == JobType.DIGGER) {
            DigFilter[] filters = DigFilter.values();
            int cols = 2;
            for (DigFilter f : filters) if (font.width(Component.translatable(f.key())) > (w - 2) / 2 - 12) cols = 1;
            int cellW = cols == 2 ? (w - 2) / 2 : w;
            for (int i = 0; i < filters.length; i++) {
                DigFilter f = filters[i];
                boolean on = (bubie.getDigFilter() & f.bit()) != 0;
                check(g, x + (i % cols) * (cellW + 2), y + (i / cols) * 13, cellW, 12, Component.translatable(f.key()), on,
                        () -> send(BubieCommandPayload.TOGGLE_FILTER, f.ordinal()), Component.translatable(job.descriptionKey()));
            }
            y += (filters.length + cols - 1) / cols * 13 + 2;
        } else if (job == JobType.MINER) {
            for (MineMode m : MineMode.values()) {
                button(g, x, y, w, 13, Component.translatable(m.key()), bubie.getMineMode() == m,
                        () -> send(BubieCommandPayload.SET_MINE_MODE, m.ordinal()));
                y += 15;
            }
        } else if (job == JobType.COURIER) {
            // Preserve the original mode order.
            CourierMode[] modes = CourierMode.values();
            int cols = 2;
            for (CourierMode m : modes) if (font.width(Component.translatable(m.key())) > (w - 2) / 2 - 4) cols = 1;
            int cellW = cols == 2 ? (w - 2) / 2 : w;
            for (int i = 0; i < modes.length; i++) {
                CourierMode m = modes[i];
                fittedButton(g, x + (i % cols) * (cellW + 2), y + (i / cols) * 15, cellW, 13, Component.translatable(m.key()),
                        bubie.getCourierMode() == m, () -> send(BubieCommandPayload.SET_COURIER_MODE, m.ordinal()),
                        Component.translatable(m.tipKey()));
            }
            y += (modes.length + cols - 1) / cols * 15;
        }
        if (Orders.supported(job) && bubie.isOwnedBy(minecraft.player)) {
            fittedButton(g, x, y, w, 13, orderLabel(bubie.orders().bring.supported() ? "bringMenu" : bubie.orders().delivery() ? "route" : "filters"), false,
                    () -> editing = job, orderLabel("help"));
            y += 15;
        }
        // what the picked job does, when there is room left under its options
        helpIfFits(g, Component.translatable(job.descriptionKey()), x, y + 2);
    }

    /** Rows of the Dummy's log the mouse is over, with their tooltips (filled while drawing). */
    private final java.util.List<DummyRow> dummyRows = new java.util.ArrayList<>();

    private record DummyRow(int x, int y, int w, int h, java.util.List<Component> tip) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    /**
     * The Dummy's log: the current streak (hits, total, damage per second, biggest hit), then every hit, newest first
     * (damage, who, with what), and a button to start over. Hovering a hit shows all of it.
     */
    private void drawDummyLog(GuiGraphics g, BubieEntity bubie, int x, int y, int w) {

        java.util.List<DamageLog.Hit> hits = DummyLogPayload.hitsOf(bubie.getId());
        long now = bubie.level().getGameTime();
        DamageLog.Streak streak = DamageLog.streak(hits, now);
        int bottom = PANEL_Y + PANEL_H - 4;
        int clearY = bottom - 13;

        label(g, Component.translatable("bubie.ui.dummy.streak"), x, y);
        y += 10;
        g.drawString(font, Component.translatable("bubie.ui.dummy.total", DamageLog.format(streak.total()), streak.hits()),
                x, y, theme().accent(), false);
        y += 10;
        g.drawString(font, Component.translatable("bubie.ui.dummy.dps", DamageLog.format(streak.dps()),
                DamageLog.format(streak.biggest())), x, y, theme().accentLight(), false);
        y += 13;

        label(g, Component.translatable("bubie.ui.dummy.log"), x, y);
        y += 10;
        if (hits.isEmpty()) {
            paragraph(g, Component.translatable("bubie.ui.dummy.empty"), x, y, theme().dim());
        }
        for (DamageLog.Hit hit : hits) {
            if (y + 10 > clearY - 2) break;
            String amount = DamageLog.format(hit.amount());
            int aw = font.width(amount);
            g.drawString(font, amount, x, y, hit.amount() > 0 ? theme().accent() : theme().dim(), false);
            String who = hit.attacker().isEmpty() ? Component.translatable("bubie.ui.dummy.world").getString() : hit.attacker();
            String line = hit.weapon().isEmpty() ? who : who + " · " + hit.weapon();
            int room = w - aw - 4;
            if (font.width(line) > room) line = font.plainSubstrByWidth(line, room - font.width("…")) + "…";
            g.drawString(font, line, x + aw + 4, y, theme().accentLight(), false);
            long ago = Math.max(0, (now - hit.time()) / 20);
            dummyRows.add(new DummyRow(x, y - 1, w, 10, java.util.List.of(
                    Component.translatable("bubie.ui.dummy.tip.amount", amount, DamageLog.format(hit.raw())),
                    Component.literal(who),
                    Component.literal(hit.weapon().isEmpty() ? "—" : hit.weapon()),
                    Component.translatable("bubie.ui.dummy.tip.type", hit.type()),
                    Component.translatable("bubie.ui.dummy.tip.ago", ago))));
            y += 10;
        }
        button(g, x, clearY, w, 13, Component.translatable("bubie.ui.dummy.clear"), false,
                () -> send(BubieCommandPayload.CLEAR_DUMMY_LOG, 0), tip("dummy_clear"));
    }

    private static Component pos(BlockPos pos) {
        return Component.literal(pos.getX() + " " + pos.getY() + " " + pos.getZ());
    }

    private void drawArea(GuiGraphics g, BubieEntity bubie, int x, int y) {
        int w = PANEL_W - 8;
        WorkArea marked = bubie.getMarkedArea();
        WorkArea work = bubie.getWorkArea();
        label(g, Component.translatable("bubie.ui.area"), x, y);
        y += 10;
        if (marked != null) {
            g.drawString(font, marked.describe(), x, y, theme().accent(), false);
            y += 10;
            g.drawString(font, Component.translatable("bubie.ui.area_max", maxAreaSide()), x, y, theme().dim(), false);
            y += 14;
        } else if (bubie.getWorkCenter() != null) {
            // no marked area: it works around its chest or station, as far as the radius
            int r = bubie.getWorkRadius();
            g.drawString(font, Component.translatable(bubie.getChest() != null ? "bubie.ui.around_chest" : "bubie.ui.around_home"),
                    x, y, theme().accent(), false);
            y += 11;
            // changing it shows the new area in the world right away
            Component radiusTip = tip("radius", Math.max(2, Math.min(60, (maxAreaSide() - 1) / 2)));
            button(g, x, y, 13, 13, Component.literal("-"), false, () -> {
                send(BubieCommandPayload.SET_RADIUS, r - 1);
                preview(bubie);
            }, radiusTip);
            button(g, x + w - 13, y, 13, 13, Component.literal("+"), false, () -> {
                send(BubieCommandPayload.SET_RADIUS, r + 1);
                preview(bubie);
            }, radiusTip);
            tipArea(x + 14, y, w - 28, 13, radiusTip);
            Component radius = Component.translatable("bubie.ui.radius", r);
            g.drawString(font, radius, x + (w - font.width(radius)) / 2, y + 3, theme().accentLight(), false);
            y += 16;
            if (bubie.getJob() == JobType.QUARRY || bubie.getJob() == JobType.DIGGER) {
                y = paragraph(g, Component.translatable("bubie.ui.pit_in_front"), x, y, theme().dim());
                y += 2;
            }
        } else {
            g.drawString(font, Component.translatable("bubie.ui.none"), x, y, theme().accentDark(), false);
            y += 24;
        }
        label(g, Component.translatable("bubie.ui.chest"), x, y);
        y += 10;
        BlockPos chest = bubie.getChest();
        g.drawString(font, chest == null ? Component.translatable("bubie.ui.chest_none") : pos(chest), x, y,
                chest == null ? theme().accentDark() : theme().accent(), false);
        y += 14;
        label(g, Component.translatable("bubie.ui.home"), x, y);
        y += 10;
        BlockPos home = bubie.getHome();
        g.drawString(font, home == null ? Component.translatable("bubie.ui.none") : pos(home), x, y,
                home == null ? theme().accentDark() : theme().accent(), false);
        y += 16;
        boolean view = BubieClientConfig.WORLD_VIEW.get();
        button(g, x, y, w, 13, Component.translatable("bubie.ui.show"), false, () -> showInWorld(bubie), tip(view ? "show_3d" : "show"));
        y += 15;
        if (marked != null) {
            button(g, x, y, w, 13, Component.translatable("bubie.ui.clear_area"), false, () -> send(BubieCommandPayload.CLEAR_AREA, 0), tip("clear_area"));
            y += 15;
        }
        if (chest != null) {
            button(g, x, y, w, 13, Component.translatable("bubie.ui.clear_chest"), false, () -> send(BubieCommandPayload.CLEAR_CHEST, 0), tip("clear_chest"));
            y += 15;
        }
        if (home != null) {
            button(g, x, y, w, 13, Component.translatable("bubie.ui.clear_home"), false, () -> send(BubieCommandPayload.CLEAR_HOME, 0), tip("clear_home"));
            y += 15;
        }
        y += 4;
        // the how-to, when it fits under the buttons (with an area, a chest and a home set, the player knows it already)
        helpIfFits(g, Component.translatable("bubie.ui.area_help"), x, y);
    }

    private void drawStatus(GuiGraphics g, BubieEntity bubie, int x, int y) {
        int w = PANEL_W - 8;
        // the face, big
        int fw = LookTextures.SCREEN_W * 2, fh = LookTextures.SCREEN_H * 2;
        BubieUi.face(g, bubie.getLook(), bubie.getFace(), x + (w - fw) / 2, y + 2, 2);
        y += fh + 8;
        button(g, x, y, w, 13, Component.translatable("bubie.ui.edit_look"), false, () -> minecraft.setScreen(new LookScreen(this, bubie)));
        y += 17;

        // Follow / Stay / Work always in one stable row; Work is dimmed with a hint until a job is picked.
        boolean hasJob = bubie.getJob().works();
        Mode[] modes = Mode.values();
        // one row, each button as wide as its word needs; in a language where the words do not fit, one under the other
        int[] widths = new int[modes.length];
        int words = 0;
        for (int i = 0; i < modes.length; i++) words += widths[i] = font.width(Component.translatable(modes[i].key())) + 5;
        int spare = w - (modes.length - 1) - words;
        int bx = x;
        for (int i = 0; i < modes.length; i++) {
            Mode mode = modes[i];
            int mw = spare < 0 ? w : i == modes.length - 1 ? x + w - bx : widths[i] + spare / modes.length;
            int at = spare < 0 ? x : bx;
            bx += mw + 1;
            if (mode == Mode.WORK && !hasJob) {
                // not a button yet: flat and dim, with the reason on hover
                g.fill(at, y, at + mw, y + 13, theme().screenDeep());
                BubieUi.centered(g, font, Component.translatable(mode.key()), at, y, mw, 13, theme().dim());
                tipArea(at, y, mw, 13, Component.translatable("bubie.ui.no_job"));
            } else {
                fittedButton(g, at, y, mw, 13, Component.translatable(mode.key()),
                        bubie.getMode() == mode, () -> send(BubieCommandPayload.SET_MODE, mode.ordinal()),
                        mode == Mode.FOLLOW && (bubie.getJob() == JobType.GUARD || bubie.getJob() == JobType.COLLECTOR)
                                ? Component.translatable(bubie.getJob().descriptionKey())
                                : tip("mode." + mode.name().toLowerCase()));
            }
            if (spare < 0 && i < modes.length - 1) y += 14;
        }
        y += 17;
        if (!hasJob) y = paragraph(g, Component.translatable("bubie.ui.no_job"), x, y, theme().dim()) + 4;

        // deliver what it carries to its Station, without leaving the home tab
        if (bubie.getMode() != Mode.WORK && bubie.getHome() != null) {
            button(g, x, y, w, 13, Component.translatable("bubie.ui.deliver_home"), false,
                    () -> send(BubieCommandPayload.DELIVER_HOME, 0), tip("deliver_home"));
            y += 15;
        }

        Status status = bubie.getStatus();
        // with nothing to do, say what its job is looking for and where, instead of the plain "nothing to do"
        Component text = status == Status.NOTHING_TO_DO ? idleReason(bubie) : bubie.statusText();
        int top = y;
        boolean building = bubie.getJob() == JobType.BUILDER && bubie.getBuildTotal() > 0;
        // the vitals under it always stay on the panel: a long text gives way, and is whole in the tooltip
        int bottom = PANEL_Y + PANEL_H - 34 - (building ? 23 : 0);
        y = paragraph(g, text, x, y, status.problem ? BubieUi.RED : theme().accentLight(), bottom);
        if (status.problem) {
            Component cargo = cargo();
            if (cargo != null && y + 10 <= bottom) {
                g.drawString(font, BubieUi.fit(font, cargo.getString(), w), x, y, theme().accent(), false);
                y += 10;
            }
            y = paragraph(g, Component.translatable(status.helpKey()), x, y, theme().dim(), bottom);
            tipArea(x, top, w, y - top, StopReason.full(status, text, cargo));
        }
        if (building) {
            int total = bubie.getBuildTotal(), placed = total - bubie.getBuildLeft();
            y += 6;
            label(g, Component.translatable("bubie.ui.build", placed, total), x, y);
            y += 10;
            BubieUi.bar(g, theme(), x + 1, y, w - 2, 5, placed / (float) total, theme().accent());
            y += 7;
        }
        y += 6;

        // vitals: health here, and how long the battery still lasts (the bar itself is always on the right panel)
        label(g, Component.translatable("bubie.ui.health"), x, y);
        y += 10;
        BubieUi.bar(g, theme(), x + 1, y, w - 2, 5, bubie.getHealth() / bubie.getMaxHealth(), BubieUi.GREEN);
        y += 8;
        g.drawString(font, bubie.getEnergy() / 20 / 60 + " min", x, y, theme().accent(), false);
        Component firmware = Component.translatable(bubie.getPersonality().key());
        int fwW = font.width(firmware);
        g.drawString(font, firmware, x + w - fwW, y, theme().dim(), false);
        tipArea(x + w - fwW - 1, y - 1, fwW + 2, 10, Component.translatable(bubie.getPersonality().descKey()));
        y += 13;

        // the chips, when the list still fits inside the panel
        if (y + 18 > PANEL_Y + PANEL_H - 4) return;
        label(g, Component.translatable("bubie.ui.chips"), x, y);
        y += 10;
        boolean any = false;
        for (ChipType chip : ChipType.values()) {
            int n = chips(chip);
            if (n == 0) continue;
            any = true;
            Component name = Component.translatable("item.bubie." + chip.id()).append(n > 1 ? " ×" + n : "");
            g.drawString(font, name, x, y, theme().accent(), false);
            tipArea(x, y - 1, font.width(name), 10, Component.translatable("item.bubie." + chip.id() + ".desc"));
            y += 10;
        }
        if (!any) g.drawString(font, Component.translatable("bubie.ui.none"), x, y, theme().accentDark(), false);
    }

    /** Why a Bubie with nothing to do is waiting: what its job looks for, and where. */
    private static Component idleReason(BubieEntity bubie) {
        Component where;
        if (bubie.getMarkedArea() != null) where = Component.translatable("bubie.status.where.area");
        else if (bubie.getChest() != null) where = Component.translatable("bubie.status.where.chest", bubie.getWorkRadius());
        else where = Component.translatable("bubie.status.where.home", bubie.getWorkRadius());
        return Component.translatable("bubie.status.nothing_to_do." + bubie.getJob().name().toLowerCase(), where);
    }

    private void drawDj(GuiGraphics g, BubieEntity bubie, int x, int y) {
        int w = PANEL_W - 8;
        Dj.Track track = bubie.getDjTrack();
        label(g, Component.translatable("bubie.ui.dj.now"), x, y);
        y += 10;
        // one line, so the disc slot below stays put
        if (track.isNone()) {
            g.drawString(font, Component.translatable("bubie.ui.dj.stopped"), x, y, theme().accentDark(), false);
        } else {
            String title = "♪ " + track.title();
            if (font.width(title) > w) title = font.plainSubstrByWidth(title, w - font.width("…")) + "…";
            g.drawString(font, title, x, y, theme().accentLight(), false);
        }
        y += 14;
        button(g, x, y, w, 13, Component.literal(track.isNone() ? "▶" : "■"), !track.isNone(),
                () -> send(BubieCommandPayload.DJ_TOGGLE, 0), tip(track.isNone() ? "dj.play" : "dj.stop"));
        y += 19;
        int volume = bubie.getDjVolume();
        label(g, Component.translatable("bubie.ui.dj.volume", volume), x, y);
        y += 10;
        button(g, x, y, 13, 11, Component.literal("-"), false, () -> send(BubieCommandPayload.DJ_VOLUME, Math.max(0, volume - 10)));
        button(g, x + w - 13, y, 13, 11, Component.literal("+"), false, () -> send(BubieCommandPayload.DJ_VOLUME, Math.min(100, volume + 10)));
        BubieUi.bar(g, theme(), x + 16, y + 3, w - 32, 5, volume / 100F, theme().accent());
        // the disc slot itself is a menu slot at DISC_X, DISC_Y (its frame is drawn in renderBg)
        y = BubieMenu.DISC_Y;
        g.drawString(font, Component.translatable("bubie.ui.dj.disc"), BubieMenu.DISC_X + 22, y + 5, theme().dim(), false);
        y += 22;
        helpIfFits(g, Component.translatable("bubie.ui.dj.help"), x, y);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (editing != null && tab == Tab.JOB && !renaming()) {
            if (hoveredSlot != null && hoveredSlot.hasItem() && button == 0 && menu.getCarried().isEmpty() && !hasShiftDown() && acceptsGhost()) {
                order(Orders.SAMPLE, hoveredSlot.index);
                playClick();
                return true;
            }
            int sx = (int) mx - leftPos - PANEL_X - 4, sy = (int) my - topPos - SAMPLE_Y;
            if (button == 1 && sx >= 0 && sx < 100 && sy >= 0 && sy < 19) {
                order(Orders.CLEAR, sx / 20);
                playClick();
                return true;
            }
        }
        // a click anywhere but on the name being typed keeps that name
        if (renaming() && !nameBox.isMouseOver(mx, my)) endRename(true);
        if (button == 0) {
            double rx = mx - leftPos, ry = my - topPos;
            for (Hit hit : List.copyOf(hits)) {
                if (hit.action() != null && hit.contains(rx, ry)) {
                    hit.action().run();
                    playClick();
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void playClick() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
