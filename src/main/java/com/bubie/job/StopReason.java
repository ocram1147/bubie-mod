package com.bubie.job;

import com.bubie.entity.Status;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Why a Bubie stopped, in the player's words: the reason, what it still carries, and what to do about it. */
public final class StopReason {
    /** "Carrying 12x Oak Log", or how many items when they are of several kinds. Null with nothing on board. */
    @Nullable
    public static Component cargo(Iterable<ItemStack> storage) {
        ItemStack first = ItemStack.EMPTY;
        int count = 0;
        boolean mixed = false;
        for (ItemStack stack : storage) {
            if (stack.isEmpty()) continue;
            if (first.isEmpty()) first = stack;
            mixed |= !ItemStack.isSameItem(first, stack);
            count += stack.getCount();
        }
        if (count == 0) return null;
        return mixed ? Component.translatable("bubie.stop.cargo.mixed", count)
                : Component.translatable("bubie.stop.cargo", count, first.getHoverName());
    }

    /** The whole story for a tooltip, one line each. */
    public static Component full(Status status, Component text, @Nullable Component cargo) {
        var all = Component.empty().append(text);
        if (cargo != null) all.append("\n").append(cargo);
        return status.problem ? all.append("\n").append(Component.translatable(status.helpKey())) : all;
    }

    private StopReason() {
    }
}
