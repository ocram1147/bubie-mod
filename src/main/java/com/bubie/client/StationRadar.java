package com.bubie.client;

import com.bubie.entity.Status;
import com.bubie.network.StationBubiesPayload.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/** North-up client map. Only samples terrain already present on this client. */
final class StationRadar {
    private static final int W = 180, H = 156, CELL = 4;
    private final int[] terrain = new int[W * H / (CELL * CELL)];
    private final List<Marker> markers = new ArrayList<>();
    private int range = 64, refreshed = -100, centerX, centerZ;
    private record Marker(Entry entry, int x, int y, BlockPos pos, boolean tracked, boolean outside) {}

    int range() { return range; }

    void zoom(double direction) {
        if (direction == 0) return;
        range = Mth.clamp(direction > 0 ? range / 2 : range * 2, 16, 1024);
        refreshed = -100;
    }

    private void refresh(Level level, BlockPos player, int ticks) {
        centerX = player.getX();
        centerZ = player.getZ();
        refreshed = ticks;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int i = 0;
        for (int z = 0; z < H; z += CELL) {
            for (int x = 0; x < W; x += CELL) {
                int wx = centerX + (x + CELL / 2 - W / 2) * range / 68;
                int wz = centerZ + (z + CELL / 2 - H / 2) * range / 68;
                int color = 0x15222A;
                if (level.hasChunk(wx >> 4, wz >> 4)) {
                    int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz) - 1;
                    at.set(wx, y, wz);
                    int rgb = level.getBlockState(at).getMapColor(level, at).col;
                    if (rgb != 0) color = ((rgb & 0xFEFEFE) >> 1) + ((rgb & 0xFCFCFC) >> 2);
                }
                terrain[i++] = 0xFF000000 | color;
            }
        }
    }

    void draw(GuiGraphics g, Font font, int left, int top, List<Entry> list, int ticks, int mx, int my) {
        markers.clear();
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        BlockPos player = mc.player.blockPosition();
        if (ticks - refreshed >= 20 || Math.abs(player.getX() - centerX) > range / 10
                || Math.abs(player.getZ() - centerZ) > range / 10) refresh(mc.level, player, ticks);
        int cx = left + W / 2, cy = top + H / 2;
        g.drawManaged(() -> {
            int i = 0;
            for (int z = 0; z < H; z += CELL) {
                for (int x = 0; x < W; x += CELL) {
                    g.fill(left + x, top + z, left + x + CELL, top + z + CELL, terrain[i++]);
                }
            }
            g.hLine(left, left + W - 1, cy, 0x60FFFFFF);
            g.vLine(cx, top, top + H - 1, 0x60FFFFFF);
            for (int radius = 34; radius <= 68; radius += 34) {
                for (int angle = 0; angle < 360; angle += 4) {
                    double a = Math.toRadians(angle);
                    int x = cx + (int)Math.round(Math.cos(a) * radius);
                    int y = cy + (int)Math.round(Math.sin(a) * radius);
                    g.fill(x, y, x + 1, y + 1, 0x9FFFFFFF);
                }
            }
        });
        g.drawCenteredString(font, "N", cx, top + 2, 0xFFFFFF);
        int px = cx + (player.getX() - centerX) * 68 / range;
        int py = cy + (player.getZ() - centerZ) * 68 / range;
        g.fill(px - 3, py - 3, px + 4, py + 4, 0xFF141414);
        g.fill(px - 2, py - 2, px + 3, py + 3, 0xFFFFFFFF);
        for (Entry e : list) {
            if (e.elsewhere()) continue;
            var live = BubieCam.find(e);
            BlockPos pos = live == null ? e.blockPos() : live.blockPosition();
            double dx = (pos.getX() - centerX) * 68.0 / range;
            double dz = (pos.getZ() - centerZ) * 68.0 / range;
            double divisor = Math.max(1, Math.hypot(dx, dz) / 68);
            int x = cx + (int)Math.round(dx / divisor), y = cy + (int)Math.round(dz / divisor);
            // Spread co-located robots out to the nearest available slot.
            int bx = x, by = y, best = Integer.MAX_VALUE;
            for (int sy = top + 9; sy <= top + H - 9; sy += 17) {
                for (int sx = left + 10; sx <= left + W - 10; sx += 20) {
                    int d = (sx - x) * (sx - x) + (sy - y) * (sy - y);
                    if (d >= best || Math.abs(sx - px) < 13 && Math.abs(sy - py) < 12) continue;
                    if (hit(sx, sy) != null) continue;
                    bx = sx;
                    by = sy;
                    best = d;
                }
            }
            markers.add(new Marker(e, bx, by, pos, live != null, divisor > 1));
            int steps = Math.max(Math.abs(bx - x), Math.abs(by - y));
            for (int n = 0; n < steps; n++) {
                int lx = x + (bx - x) * n / steps, ly = y + (by - y) * n / steps;
                g.fill(lx, ly, lx + 1, ly + 1, 0xB0FFFFFF);
            }
            g.fill(x - 1, y - 1, x + 2, y + 2, 0xFFFFD540);
        }
        if (markers.isEmpty()) g.drawCenteredString(font, Component.translatable("bubie.gps.empty"), cx, cy + 12, 0xFFFFFF);
        Marker hovered = null;
        for (Marker m : markers) {
            Entry e = m.entry;
            if (Math.abs(mx - m.x) <= 9 && Math.abs(my - m.y) <= 8) {
                hovered = m;
                g.fill(m.x - 10, m.y - 8, m.x + 10, m.y + 9, 0xFFFFFF55);
            }
            BubieUi.portrait(g, e.look(), e.face(), m.x - 9, m.y - 7);
            if (m.outside) g.drawString(font, "+", m.x + 5, m.y - 7, 0xFFCC55);
        }
        if (hovered != null) {
            var e = hovered.entry;
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(e.name() + "  " + Math.round(Math.sqrt(player.distSqr(hovered.pos))) + " m"));
            lines.add(Component.translatable(Status.byId(e.status()).key()).append("  " + e.energy() + "%"));
            if (!hovered.tracked) lines.add(Component.translatable("bubie.gps.last"));
            lines.add(Component.literal(hovered.pos.toShortString()));
            lines.add(Component.translatable("bubie.remote.shortcut"));
            g.renderComponentTooltip(font, lines, mx, my);
        }
    }

    Entry hit(double x, double y) {
        for (Marker m : markers) {
            if (Math.abs(x - m.x) <= 9 && Math.abs(y - m.y) <= 8) return m.entry;
        }
        return null;
    }
}
