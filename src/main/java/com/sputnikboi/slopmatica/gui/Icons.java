package com.sputnikboi.slopmatica.gui;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Item stacks for menu icons. In 26.3 an item's components are only bound once a world has loaded,
 * and {@code new ItemStack} throws before that, so every menu that can open from the title screen
 * must make its icons through here (they are simply blank until then).
 */
public final class Icons {
    private Icons() {
    }

    public static boolean ready(Item item) {
        return item.builtInRegistryHolder().areComponentsBound();
    }

    /** The item as an icon, or {@link ItemStack#EMPTY} while no world has loaded yet. */
    public static ItemStack of(Item item) {
        if (!ready(item)) {
            return ItemStack.EMPTY;
        }
        try {
            return new ItemStack(item);
        } catch (RuntimeException e) {
            return ItemStack.EMPTY;
        }
    }
}
