package com.sputnikboi.slopmatica.inventory;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.sputnikboi.slopmatica.config.SlopmaticaConfig;
import com.sputnikboi.slopmatica.placement.PlacementStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Storage scan: while on, every chest-like container the player opens is written down (where it is, what's in it),
 * one list per world or server, so the storage screen can suggest how to sort it all.
 */
public final class StorageScan {
    public static final StorageScan INSTANCE = new StorageScan();
    private static final Logger LOGGER = LoggerFactory.getLogger("Slopmatica");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /**
     * One scanned container. items: item id to count. pos is null for the ender chest (it's the same everywhere).
     * storage: when the player marked it as a storage container (0: not marked); marking order is filling order.
     */
    public record Box(String dim, @Nullable List<Integer> pos, String label, int slots, Map<String, Integer> items, long storage) {
        public String key() {
            return pos == null ? ENDER : dim + " " + pos.get(0) + " " + pos.get(1) + " " + pos.get(2);
        }
    }

    /**
     * The current storage plan: each marked container's label, and what didn't fit. outgrown: groups (indexes) that
     * have grown past the room the layout gave them. homes: group id to the containers it's meant to go in (also for
     * groups with nothing left in the scan, carried off mid-move); names: their names.
     */
    public record Plan(Map<String, List<Component>> labels, List<StorageGroups.Group> groups, StoragePlan.Result result, List<Box> bins,
                       java.util.Set<Integer> outgrown, Map<String, List<String>> homes, Map<String, Component> names) {
        public List<String> homes(String groupId) {
            return homes.getOrDefault(groupId, List.of());
        }
    }

    /**
     * One group's place in the layout: part {@code part} of {@code parts} of group {@code group} (its id), named
     * {@code name}. manual: the player chose it (Auto Assign leaves those alone).
     */
    record Placed(String group, String name, int part, int parts, boolean manual) {
    }

    private static final String ENDER = "ender";
    private Map<String, Box> boxes = new LinkedHashMap<>();
    /** Item ids the player took out of the scan: left out of the totals and the plan. */
    private java.util.Set<String> removed = new java.util.LinkedHashSet<>();
    /**
     * Which group goes in which marked container. Only ever changed by the player: Auto Assign, or choosing a
     * container's groups from its title. Scanning, moving things about and marking containers leave it alone.
     */
    private Map<String, List<Placed>> layout = new LinkedHashMap<>();
    /** The grouping the layout's group ids belong to: a different grouping starts it empty. Null: not known yet (0.58). */
    private @Nullable String layoutFor;
    /** Containers the player left out of the scan (keys): never recorded, so not counted or planned for. */
    private java.util.Set<String> excluded = new java.util.LinkedHashSet<>();
    /**
     * Containers marked "to sort" (keys): scanned containers outside your storage whose contents are to be put away. Inside
     * one, what has a home is lit up, and the sort key on an item shows where it goes.
     */
    private java.util.Set<String> sorting = new java.util.LinkedHashSet<>();
    /**
     * Storage containers being matched (keys): what's in one that doesn't belong to the groups set for it is lit up
     * and put away like a container to sort's contents; what belongs is left alone.
     */
    private java.util.Set<String> matching = new java.util.LinkedHashSet<>();

    /** The saved file: the boxes, the removed items, the layout, the excluded containers, the containers to sort. */
    private record Saved(Map<String, Box> boxes, List<String> removed, @Nullable Map<String, List<Placed>> layout, @Nullable List<String> excluded,
                         @Nullable String layoutFor, @Nullable List<String> sorting, @Nullable List<String> matching) {
    }
    private @Nullable Path loadedFile;
    private @Nullable String openKey;
    private @Nullable Box openBox;
    /** How many slots the block's own menu has. */
    private int openSlots;
    private @Nullable Object openScreen;
    private @Nullable Component openTitle;
    private int version;
    private @Nullable Plan plan;
    private String planFor = "";
    /** The block the player last right-clicked, and when: a container screen opening soon after belongs to it. */
    private @Nullable BlockPos lastUsed;
    private long lastUsedAt;

    private StorageScan() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof AbstractContainerScreen<?> container) {
                if (screen != INSTANCE.openScreen) { // Resizing re-inits the same screen: keep tracking it.
                    INSTANCE.openScreen = screen;
                    INSTANCE.openTitle = screen.getTitle();
                    INSTANCE.opened(mc, screen.getTitle());
                }
                INSTANCE.decorate(mc, container);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(INSTANCE::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(INSTANCE::submitLabels);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                INSTANCE.lastUsed = hit.getBlockPos();
                INSTANCE.lastUsedAt = System.currentTimeMillis();
            }
            return InteractionResult.PASS;
        });
    }

    /** This world's or server's scan file (for bug reports), or null when there's none. */
    public @Nullable Path file(Minecraft mc) {
        load(mc);
        return loadedFile != null && Files.isRegularFile(loadedFile) ? loadedFile : null;
    }

    public boolean on() {
        return SlopmaticaConfig.get().storageScan;
    }

    public void setOn(boolean on) {
        SlopmaticaConfig.get().storageScan = on;
        SlopmaticaConfig.get().save();
    }

    /** The scanned boxes; the ender chest only when the player counts it as storage (off by default: it's usually kept apart). */
    public List<Box> boxes(Minecraft mc) {
        load(mc);
        boolean ender = SlopmaticaConfig.get().storageScanEnderChest;
        return boxes.entrySet().stream().filter(e -> ender || !e.getKey().equals(ENDER)).map(Map.Entry::getValue).toList();
    }

    public void clear(Minecraft mc) {
        load(mc);
        boxes.clear();
        removed.clear();
        layout.clear();
        rescan.clear();
        sorting.clear();
        matching.clear();
        changed();
    }

    /** Settings that change the plan (grouping, ender chest, marks, removed items) were changed. */
    public void changed() {
        contentsChanged();
    }

    /**
     * Auto Assign: shares every group out over the marked containers, each claiming the ones already holding most of
     * it, with room to grow. Containers and groups the player set by hand are left as they are.
     */
    public void autoAssign(Minecraft mc) {
        Plan p = plan(mc);
        Map<String, List<Placed>> keep = new LinkedHashMap<>();
        java.util.Set<String> manualGroups = new java.util.HashSet<>();
        layout.forEach((k, l) -> {
            List<Placed> mine = l.stream().filter(Placed::manual).toList();
            if (!mine.isEmpty()) {
                keep.put(k, new ArrayList<>(mine));
                mine.forEach(m -> manualGroups.add(m.group()));
            }
        });
        List<Box> free = p.bins().stream().filter(b -> !keep.containsKey(b.key())).toList();
        place(p.groups(), p.groups().stream().map(StorageGroups.Group::id).filter(id -> !manualGroups.contains(id)).toList(), free, keep);
        layout = keep;
        renumber(p.bins());
        contentsChanged();
    }

    /** The groups set for a marked container (by id). */
    public List<String> groupsIn(String key) {
        return layout.getOrDefault(key, List.of()).stream().map(Placed::group).toList();
    }

    /**
     * Puts a group in this container by hand, or takes it out again. The container becomes the player's own: what
     * Auto Assign had put there goes, as does the group's automatic place elsewhere.
     */
    public void toggleManual(Minecraft mc, String key, StorageGroups.Group group) {
        Plan p = plan(mc);
        List<Placed> here = new ArrayList<>(layout.getOrDefault(key, List.of()));
        if (here.removeIf(x -> x.group().equals(group.id()))) {
            here.removeIf(x -> !x.manual());
        } else {
            here.removeIf(x -> !x.manual());
            layout.replaceAll((k, l) -> l.stream().filter(x -> x.manual() || !x.group().equals(group.id())).collect(java.util.stream.Collectors.toCollection(ArrayList::new)));
            here.add(new Placed(group.id(), group.name().getString(), 1, 1, true));
        }
        layout.put(key, here);
        layout.values().removeIf(List::isEmpty);
        renumber(p.bins());
        contentsChanged();
    }

    /** Empties a container's groups (it's Spare until Auto Assign or the player gives it some). */
    public void clearManual(String key) {
        layout.remove(key);
        contentsChanged();
    }

    /** Parts numbered again after a change: a group over several containers is 1/n, 2/n... in marking order. */
    private void renumber(List<Box> bins) {
        Map<String, Integer> count = new java.util.HashMap<>();
        for (Box b : bins) {
            layout.getOrDefault(b.key(), List.of()).forEach(x -> count.merge(x.group(), 1, Integer::sum));
        }
        Map<String, Integer> seen = new java.util.HashMap<>();
        for (Box b : bins) {
            List<Placed> here = layout.get(b.key());
            if (here != null) {
                here.replaceAll(x -> new Placed(x.group(), x.name(), seen.merge(x.group(), 1, Integer::sum), count.get(x.group()), x.manual()));
            }
        }
    }

    /** What's in a container changed: counts update, the layout stays. */
    private void contentsChanged() {
        version++;
        save();
    }

    /** Rescan All: scanned containers not opened again since it was pressed. */
    private final java.util.Set<String> rescan = new java.util.LinkedHashSet<>();

    /** Rescan All: every scanned container (in the world) is outlined until it's been opened again. */
    public void startRescan(Minecraft mc) {
        load(mc);
        rescan.clear();
        boxes.forEach((k, b) -> {
            if (b.pos() != null && !excluded.contains(k)) {
                rescan.add(k);
            }
        });
    }

    public void stopRescan() {
        rescan.clear();
    }

    /** The containers still to be opened in the rescan (empty: none going). */
    public java.util.Set<String> rescanLeft() {
        return java.util.Collections.unmodifiableSet(rescan);
    }

    /** The key of the scanned container whose screen is open, or null. */
    public @Nullable String openKey() {
        return openKey;
    }

    public boolean isRemoved(String id) {
        return removed.contains(id);
    }

    /** Takes an item out of the scan (or puts it back). */
    public void toggleRemoved(String id) {
        if (!removed.remove(id)) {
            removed.add(id);
        }
        changed();
    }

    public boolean isExcluded(String key) {
        return excluded.contains(key);
    }

    /** Leaves a container out of the scan (forgetting what it held and unmarking it), or lets it back in. */
    public void toggleExcluded(String key) {
        if (!excluded.remove(key)) {
            excluded.add(key);
            rescan.remove(key);
            boxes.remove(key);
            layout.remove(key);
            sorting.remove(key);
            matching.remove(key);
        }
        changed();
    }

    public boolean isStorage(@Nullable String key) {
        Box b = key == null ? null : boxes.get(key);
        return b != null && b.storage() > 0;
    }

    /** Marks or unmarks a container as storage (the open one, possibly before its contents were first recorded). */
    public void toggleStorage(String key) {
        Box b = boxes.get(key);
        if (b == null && key.equals(openKey) && openBox != null) {
            b = openBox;
        }
        if (b == null || excluded.contains(key)) {
            return;
        }
        boxes.put(key, new Box(b.dim(), b.pos(), b.label(), b.slots(), b.items(), b.storage() > 0 ? 0 : System.currentTimeMillis()));
        if (b.storage() > 0) {
            layout.remove(key); // Unmarked: what it was given has no home now.
            matching.remove(key);
        } else {
            sorting.remove(key); // Storage now: nothing in it to put away.
        }
        changed();
    }

    public boolean isSorting(@Nullable String key) {
        return key != null && sorting.contains(key);
    }

    /** A storage container being matched to what's set for it. */
    public boolean isMatching(@Nullable String key) {
        return key != null && matching.contains(key) && isStorage(key);
    }

    /** Starts or stops matching a storage container (only storage containers can be). */
    public void toggleMatching(String key) {
        if (!matching.remove(key)) {
            if (!isStorage(key)) {
                return;
            }
            matching.add(key);
        }
        changed();
    }

    /** Whether things in this container are being put away: it's to sort, or it's being matched. */
    public boolean isPuttingAway(@Nullable String key) {
        return isSorting(key) || isMatching(key);
    }

    /** Whether an item belongs in this storage container: its group is one of those set for it. */
    public boolean belongsIn(Minecraft mc, String key, String itemId) {
        StorageGroups.Group g = groupOf(mc, itemId);
        return g != null && groupsIn(key).contains(g.id());
    }

    /** Containers marked to sort. */
    public java.util.Set<String> sorting() {
        return java.util.Collections.unmodifiableSet(sorting);
    }

    /** Marks a scanned container outside your storage as one to sort (or not). */
    public void toggleSorting(String key) {
        if (!sorting.remove(key)) {
            if (isStorage(key) || excluded.contains(key) || ENDER.equals(key)) {
                return;
            }
            sorting.add(key);
        }
        changed();
    }

    /**
     * The group an item belongs to, and where it's meant to go: the sort key on an item in a container to sort.
     * Null when no group holds it (taken out of the scan).
     */
    public StorageGroups.@Nullable Group groupOf(Minecraft mc, String itemId) {
        Plan p = plan(mc);
        for (StorageGroups.Group g : p.groups()) {
            for (StorageGroups.Total t : g.items()) {
                if (t.id().equals(itemId)) {
                    return g;
                }
            }
        }
        // Not scanned yet (from your inventory, or put in since): the group it would join under this grouping.
        if (guessesFor != p) {
            guesses.clear();
            guessesFor = p;
        }
        return guesses.computeIfAbsent(itemId, id -> java.util.Optional.ofNullable(guessGroup(mc, p, id))).orElse(null);
    }

    private final Map<String, java.util.Optional<StorageGroups.Group>> guesses = new java.util.HashMap<>();
    private @Nullable Plan guessesFor;

    private static StorageGroups.@Nullable Group guessGroup(Minecraft mc, Plan p, String itemId) {
        net.minecraft.resources.Identifier key = net.minecraft.resources.Identifier.tryParse(itemId);
        net.minecraft.world.item.Item item = key == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).orElse(null);
        if (item == null) {
            return null;
        }
        List<StorageGroups.Total> totals = new ArrayList<>();
        p.groups().forEach(g -> totals.addAll(g.items()));
        totals.add(new StorageGroups.Total(itemId, item, 0, 0, List.of()));
        for (StorageGroups.Group g : StorageGroups.groups(mc, totals)) {
            if (g.items().stream().anyMatch(t -> t.id().equals(itemId))) {
                return g;
            }
        }
        return null;
    }

    /** The plan for this world's storage, worked out again only when something changed. */
    public Plan plan(Minecraft mc) {
        load(mc);
        SlopmaticaConfig c = SlopmaticaConfig.get();
        String key = version + " " + c.storageGrouping + " " + c.storageScanEnderChest + " " + loadedFile;
        if (plan != null && key.equals(planFor)) {
            return plan;
        }
        List<Box> all = boxes(mc);
        List<StorageGroups.Group> groups = StorageGroups.groups(mc, StorageGroups.totals(all).stream().filter(t -> !removed.contains(t.id())).toList());
        List<Box> bins = all.stream().filter(b -> b.storage() > 0 && b.pos() != null && b.slots() > 0)
            .sorted(java.util.Comparator.comparingLong(Box::storage)).toList();
        // Another grouping's ids mean nothing here: start empty (Auto Assign, or set containers by hand).
        String sig = c.storageGrouping == SlopmaticaConfig.StorageGrouping.CUSTOM ? "CUSTOM:" + c.storageCustomBase : c.storageGrouping.name();
        if (layoutFor == null) {
            layoutFor = sig;
        } else if (!layoutFor.equals(sig)) {
            if (!sig.equals("CUSTOM:" + layoutFor)) { // Making a grouping your own keeps its layout.
                layout.clear();
            }
            layoutFor = sig;
            save();
        }
        Map<String, List<Placed>> lay = layout;

        Map<String, Integer> index = new java.util.HashMap<>();
        for (int i = 0; i < groups.size(); i++) {
            index.put(groups.get(i).id(), i);
        }
        adopt(groups, index);
        Map<String, Integer> slots = new java.util.HashMap<>();
        bins.forEach(b -> slots.put(b.key(), b.slots()));
        Map<String, List<StoragePlan.Piece>> pieces = new LinkedHashMap<>();
        Map<String, List<Component>> labels = new LinkedHashMap<>();
        Map<String, List<String>> homes = new LinkedHashMap<>();
        Map<String, Component> names = new LinkedHashMap<>();
        for (Box b : bins) {
            List<Placed> here = lay.get(b.key());
            if (here == null || here.isEmpty()) {
                continue;
            }
            List<Component> label = new ArrayList<>();
            for (Placed p : here) {
                Integer g = index.get(p.group());
                Component name = g != null ? groups.get(g).name() : Component.literal(p.name());
                names.putIfAbsent(p.group(), name);
                homes.computeIfAbsent(p.group(), k -> new ArrayList<>()).add(b.key());
                label.add(p.parts() > 1 ? Component.empty().append(name).append(" " + p.part() + "/" + p.parts()) : name);
                if (g != null) {
                    pieces.computeIfAbsent(b.key(), k -> new ArrayList<>()).add(new StoragePlan.Piece(g, p.part(), p.parts()));
                }
            }
            labels.put(b.key(), label);
        }
        List<Integer> unplaced = new ArrayList<>();
        java.util.Set<Integer> outgrown = new java.util.HashSet<>();
        for (int i = 0; i < groups.size(); i++) {
            StorageGroups.Group g = groups.get(i);
            List<String> where = homes.get(g.id());
            if (where == null) {
                unplaced.add(i);
                continue;
            }
            // Its room: its containers, less what the other groups sharing them take.
            int room = 0;
            for (String k : where) {
                room += slots.getOrDefault(k, 0);
                for (Placed other : lay.get(k)) {
                    Integer o = index.get(other.group());
                    if (!other.group().equals(g.id()) && o != null) {
                        room -= groups.get(o).stacks();
                    }
                }
            }
            if (g.stacks() > room) {
                outgrown.add(i);
            }
        }
        List<String> spare = new ArrayList<>();
        for (Box b : bins) {
            if (!labels.containsKey(b.key())) {
                spare.add(b.key());
                labels.put(b.key(), List.of(Component.translatable("slopmatica.storage.spare")));
            }
        }
        plan = new Plan(labels, groups, new StoragePlan.Result(pieces, unplaced, spare), bins, outgrown, homes, names);
        planFor = key;
        return plan;
    }

    /**
     * Layout entries that name a custom group by the suggested groups in it ("a|b"; how they were all saved up to 0.65,
     * and how {@link #regroup} leaves them) get that group's own id, as soon as something in it is scanned.
     */
    private void adopt(List<StorageGroups.Group> groups, Map<String, Integer> index) {
        Map<String, StorageGroups.Group> bySuggested = new java.util.HashMap<>();
        groups.forEach(g -> g.from().forEach(id -> bySuggested.putIfAbsent(id, g)));
        boolean[] any = {false};
        layout.replaceAll((key, here) -> {
            if (here.stream().allMatch(p -> index.containsKey(p.group()))) {
                return here;
            }
            Map<String, Placed> out = new LinkedHashMap<>();
            for (Placed p : here) {
                StorageGroups.Group g = index.containsKey(p.group()) ? null
                    : java.util.Arrays.stream(p.group().split("\\|")).map(bySuggested::get).filter(Objects::nonNull).findFirst().orElse(null);
                if (g == null && p.group().startsWith("custom:")) { // Ones the player made kept their capitals.
                    Integer i = index.get(p.group().toLowerCase(java.util.Locale.ROOT));
                    g = i == null ? null : groups.get(i);
                }
                Placed now = g == null ? p : new Placed(g.id(), g.name().getString(), p.part(), p.parts(), p.manual());
                any[0] |= g != null;
                out.putIfAbsent(now.group(), now);
            }
            return new ArrayList<>(out.values());
        });
        if (any[0]) {
            save();
        }
    }

    /** Before groups get other names: has the layout name them by the suggested groups in them, which stay. */
    void regroup(List<StorageGroups.Group> groups) {
        groups.stream().filter(g -> !g.from().isEmpty()).forEach(g -> regroup(g.id(), String.join("|", g.from())));
    }

    void regroup(String from, String to) {
        layout.values().forEach(l -> l.replaceAll(p -> p.group().equals(from) ? new Placed(to, p.name(), p.part(), p.parts(), p.manual()) : p));
    }

    /** Shares the groups {@code ids} (in group order) out over {@code bins}, into the layout. */
    private static void place(List<StorageGroups.Group> groups, List<String> ids, List<Box> bins, Map<String, List<Placed>> lay) {
        List<StorageGroups.Group> todo = groups.stream().filter(g -> ids.contains(g.id())).toList();
        // How many stacks of each group each container holds now: groups claim the containers they're already in.
        int[][] overlap = new int[todo.size()][bins.size()];
        for (int g = 0; g < todo.size(); g++) {
            for (StorageGroups.Total t : todo.get(g).items()) {
                int max = Math.max(1, new net.minecraft.world.item.ItemStack(t.item()).getMaxStackSize());
                for (int b = 0; b < bins.size(); b++) {
                    Integer n = bins.get(b).items().get(t.id());
                    if (n != null && n > 0) {
                        overlap[g][b] += (n + max - 1) / max;
                    }
                }
            }
        }
        StoragePlan.Result r = StoragePlan.assign(todo.stream().map(g -> StoragePlan.withRoom(g.stacks())).toList(),
            bins.stream().map(b -> new StoragePlan.Bin(b.key(), b.slots())).toList(), overlap);
        r.bins().forEach((k, ps) -> ps.forEach(p -> lay.computeIfAbsent(k, x -> new ArrayList<>())
            .add(new Placed(todo.get(p.group()).id(), todo.get(p.group()).name().getString(), p.part(), p.parts(), false))));
    }

    /** On a container screen: the Storage toggle (while scanning), and the planned label as its title. */
    private void decorate(Minecraft mc, AbstractContainerScreen<?> screen) {
        String key = openKey;
        if (key == null || key.equals(ENDER) || !on() || !ContainerSort.storage(screen.getMenu())) {
            return;
        }
        var acc = (com.sputnikboi.slopmatica.mixin.AbstractContainerScreenAccessor) screen;
        int x = acc.slopmatica$leftPos() + acc.slopmatica$imageWidth() - 72;
        int y = Math.max(0, acc.slopmatica$topPos() - 22);
        StoragePicker[] picker = new StoragePicker[1];
        // A container outside your storage (a farm's output, a dump chest) marked to be put away.
        net.minecraft.client.gui.components.Button sort = net.minecraft.client.gui.components.Button.builder(sortLabel(key), b -> {
            toggleSorting(key);
            b.setMessage(sortLabel(key));
        }).bounds(x - 92 - 76, y, 72, 20).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("slopmatica.storage.to_sort.tooltip"))).build();
        // In a storage container, in its place: light up (and put away) what doesn't belong to its groups.
        net.minecraft.client.gui.components.Button match = net.minecraft.client.gui.components.Button.builder(matchLabel(key), b -> {
            toggleMatching(key);
            b.setMessage(matchLabel(key));
        }).bounds(x - 92 - 76, y, 72, 20).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("slopmatica.storage.match.tooltip"))).build();
        Runnable sortShown = () -> {
            com.sputnikboi.slopmatica.mc.Mc.setVisible(sort, !isStorage(key) && !isExcluded(key));
            sort.setMessage(sortLabel(key));
            com.sputnikboi.slopmatica.mc.Mc.setVisible(match, isStorage(key) && !isExcluded(key));
            match.setMessage(matchLabel(key));
        };
        sortShown.run();
        net.minecraft.client.gui.components.Button mark = net.minecraft.client.gui.components.Button.builder(markLabel(key), b -> {
            toggleStorage(key);
            b.setMessage(markLabel(key));
            sortShown.run();
            retitle(mc, screen, key);
            picker[0].setOpen(false);
        }).bounds(x, y, 72, 20).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("slopmatica.storage.mark.tooltip"))).build();
        mark.active = !isExcluded(key);
        // Whether this container is in the scan, and the switch to leave it out (a personal chest, a farm's output...).
        net.minecraft.client.gui.components.Button scan = net.minecraft.client.gui.components.Button.builder(scanLabel(key), b -> {
            toggleExcluded(key); // Leaving it out forgets its record, storage mark and all.
            b.setMessage(scanLabel(key));
            mark.setMessage(markLabel(key));
            mark.active = !isExcluded(key);
            sortShown.run();
            retitle(mc, screen, key);
            picker[0].setOpen(false);
        }).bounds(x - 92, y, 88, 20).tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("slopmatica.storage.scanned_here.tooltip"))).build();
        var widgets = net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(screen);
        widgets.add(sort);
        widgets.add(match);
        widgets.add(scan);
        widgets.add(mark);
        openSort = sort;
        picker[0] = StoragePicker.attach(mc, screen, key, () -> retitle(mc, screen, key));
        openPicker = picker[0];
        retitle(mc, screen, key);
    }

    /** The open container's To Sort button (dev harness), or null. */
    private net.minecraft.client.gui.components.@Nullable Button openSort;

    /** Dev harness: presses the open container's To Sort button. */
    public void devToSort() {
        String k = openKey;
        if (openSort != null && k != null) {
            toggleSorting(k);
            openSort.setMessage(sortLabel(k));
        }
    }

    private Component matchLabel(String key) {
        return isMatching(key)
            ? Component.translatable("slopmatica.storage.match.on").withColor(0xFFFFA040)
            : Component.translatable("slopmatica.storage.match");
    }

    private Component sortLabel(String key) {
        return isSorting(key)
            ? Component.translatable("slopmatica.storage.to_sort.on").withColor(0xFFFFA040)
            : Component.translatable("slopmatica.storage.to_sort");
    }

    /** The open container's category picker (dev harness), or null. */
    private @Nullable StoragePicker openPicker;

    /** Dev harness: opens the open container's picker and picks a group by name ("" just opens it). */
    public void devPick(String name) {
        if (openPicker != null) {
            openPicker.setOpen(true);
            if (!name.isEmpty()) {
                openPicker.pick(name);
            }
        }
    }

    private Component scanLabel(String key) {
        return isExcluded(key)
            ? Component.translatable("slopmatica.storage.not_scanned_here").withColor(0xFFA0A0A0)
            : Component.translatable("slopmatica.storage.scanned_here").withColor(0xFF60E070);
    }

    private Component markLabel(String key) {
        return Component.translatable(isStorage(key) ? "slopmatica.storage.marked" : "slopmatica.storage.mark");
    }

    private void retitle(Minecraft mc, AbstractContainerScreen<?> screen, String key) {
        List<Component> parts = isStorage(key) && SlopmaticaConfig.get().storageTitles ? plan(mc).labels().get(key) : null;
        int room = ((com.sputnikboi.slopmatica.mixin.AbstractContainerScreenAccessor) screen).slopmatica$imageWidth() - 16;
        Component title = parts != null ? fit(mc.font, parts, room) : openTitle;
        if (title != null) {
            ((com.sputnikboi.slopmatica.mixin.ScreenTitleAccessor) screen).slopmatica$setTitle(title);
        }
    }

    /** "Redstone, Wood, Wool, Iron", or as many as fit in {@code room} pixels then "+2". */
    static Component fit(net.minecraft.client.gui.Font font, List<Component> parts, int room) {
        for (int k = parts.size(); k >= 1; k--) {
            net.minecraft.network.chat.MutableComponent c = Component.empty();
            for (int i = 0; i < k; i++) {
                c.append(i == 0 ? Component.empty() : Component.literal(", ")).append(parts.get(i));
            }
            if (k < parts.size()) {
                c.append(" +" + (parts.size() - k));
            }
            if (font.width(c) <= room || k == 1) {
                return font.width(c) <= room ? c : Component.literal(font.plainSubstrByWidth(c.getString(), room - font.width("…")) + "…");
            }
        }
        return Component.empty();
    }

    /** Floating labels over marked containers nearby (an option, for while sorting). */
    private void submitLabels(net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (!SlopmaticaConfig.get().storageFloatingLabels || mc.level == null || mc.player == null) {
            return;
        }
        Plan p = plan(mc);
        if (p.labels().isEmpty()) {
            return;
        }
        String dim = mc.level.dimension().identifier().toString();
        var camera = context.levelState().cameraRenderState;
        net.minecraft.world.phys.Vec3 cam = camera.pos;
        for (Box b : p.bins()) {
            List<Component> lines = p.labels().get(b.key());
            if (lines == null || !b.dim().equals(dim)) {
                continue;
            }
            BlockPos pos = new BlockPos(b.pos().get(0), b.pos().get(1), b.pos().get(2));
            if (pos.distToCenterSqr(cam) > 64 * 64) {
                continue;
            }
            double cx = 0.5, cz = 0.5;
            BlockState state = mc.level.getBlockState(pos);
            if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                net.minecraft.core.Direction d = ChestBlock.getConnectedDirection(state);
                cx += d.getStepX() * 0.5; // Centred over both halves.
                cz += d.getStepZ() * 0.5;
            }
            var pose = context.poseStack();
            pose.pushPose();
            pose.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            for (int i = 0; i < lines.size(); i++) { // One group per line, the first on top.
                context.submitNodeCollector().submitNameTag(pose, new net.minecraft.world.phys.Vec3(cx, 1.15 + 0.27 * (lines.size() - 1 - i), cz), 0,
                    lines.get(i), true, net.minecraft.util.LightCoordsUtil.FULL_BRIGHT, camera);
            }
            pose.popPose();
        }
    }

    /** A container screen opened: remember which block it belongs to (the one the player is looking at). */
    private void opened(Minecraft mc, Component title) {
        openKey = null;
        openBox = null;
        if (!on() || mc.level == null) {
            return;
        }
        // Not whatever is being looked at: a menu opened by a command would replace that chest's record.
        BlockPos pos = lastUsed != null && System.currentTimeMillis() - lastUsedAt < 3000 ? lastUsed : null;
        openSlots = 27;
        lastUsed = null;
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof net.minecraft.world.Container) && !(mc.level.getBlockState(pos).getBlock() instanceof EnderChestBlock)) {
            return; // Not opened from a block (a minecart, a donkey...): nowhere to pin it.
        }
        BlockState state = mc.level.getBlockState(pos);
        String dim = mc.level.dimension().identifier().toString();
        if (state.getBlock() instanceof EnderChestBlock) {
            if (!SlopmaticaConfig.get().storageScanEnderChest) {
                return;
            }
            openKey = ENDER;
            openBox = new Box("", null, title.getString(), 0, Map.of(), 0);
            return;
        }
        openSlots = mc.level.getBlockEntity(pos) instanceof net.minecraft.world.Container container ? container.getContainerSize() : 0;
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            openSlots *= 2;
            BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
            if (other.compareTo(pos) < 0) {
                BlockPos swap = pos;
                pos = other; // Either half of a double chest is the same box.
                other = swap;
            }
            load(mc);
            absorb(dim + " " + other.getX() + " " + other.getY() + " " + other.getZ(), dim + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ(), pos);
        }
        openKey = dim + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
        openBox = new Box(dim, List.of(pos.getX(), pos.getY(), pos.getZ()), title.getString(), 0, Map.of(), 0);
    }

    /** A single chest made into a double one goes by its other half now: what was recorded and set for it moves along. */
    private void absorb(String from, String to, BlockPos pos) {
        Box old = boxes.remove(from);
        if (old == null) {
            return;
        }
        Box there = boxes.get(to);
        long mark = there != null && there.storage() > 0 ? there.storage() : old.storage();
        Box base = there != null ? there : old;
        boxes.put(to, new Box(old.dim(), List.of(pos.getX(), pos.getY(), pos.getZ()), base.label(), base.slots(), base.items(), mark));
        List<Placed> placed = layout.remove(from);
        if (placed != null) {
            layout.putIfAbsent(to, placed);
        }
        for (java.util.Set<String> set : List.of(rescan, sorting, matching, excluded)) {
            if (set.remove(from)) {
                set.add(to);
            }
        }
        contentsChanged();
    }

    /** While a scanned container is open, keep its record in step with what's in it. */
    private void tick(Minecraft mc) {
        if (++ticks % 20 == 0) {
            forgetBroken(mc);
        }
        if (openKey == null || openBox == null) {
            return;
        }
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen) || !ContainerSort.storage(screen.getMenu()) || !on()) {
            openKey = null;
            openScreen = null;
            return;
        }
        Map<String, Integer> items = new LinkedHashMap<>();
        int slots = 0;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) {
                continue;
            }
            slots++;
            add(items, slot.getItem());
        }
        load(mc);
        if (slots != openSlots) {
            openKey = null; // Another menu than the block's own (a server's, opened by clicking it).
            return;
        }
        if (excluded.contains(openKey)) {
            return;
        }
        if (rescan.remove(openKey) && rescan.isEmpty() && mc.player != null) {
            mc.player.sendOverlayMessage(Component.translatable("slopmatica.storage.rescan.done"));
        }
        Box before = boxes.get(openKey);
        Box now = new Box(openBox.dim(), openBox.pos(), openBox.label(), slots, items, before == null ? 0 : before.storage());
        if (Objects.equals(before, now)) {
            return;
        }
        boxes.put(openKey, now);
        contentsChanged(); // The layout stays: only the player changes it.
        if (before == null && mc.player != null) {
            mc.player.sendOverlayMessage(Component.translatable("slopmatica.storage.scanned", boxes.size()));
        }
    }

    private int ticks;

    /**
     * Forgets containers that aren't there any more (broken, or blown up): any scanned one in a loaded chunk of this
     * dimension whose block no longer holds items. Its contents went with it, so it mustn't be counted or outlined.
     */
    private void forgetBroken(Minecraft mc) {
        if (mc.level == null || !on()) {
            return;
        }
        load(mc); // Or, just after joining another world, the last one's containers would be looked for in this one.
        if (loadedFile == null || boxes.isEmpty()) {
            return;
        }
        String dim = mc.level.dimension().identifier().toString();
        List<String> gone = new ArrayList<>();
        for (Map.Entry<String, Box> e : boxes.entrySet()) {
            Box b = e.getValue();
            if (b.pos() == null || !b.dim().equals(dim)) {
                continue;
            }
            BlockPos pos = new BlockPos(b.pos().get(0), b.pos().get(1), b.pos().get(2));
            // Only close by, in a chunk the client really has: ClientLevel.hasChunk is always true, and an unloaded
            // chunk reads as empty, which wiped whole scans when their chunks unloaded (0.58.0-0.59.0).
            if (mc.player == null || pos.distToCenterSqr(mc.player.position()) > 64 * 64
                || mc.level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) == null) {
                continue; // Out of sight: can't tell.
            }
            if (!(mc.level.getBlockEntity(pos) instanceof net.minecraft.world.Container)) {
                gone.add(e.getKey());
            }
        }
        if (gone.isEmpty()) {
            return;
        }
        gone.forEach(boxes::remove);
        gone.forEach(layout::remove);
        gone.forEach(rescan::remove); // What a broken storage container was given has no home now.
        gone.forEach(sorting::remove);
        gone.forEach(matching::remove);
        contentsChanged();
    }

    /** Counts a stack, and what's packed inside it (a shulker box's or a bundle's contents) as if it were loose. */
    private static void add(Map<String, Integer> items, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        items.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
        ItemContainerContents inside = stack.get(DataComponents.CONTAINER);
        if (inside != null) {
            // A stack of several filled boxes holds that many copies of the contents.
            inside.nonEmptyItemCopyStream().forEach(s -> {
                s.setCount(s.getCount() * stack.getCount());
                add(items, s);
            });
        }
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) {
            bundle.itemCopies().forEach(s -> {
                s.setCount(s.getCount() * stack.getCount());
                add(items, s);
            });
        }
    }

    private void load(Minecraft mc) {
        Path file = PlacementStore.storeFile(mc, "storage");
        if (Objects.equals(file, loadedFile)) {
            return;
        }
        loadedFile = file;
        boxes = new LinkedHashMap<>();
        removed = new java.util.LinkedHashSet<>();
        layout = new LinkedHashMap<>();
        layoutFor = null;
        rescan.clear();
        excluded = new java.util.LinkedHashSet<>();
        sorting = new java.util.LinkedHashSet<>();
        matching = new java.util.LinkedHashSet<>();
        version++;
        if (file == null || !Files.isRegularFile(file)) {
            return;
        }
        try {
            com.google.gson.JsonObject json = com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (json.has("boxes")) {
                Saved saved = GSON.fromJson(json, Saved.class);
                if (saved.boxes() != null) {
                    boxes = new LinkedHashMap<>(saved.boxes());
                }
                if (saved.removed() != null) {
                    removed.addAll(saved.removed());
                }
                if (saved.layout() != null) {
                    saved.layout().forEach((k, l) -> layout.put(k, new ArrayList<>(l)));
                }
                layoutFor = saved.layoutFor();
                if (saved.excluded() != null) {
                    excluded.addAll(saved.excluded());
                }
                if (saved.sorting() != null) {
                    sorting.addAll(saved.sorting());
                }
                if (saved.matching() != null) {
                    matching.addAll(saved.matching());
                }
            } else { // 0.51-0.53: just the boxes.
                Map<String, Box> read = GSON.fromJson(json, new TypeToken<LinkedHashMap<String, Box>>() { }.getType());
                if (read != null) {
                    boxes = read;
                }
            }
        } catch (Exception e) {
            LOGGER.warn("Couldn't read the storage scan {}", file, e);
            com.sputnikboi.slopmatica.config.SlopmaticaConfig.keepBad(file); // The next save would replace it.
        }
    }

    private void save() {
        Path file = loadedFile;
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(new Saved(boxes, List.copyOf(removed), layout, List.copyOf(excluded), layoutFor, List.copyOf(sorting), List.copyOf(matching))));
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            LOGGER.warn("Couldn't save the storage scan {}", file, e);
        }
    }

    /** All boxes' items added up, in first-seen order. */
    public static Map<String, Integer> totals(List<Box> boxes) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Box b : boxes) {
            b.items().forEach((id, n) -> out.merge(id, n, Integer::sum));
        }
        return out;
    }

    /** Boxes that hold this item. */
    public static List<Box> holding(List<Box> boxes, String id) {
        List<Box> out = new ArrayList<>();
        for (Box b : boxes) {
            if (b.items().containsKey(id)) {
                out.add(b);
            }
        }
        return out;
    }
}
