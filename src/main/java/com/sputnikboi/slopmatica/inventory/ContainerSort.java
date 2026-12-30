package com.sputnikboi.slopmatica.inventory;

import com.sputnikboi.slopmatica.SlopmaticaKeys;
import com.sputnikboi.slopmatica.mixin.AbstractContainerScreenAccessor;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Sorts a container (or your inventory) from its screen: the sort key, middle click by default, sorts
 * whatever the mouse is over: a chest, barrel, shulker box, ender chest, hopper or dispenser, or (with
 * {@code sortInventory} on, off by default) your own 27 inventory slots (the hotbar stays as it is). Off a slot, it sorts the container. Done with ordinary
 * slot clicks ({@link SortPlan}), so it works on any server.
 *
 * <p>In a container marked to sort, the key on an item shows where it goes instead ({@link StorageHighlight#sendHome}).
 *
 * <p>In creative, middle click on an item still copies it (vanilla); sorting happens on empty slots and
 * off the slots there.
 */
public final class ContainerSort {
    private ContainerSort() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container) || screen instanceof CreativeModeInventoryScreen) {
                return;
            }
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) ->
                !(SlopmaticaKeys.SORT_CONTAINER.matchesMouse(event) && sort(mc, container)));
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) ->
                !(SlopmaticaKeys.SORT_CONTAINER.matches(event) && sort(mc, container)));
        });
    }

    /** Sorts what the mouse is over; false (leave the click to the game) when there's nothing to sort here. */
    static boolean sort(Minecraft mc, AbstractContainerScreen<?> screen) {
        if (mc.player == null || mc.gameMode == null) {
            return false;
        }
        AbstractContainerMenu menu = screen.getMenu();
        if (!menu.getCarried().isEmpty()) {
            return false; // Holding something: the clicks would drop it somewhere.
        }
        //#if MC >= 26.4
        //$ var hoveredWidget = ((AbstractContainerScreenAccessor) screen).slopmatica$hoveredSlotWidget();
        //$ Slot hovered = hoveredWidget == null ? null : hoveredWidget.slot();
        //#else
        Slot hovered = ((AbstractContainerScreenAccessor) screen).slopmatica$hoveredSlot();
        //#endif
        String open = StorageScan.INSTANCE.openKey();
        if (hovered != null && hovered.hasItem() && mc.hasShiftDown() && StorageScan.INSTANCE.on()) {
            StorageHighlight.INSTANCE.sendHome(mc, hovered.getItem(), false); // Shift: where does this go, from any container.
            return true;
        }
        if (hovered != null && hovered.hasItem() && StorageScan.INSTANCE.isSorting(open)) {
            StorageHighlight.INSTANCE.sendHome(mc, hovered.getItem()); // A container to sort: where does this go?
            return true;
        }
        if (hovered != null && hovered.hasItem() && !(hovered.container instanceof Inventory) && StorageScan.INSTANCE.isMatching(open)
            && !StorageScan.INSTANCE.belongsIn(mc, open, net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(hovered.getItem().getItem()).toString())) {
            StorageHighlight.INSTANCE.sendHome(mc, hovered.getItem()); // Doesn't belong in this storage container: where does it go?
            return true;
        }
        if (hovered != null && hovered.hasItem() && mc.player.isCreative()) {
            return false; // Creative's middle click copies the item.
        }
        boolean inventory = hovered != null && hovered.container instanceof Inventory;
        if (inventory && !com.sputnikboi.slopmatica.config.SlopmaticaConfig.get().sortInventory) {
            return false; // Sorting your own inventory is opt-in.
        }
        return sortPart(mc, screen, inventory, hovered != null ? hovered.container : null);
    }

    /**
     * Sorts the player's main inventory ({@code inventory}) or the screen's storage slots ({@code target}'s,
     * or all of them for null). Also the dev harness's way in: it has no mouse to hover with.
     */
    public static boolean sortPart(Minecraft mc, AbstractContainerScreen<?> screen, boolean inventory, net.minecraft.world.@Nullable Container target) {
        if (mc.player == null || mc.gameMode == null) {
            return false;
        }
        AbstractContainerMenu menu = screen.getMenu();
        if (!menu.getCarried().isEmpty()) {
            return false;
        }
        List<Slot> region;
        if (inventory) {
            region = playerMain(menu);
        } else {
            if (!storage(menu)) {
                return false; // A furnace, crafting table and the like: their slots have jobs.
            }
            region = new ArrayList<>();
            for (Slot slot : menu.slots) {
                if (!(slot.container instanceof Inventory) && (target == null || slot.container == target)) {
                    region.add(slot);
                }
            }
        }
        // Clicking a stack onto a bundle packs it inside: bundles stay where they are, and the rest sorts around them.
        region.removeIf(slot -> slot.getItem().has(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS));
        if (region.isEmpty()) {
            return false;
        }
        List<SortPlan.@Nullable Stack> stacks = new ArrayList<>(region.size());
        for (Slot slot : region) {
            if (!slot.mayPickup(mc.player) || !slot.isActive()) {
                return false; // A locked slot: leave the whole thing alone.
            }
            ItemStack item = slot.getItem();
            stacks.add(item.isEmpty() ? null : new SortPlan.Stack(new Kind(item), item.getCount(),
                // An overfilled stack (from commands) counts as full, so nothing is moved onto it.
                Math.max(item.getCount(), Math.min(item.getMaxStackSize(), slot.getMaxStackSize(item)))));
        }
        List<Integer> clicks = SortPlan.clicks(stacks, order(mc));
        for (int i : clicks) {
            mc.gameMode.handleContainerInput(menu.containerId, region.get(i).index, 0, ContainerInput.PICKUP, mc.player);
        }
        if (!clicks.isEmpty()) {
            mc.player.sendOverlayMessage(Component.translatable("slopmatica.sort.sorted",
                Component.translatable(inventory ? "slopmatica.sort.inventory" : "slopmatica.sort.container")));
        }
        return true;
    }

    /** Menus that are just storage: every non-player slot holds anything (or any one kind of thing). */
    static boolean storage(AbstractContainerMenu menu) {
        return menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof HopperMenu || menu instanceof DispenserMenu;
    }

    /** The player's 27 main slots in this menu, top-left first (hotbar and armor left alone). */
    private static List<Slot> playerMain(AbstractContainerMenu menu) {
        List<Slot> out = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (slot.container instanceof Inventory && slot.getContainerSlot() >= 9 && slot.getContainerSlot() < 36) {
                out.add(slot);
            }
        }
        out.sort(Comparator.comparingInt(Slot::getContainerSlot));
        return out;
    }

    /** What stacks together: same item, same data. */
    private record Kind(ItemStack stack) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Kind k && ItemStack.isSameItemSameComponents(stack, k.stack);
        }

        @Override
        public int hashCode() {
            return stack.getItem().hashCode();
        }
    }

    private static final Comparator<Object> BY_ID = Comparator.comparingInt((Object o) -> BuiltInRegistries.ITEM.getId(((Kind) o).stack().getItem()));
    private static final Comparator<Object> BY_NAME = Comparator.comparing((Object o) -> ((Kind) o).stack().getHoverName().getString().toLowerCase(java.util.Locale.ROOT));
    private static final Comparator<Object> TIES = BY_ID
        .thenComparing(o -> ((Kind) o).stack().getHoverName().getString())
        .thenComparing(o -> ((Kind) o).stack().getComponentsPatch().toString());

    /**
     * ITEM: the game's own registry order, which keeps families together. NAME: A to Z by shown name.
     * COLOR: along the rainbow, then greys, then items with no colour found.
     */
    private static Comparator<Object> order(Minecraft mc) {
        return switch (com.sputnikboi.slopmatica.config.SlopmaticaConfig.get().sortOrder) {
            case ITEM -> TIES;
            case NAME -> BY_NAME.thenComparing(TIES);
            case COLOR -> Comparator.comparingLong((Object o) -> ColorKey.key(ItemColors.of(mc, ((Kind) o).stack().getItem()))).thenComparing(TIES);
        };
    }
}
