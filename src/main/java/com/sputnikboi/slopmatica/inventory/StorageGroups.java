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

    /**
     * A group. id: what the suggested grouping calls it (stable, for custom renames: "MATERIAL:WOOD", "tab:minecraft:combat");
     * in a custom grouping, every suggested group merged into it, joined with "|"; "custom:" for groups the player made.
     */
    public record Group(String id, Component name, int order, List<Total> items) {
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
        SlopmaticaConfig c = SlopmaticaConfig.get();
        return c.storageGrouping == StorageGrouping.CUSTOM ? custom(minecraft, totals, c) : groups(minecraft, totals, c.storageGrouping);
    }

    /**
     * The player's own grouping: a suggested one ({@code storageCustomBase}) with groups renamed (renaming two to the same
     * name merges them) and items moved to other or new groups.
     */
    private static List<Group> custom(Minecraft minecraft, List<Total> totals, SlopmaticaConfig c) {
        StorageGrouping base = c.storageCustomBase == StorageGrouping.CUSTOM ? StorageGrouping.TYPE : c.storageCustomBase;
        Map<String, Group> out = new LinkedHashMap<>();
        Map<String, List<String>> ids = new LinkedHashMap<>();
        int order = 0;
        for (Group g : groups(minecraft, totals, base)) {
            String renamed = c.storageCustomNames.get(g.id());
            Component name = renamed != null ? Component.literal(renamed) : g.name();
            for (Total t : g.items()) {
                String moved = c.storageCustomItems.get(t.id());
                Component target = moved != null ? Component.literal(moved) : name;
                String key = target.getString().toLowerCase(Locale.ROOT);
                int o = order++;
                out.computeIfAbsent(key, k -> new Group("", target, o, new ArrayList<>())).items().add(t);
                if (moved == null) {
                    List<String> l = ids.computeIfAbsent(key, k -> new ArrayList<>());
                    if (!l.contains(g.id())) {
                        l.add(g.id());
                    }
                }
            }
        }
        List<Group> result = new ArrayList<>();
        out.forEach((key, g) -> {
            List<String> from = ids.get(key);
            result.add(new Group(from == null ? "custom:" + g.name().getString() : String.join("|", from), g.name(), g.order(), g.items()));
        });
        return result;
    }

    public static List<Group> groups(Minecraft minecraft, List<Total> totals, StorageGrouping by) {
        Map<Object, Group> out = new LinkedHashMap<>();
        Map<Item, CreativeModeTab> tabs = by == StorageGrouping.USE || by == StorageGrouping.TYPE ? tabs(minecraft) : Map.of();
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
                case TYPE -> {
                    Object k = type(Identifier.parse(t.id()).getPath(), tabs.get(t.item()));
                    key = k;
                    if (k instanceof Materials.Group m) {
                        name = Component.translatable("slopmatica.storage.material." + m.name().toLowerCase(Locale.ROOT));
                        order = m.ordinal();
                    } else {
                        TypeGroup tg = (TypeGroup) k;
                        name = Component.translatable("slopmatica.storage.type." + tg.name().toLowerCase(Locale.ROOT));
                        order = 1000 + tg.ordinal();
                    }
                }
                default -> {
                    CreativeModeTab tab = tabs.get(t.item());
                    key = tab == null ? "other" : tab;
                    name = tab == null ? Component.translatable("slopmatica.storage.material.other") : tab.getDisplayName();
                    order = tab == null ? Integer.MAX_VALUE : tabOrder.indexOf(tab);
                }
            }
            String id = key instanceof Enum<?> e ? by + ":" + e.name()
                : key instanceof CreativeModeTab tab ? "tab:" + BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab) : by + ":" + key;
            out.computeIfAbsent(key, k -> new Group(id, name, order, new ArrayList<>())).items().add(t);
        }
        Comparator<Total> within = by == StorageGrouping.COLOR
            ? Comparator.comparingLong((Total t) -> ColorKey.key(ItemColors.of(minecraft, t.item()))).thenComparingInt(t -> BuiltInRegistries.ITEM.getId(t.item()))
            : Comparator.comparingInt((Total t) -> BuiltInRegistries.ITEM.getId(t.item()));
        out.values().forEach(g -> g.items().sort(within));
        return out.values().stream().sorted(Comparator.comparingInt(Group::order)).toList();
    }

    /** Type grouping's own groups (the rest are material groups). */
    public enum TypeGroup {
        FUNCTIONAL, TOOLS, ARMOR, WEAPONS, TRANSPORT, UTILITIES
    }

    /**
     * Type: a mix of use and material. Building, coloured and ingredient items split by material; natural blocks are
     * plants (or their material: ores, dirt, logs); armor, weapons, tools and transport get their own groups wherever
     * they're listed; functional blocks, redstone and food stay together as in the creative menu.
     */
    static Object type(String path, @org.jspecify.annotations.Nullable CreativeModeTab tab) {
        Materials.Kind kind = Materials.kind(path);
        if (kind != null) {
            return switch (kind) {
                case ARMOR -> TypeGroup.ARMOR;
                case WEAPONS -> TypeGroup.WEAPONS;
                case TOOLS -> TypeGroup.TOOLS;
                case TRANSPORT -> TypeGroup.TRANSPORT;
            };
        }
        Materials.Group m = Materials.of(path);
        // Kinds that are clearer on their own than in whatever tab lists them (string is in Redstone for tripwires).
        if (java.util.Set.of(Materials.Group.MUSIC, Materials.Group.SPAWN_EGGS, Materials.Group.ARMOR_TRIMS, Materials.Group.MOB_DROPS,
                Materials.Group.LIGHT, Materials.Group.SCULK, Materials.Group.REDSTONE, Materials.Group.DYES).contains(m)) {
            return m;
        }
        var key = tab == null ? null : BuiltInRegistries.CREATIVE_MODE_TAB.getResourceKey(tab).orElse(null);
        if (key == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            return TypeGroup.FUNCTIONAL;
        }
        if (key == CreativeModeTabs.REDSTONE_BLOCKS) {
            return Materials.Group.REDSTONE;
        }
        if (key == CreativeModeTabs.FOOD_AND_DRINKS) {
            return Materials.Group.FOOD;
        }
        if (key == CreativeModeTabs.TOOLS_AND_UTILITIES || key == CreativeModeTabs.COMBAT) {
            return TypeGroup.UTILITIES;
        }
        if (m == Materials.Group.OTHER && key == CreativeModeTabs.INGREDIENTS) {
            return TypeGroup.UTILITIES; // Paper, books...
        }
        if (key == CreativeModeTabs.NATURAL_BLOCKS && (m == Materials.Group.PLANTS || m == Materials.Group.FOOD || m == Materials.Group.OTHER)) {
            return Materials.Group.PLANTS; // Seeds, crops, flowers...
        }
        return m;
    }

    /** Dev: every item's Type group, for checking the rules. */
    public static Map<String, List<String>> dumpTypes(Minecraft minecraft) {
        Map<Item, CreativeModeTab> tabs = tabs(minecraft);
        Map<String, List<String>> out = new java.util.TreeMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            String path = BuiltInRegistries.ITEM.getKey(item).getPath();
            Object k = type(path, tabs.get(item));
            out.computeIfAbsent(k.toString(), x -> new ArrayList<>()).add(path);
        }
        return out;
    }

    /** Which creative tab each item belongs to. */
    private static Map<Item, CreativeModeTab> tabs(Minecraft minecraft) {
        Map<Item, CreativeModeTab> out = new HashMap<>();
        if (minecraft.player == null || minecraft.level == null) {
            return out;
        }
        // As the creative screen does it, search included: only the screen's own rebuild refreshes the name search,
        // and only when the tabs actually change, so building them first here left it empty (0.51-0.59). Same
        // operator flag as the screen, so the two don't keep rebuilding each other.
        var registries = minecraft.level.registryAccess();
        boolean op = minecraft.player.canUseGameMasterBlocks() && minecraft.options.operatorItemsTab().get();
        if (CreativeModeTabs.tryRebuildTabContents(minecraft.player.connection.enabledFeatures(), op, registries)) {
            minecraft.player.connection.searchTrees().updateCreativeTooltips(registries, List.copyOf(CreativeModeTabs.searchTab().getDisplayItems()));
        }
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
