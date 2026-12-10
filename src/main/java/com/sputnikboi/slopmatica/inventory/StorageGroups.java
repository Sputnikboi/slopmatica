package com.sputnikboi.slopmatica.inventory;

import com.sputnikboi.slopmatica.config.SlopmaticaConfig;
import com.sputnikboi.slopmatica.config.SlopmaticaConfig.StorageGrouping;
import com.sputnikboi.slopmatica.inventory.StorageScan.Box;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The storage scan's items added up and split into groups (by use, material or colour, as set). */
public final class StorageGroups {
    private StorageGroups() {
    }

    /** One item across every scanned box. */
    public record Total(String id, Item item, int count, int stacks, List<Box> boxes) {
    }

    public record Group(Component name, int order, List<Total> items) {
        public int stacks() {
            return items.stream().mapToInt(Total::stacks).sum();
        }

        public long boxes() {
            return items.stream().flatMap(t -> t.boxes().stream()).distinct().count();
        }
    }

    /** Every item across the boxes, with how many stacks it takes and which boxes hold it. */
    public static List<Total> totals(List<Box> boxes) {
        List<Total> totals = new ArrayList<>();
        StorageScan.totals(boxes).forEach((id, count) -> {
            Identifier key = Identifier.tryParse(id);
            Item item = key == null ? null : BuiltInRegistries.ITEM.getOptional(key).orElse(null);
            if (item != null) {
                int max = Math.max(1, new ItemStack(item).getMaxStackSize());
                totals.add(new Total(id, item, count, (count + max - 1) / max, StorageScan.holding(boxes, id)));
            }
        });
        return totals;
    }

    public static List<Group> groups(Minecraft minecraft, List<Total> totals) {
        StorageGrouping by = SlopmaticaConfig.get().storageGrouping;
        Map<Object, Group> out = new LinkedHashMap<>();
        Map<Item, CreativeModeTab> tabs = by == StorageGrouping.USE ? tabs(minecraft) : Map.of();
        List<CreativeModeTab> tabOrder = new ArrayList<>(new LinkedHashMap<>(tabs).values().stream().distinct().toList());
        for (Total t : totals) {
            Object key;
            Component name;
            int order;
            switch (by) {
                case COLOR -> {
                    ColorKey.Name c = ColorKey.name(ItemColors.of(minecraft, t.item()));
                    key = c;
                    name = Component.translatable("slopmatica.storage.color." + c.name().toLowerCase(Locale.ROOT));
                    order = c.ordinal();
                }
                case MATERIAL -> {
                    Materials.Group m = Materials.of(Identifier.parse(t.id()).getPath());
                    key = m;
                    name = Component.translatable("slopmatica.storage.material." + m.name().toLowerCase(Locale.ROOT));
                    order = m.ordinal();
                }
                default -> {
                    CreativeModeTab tab = tabs.get(t.item());
                    key = tab == null ? "other" : tab;
                    name = tab == null ? Component.translatable("slopmatica.storage.material.other") : tab.getDisplayName();
                    order = tab == null ? Integer.MAX_VALUE : tabOrder.indexOf(tab);
                }
            }
            out.computeIfAbsent(key, k -> new Group(name, order, new ArrayList<>())).items().add(t);
        }
        Comparator<Total> within = by == StorageGrouping.COLOR
            ? Comparator.comparingLong((Total t) -> ColorKey.key(ItemColors.of(minecraft, t.item()))).thenComparingInt(t -> BuiltInRegistries.ITEM.getId(t.item()))
            : Comparator.comparingInt((Total t) -> BuiltInRegistries.ITEM.getId(t.item()));
        out.values().forEach(g -> g.items().sort(within));
        return out.values().stream().sorted(Comparator.comparingInt(Group::order)).toList();
    }

    /** Which creative tab each item belongs to. */
    private static Map<Item, CreativeModeTab> tabs(Minecraft minecraft) {
        Map<Item, CreativeModeTab> out = new HashMap<>();
        if (minecraft.player == null || minecraft.level == null) {
            return out;
        }
        CreativeModeTabs.tryRebuildTabContents(minecraft.player.connection.enabledFeatures(), false, minecraft.level.registryAccess());
        // The creative menu's own order: an item's first tab is its home (white wool is Colored Blocks,
        // though the Redstone tab lists it too for sculk sensors).
        List<CreativeModeTab> order = new ArrayList<>();
        for (CreativeModeTab tab : CreativeModeTabs.tabs()) {
            if (tab.getType() == CreativeModeTab.Type.CATEGORY) {
                order.add(tab);
            }
        }
        for (CreativeModeTab tab : order) {
            for (ItemStack s : tab.getDisplayItems()) {
                out.putIfAbsent(s.getItem(), tab);
            }
        }
        // Keep the tab order for sorting groups.
        Map<Item, CreativeModeTab> ordered = new LinkedHashMap<>();
        for (CreativeModeTab tab : order) {
            out.forEach((item, t) -> {
                if (t == tab) {
                    ordered.put(item, t);
                }
            });
        }
        return ordered;
    }

}
