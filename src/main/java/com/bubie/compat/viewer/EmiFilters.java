package com.bubie.compat.viewer;

import com.bubie.client.BubieScreen;
import dev.emi.emi.api.*;
import dev.emi.emi.api.stack.EmiIngredient;
import net.minecraft.client.gui.GuiGraphics;

@EmiEntrypoint
public final class EmiFilters implements EmiPlugin, EmiDragDropHandler<BubieScreen> {
    @Override public void register(EmiRegistry registry) {
        registry.addDragDropHandler(BubieScreen.class, this);
    }

    @Override public boolean dropStack(BubieScreen screen, EmiIngredient ingredient, int x, int y) {
        if (!screen.acceptsGhost() || ingredient.getEmiStacks().size() != 1) return false;
        for (int i = 0; i < 5; i++) {
            if (screen.ghostArea(i).contains(x, y)) return screen.dropGhost(i, ingredient.getEmiStacks().getFirst().getItemStack());
        }
        return false;
    }

    @Override public void render(BubieScreen screen, EmiIngredient ingredient, GuiGraphics g, int x, int y, float partial) {
        if (!screen.acceptsGhost() || ingredient.getEmiStacks().size() != 1 || ingredient.getEmiStacks().getFirst().getItemStack().isEmpty()) return;
        for (int i = 0; i < 5; i++) {
            var r = screen.ghostArea(i);
            g.fill(r.getX(), r.getY(), r.getX() + r.getWidth(), r.getY() + r.getHeight(),
                    r.contains(x, y) ? 0x888FD18A : 0x33FFFFFF);
        }
    }
}
