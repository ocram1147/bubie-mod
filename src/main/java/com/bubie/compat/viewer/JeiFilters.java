package com.bubie.compat.viewer;

import com.bubie.Bubie;
import com.bubie.client.BubieScreen;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.List;

@JeiPlugin
public final class JeiFilters implements IModPlugin, IGhostIngredientHandler<BubieScreen> {
    @Override public ResourceLocation getPluginUid() { return Bubie.id("filters"); }
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGhostIngredientHandler(BubieScreen.class, this);
    }

    @Override public <I> List<Target<I>> getTargetsTyped(BubieScreen screen, ITypedIngredient<I> ingredient, boolean start) {
        var stack = ingredient.getItemStack();
        if (stack.isEmpty() || !screen.acceptsGhost()) return List.of();
        List<Target<I>> targets = new ArrayList<>(5);
        for (int i = 0; i < 5; i++) {
            int slot = i;
            targets.add(new Target<>() {
                @Override public Rect2i getArea() { return screen.ghostArea(slot); }
                @Override public void accept(I value) { screen.dropGhost(slot, stack.get()); }
            });
        }
        return targets;
    }
    @Override public void onComplete() {}
}
