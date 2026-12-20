package com.sputnikboi.slopmatica.inventory;

import com.sputnikboi.slopmatica.build.Selection;
import com.sputnikboi.slopmatica.mixin.AbstractContainerScreenAccessor;
import com.sputnikboi.slopmatica.render.SeeThroughLines;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * One storage group picked out in the world, for gathering it up ("move all my redstone over"): every scanned
 * container holding some of it is outlined (gold), the marked containers it's planned to go in are outlined
 * green, and inside containers the slots holding it (or a shulker box or bundle holding it) are lit up.
 * Turned on and off from the Storage Management screen; follows the scan, so a container you empty stops glowing.
 * Or one item, from the screen's Items tab: just the containers holding it. And while a rescan is on, every
 * container still to be opened again is outlined blue.
 *
 * <p>In a container marked to sort, what has a home is lit (green; red: no home yet), and the sort key on an item
 * shows just where its group goes: the green outlines, without the gold ones.
 */
public final class StorageHighlight {
    public static final StorageHighlight INSTANCE = new StorageHighlight();
    public static final int SOURCE = 0xFFFFC040;
    public static final int HOME = 0xFF60E070;
    public static final int RESCAN = 0xFF40B0FF;
    private static final double RANGE = 96;

    /** The highlighted group's id (StorageGroups.Group.id), or null. */
    private @Nullable String groupId;
    /** Every item seen in it since it was turned on: it may all be in your inventory, mid-move, and gone from the scan. */
    private final Set<String> seen = new HashSet<>();
    /** Or the one item being looked for (its id), or null. */
    private @Nullable String itemId;
    /** The group is being put away from a container to sort: only where it goes is outlined. */
    private boolean homeOnly;
    /** The container to sort the item was picked in: unmarking it clears what it showed. */
    private @Nullable String homeFrom;

    private StorageHighlight() {
    }

    public static void register() {
        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> tooltip(stack, lines, Minecraft.getInstance().hasShiftDown()));
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof AbstractContainerScreen<?> && !(screen instanceof CreativeModeInventoryScreen)) {
                ScreenEvents.afterExtract(screen).register(StorageHighlight::draw);
            }
        });
    }

    public boolean isOn(String id) {
        return id.equals(groupId);
    }

    public void toggle(String id) {
        groupId = id.equals(groupId) && !homeOnly ? null : id;
        homeOnly = false;
        itemId = null;
        seen.clear();
    }

    public boolean isItemOn(String id) {
        return id.equals(itemId);
    }

    /** Shows (or stops showing) where one item is. */
    public void toggleItem(String id) {
        itemId = id.equals(itemId) ? null : id;
        groupId = null;
        homeOnly = false;
        seen.clear();
    }

    /**
     * The sort key on an item in a container to sort: outlines where its group goes (again: stops). Says why not
     * when it has nowhere to go yet.
     */
    public void sendHome(Minecraft mc, ItemStack stack) {
        sendHome(mc, stack, true);
    }

    /** {@code tied}: from a container to sort (or being matched), so it ends when that container stops being one. */
    public void sendHome(Minecraft mc, ItemStack stack, boolean tied) {
        if (mc.player == null) {
            return;
        }
        StorageGroups.Group g = StorageScan.INSTANCE.groupOf(mc, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (g == null) {
            mc.player.sendOverlayMessage(Component.translatable("slopmatica.storage.put_away.unknown", stack.getHoverName()));
            return;
        }
        List<String> homes = StorageScan.INSTANCE.plan(mc).homes(g.id());
        if (homes.isEmpty()) {
            mc.player.sendOverlayMessage(Component.translatable("slopmatica.storage.put_away.no_home", g.name()));
            return;
        }
        if (homeOnly && g.id().equals(groupId)) {
            off();
            return;
        }
        groupId = g.id();
        itemId = null;
        homeOnly = true;
        homeFrom = tied ? StorageScan.INSTANCE.openKey() : null;
        seen.clear();
        seen.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()); // It may not be scanned yet.
        mc.player.sendOverlayMessage(Component.translatable("slopmatica.storage.put_away.message", g.name(), homes.size()));
    }

    /** Whether anything is highlighted: a group, an item, or where something is being put away. */
    public boolean anyOn() {
        return groupId != null || itemId != null;
    }

    public boolean puttingAway() {
        return homeOnly && groupId != null;
    }

    public void off() {
        homeOnly = false;
        groupId = null;
        itemId = null;
        seen.clear();
    }

    /** What's highlighted now: its name, items, an icon, and where it's meant to go. */
    private record Active(Component name, Set<String> ids, ItemStack icon, List<String> homes, boolean item, boolean homeOnly) {
        boolean home(String key) {
            return homes.contains(key);
        }
    }

    private @Nullable Active active(Minecraft mc) {
        if (homeOnly && homeFrom != null && !StorageScan.INSTANCE.isPuttingAway(homeFrom)) {
            off(); // Its container isn't one to sort (or being matched) any more.
        }
        if (itemId != null && mc.level != null) {
            net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(itemId));
            ItemStack stack = new ItemStack(item);
            return new Active(stack.getHoverName(), Set.of(itemId), stack, List.of(), true, false);
        }
        if (groupId == null || mc.level == null) {
            return null;
        }
        StorageScan.Plan plan = StorageScan.INSTANCE.plan(mc);
        for (StorageGroups.Group g : plan.groups()) {
            if (g.id().equals(groupId)) {
                g.items().forEach(t -> seen.add(t.id()));
                return new Active(g.name(), seen, g.items().isEmpty() ? new ItemStack(net.minecraft.world.item.Items.CHEST) : new ItemStack(g.items().get(0).item()),
                    plan.homes(groupId), false, homeOnly);
            }
        }
        Component name = plan.names().get(groupId);
        if (name != null && !seen.isEmpty()) { // All of it carried off: still show where it goes.
            net.minecraft.world.item.Item item = BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(seen.iterator().next()));
            return new Active(name, seen, new ItemStack(item), plan.homes(groupId), false, homeOnly);
        }
        return null; // The grouping changed under it, or the scan was cleared.
    }

    /** Outlines, seen through walls: gold where the group is now, green where it's meant to go; blue: still to rescan. */
    public void submit(LevelRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Active a = active(mc);
        java.util.Set<String> rescan = StorageScan.INSTANCE.rescanLeft();
        if (a == null && rescan.isEmpty()) {
            return;
        }
        String dim = mc.level.dimension().identifier().toString();
        Vec3 cam = context.levelState().cameraRenderState.pos;
        float width = mc.getWindow().getAppropriateLineWidth() * 2;
        for (StorageScan.Box b : StorageScan.INSTANCE.boxes(mc)) {
            if (b.pos() == null || !b.dim().equals(dim)) {
                continue;
            }
            int color = 0;
            if (a != null) {
                boolean home = a.home(b.key());
                if (home) {
                    color = HOME;
                } else if (!a.homeOnly() && b.items().keySet().stream().anyMatch(a.ids()::contains)) {
                    color = SOURCE;
                }
            }
            if (color == 0 && rescan.contains(b.key())) {
                color = RESCAN;
            }
            if (color != 0) {
                outline(context, mc, cam, width, b, color);
            }
        }
    }

    private static void outline(LevelRenderContext context, Minecraft mc, Vec3 cam, float width, StorageScan.Box b, int color) {
        BlockPos pos = new BlockPos(b.pos().get(0), b.pos().get(1), b.pos().get(2));
        if (pos.distToCenterSqr(cam) > RANGE * RANGE) {
            return;
        }
        double x0 = pos.getX(), z0 = pos.getZ(), x1 = x0 + 1, z1 = z0 + 1;
        BlockState state = mc.level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
            x0 = Math.min(x0, other.getX());
            z0 = Math.min(z0, other.getZ());
            x1 = Math.max(x1, other.getX() + 1);
            z1 = Math.max(z1, other.getZ() + 1);
        }
        double fx0 = x0, fz0 = z0, fx1 = x1, fz1 = z1, y = pos.getY();
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), SeeThroughLines.HIDDEN, (pose, buffer) ->
            Selection.box(buffer, pose, cam, fx0, y, fz0, fx1, y + 1, fz1, 0.01, SeeThroughLines.fade(color, SeeThroughLines.HIDDEN_ALPHA), width));
        context.submitNodeCollector().submitCustomGeometry(context.poseStack(), SeeThroughLines.VISIBLE, (pose, buffer) ->
            Selection.box(buffer, pose, cam, fx0, y, fz0, fx1, y + 1, fz1, 0.01, SeeThroughLines.fade(color, SeeThroughLines.VISIBLE_ALPHA), width));
    }

    /**
     * In a container: slots holding the group lit up. In the group's planned home the container's own slots are
     * left alone (that's where it belongs) and your inventory's are lit instead, to show what to put in.
     */
    private static void draw(Screen screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        AbstractContainerScreen<?> container = (AbstractContainerScreen<?>) screen;
        if (!ContainerSort.storage(container.getMenu())) {
            return; // A furnace, crafting table...: nothing to gather from.
        }
        String key = StorageScan.INSTANCE.openKey();
        var acc = (AbstractContainerScreenAccessor) screen;
        int left = acc.slopmatica$leftPos(), top = acc.slopmatica$topPos();
        boolean sorting = StorageScan.INSTANCE.isSorting(key), matching = !sorting && StorageScan.INSTANCE.isMatching(key);
        if (sorting || matching) {
            // To sort: faint green on what has a home to go to, faint red on what hasn't (yet). Matching: the same,
            // on just what doesn't belong here.
            Set<String> homed = INSTANCE.homed(mc);
            for (Slot slot : container.getMenu().slots) {
                if (!(slot.container instanceof Inventory) && slot.hasItem()) {
                    String id = BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString();
                    if (matching && StorageScan.INSTANCE.belongsIn(mc, key, id)) {
                        continue;
                    }
                    int x = left + slot.x, y = top + slot.y;
                    boolean has = homed.contains(id) || hasHome(mc, id);
                    g.fill(x, y, x + 16, y + 16, has ? 0x3060E070 : 0x40FF4040);
                }
            }
        }
        Active a = INSTANCE.active(mc);
        if (a == null) {
            return;
        }
        boolean home = key != null && a.home(key);
        if (a.homeOnly() && !home && !StorageScan.INSTANCE.isPuttingAway(key)) {
            return; // Putting away: only what's in the containers to sort is lit, not the same items elsewhere.
        }
        for (Slot slot : container.getMenu().slots) {
            boolean mine = slot.container instanceof Inventory;
            if (mine != home || !holds(slot.getItem(), a.ids())) {
                continue;
            }
            int color = home ? HOME : SOURCE;
            int x = left + slot.x, y = top + slot.y;
            g.fill(x, y, x + 16, y + 16, (color & 0x00FFFFFF) | 0x50000000);
            g.fill(x - 1, y - 1, x + 17, y, color);
            g.fill(x - 1, y + 16, x + 17, y + 17, color);
            g.fill(x - 1, y, x, y + 16, color);
            g.fill(x + 16, y, x + 17, y + 16, color);
        }
    }

    private StorageScan.@Nullable Plan homedFor;
    private Set<String> homed = Set.of();

    /** Items whose group has somewhere to go. */
    private Set<String> homed(Minecraft mc) {
        StorageScan.Plan plan = StorageScan.INSTANCE.plan(mc);
        if (plan != homedFor) {
            Set<String> out = new HashSet<>();
            for (StorageGroups.Group grp : plan.groups()) {
                if (!plan.homes(grp.id()).isEmpty()) {
                    grp.items().forEach(t -> out.add(t.id()));
                }
            }
            homed = out;
            homedFor = plan;
        }
        return homed;
    }

    /** An item not in the scan yet whose group (the one it would join) has somewhere to go. */
    private static boolean hasHome(Minecraft mc, String id) {
        StorageGroups.Group g = StorageScan.INSTANCE.groupOf(mc, id);
        return g != null && !StorageScan.INSTANCE.plan(mc).homes(g.id()).isEmpty();
    }

    /** Shift over an item while scanning: its storage group, and how many containers it goes in. */
    public static void tooltip(ItemStack stack, List<Component> lines, boolean shift) {
        Minecraft mc = Minecraft.getInstance();
        if (stack.isEmpty() || mc.level == null || !shift || !StorageScan.INSTANCE.on() || !com.sputnikboi.slopmatica.config.SlopmaticaConfig.get().storageTooltip) {
            return;
        }
        StorageGroups.Group g = StorageScan.INSTANCE.groupOf(mc, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (g == null) {
            return;
        }
        int homes = StorageScan.INSTANCE.plan(mc).homes(g.id()).size();
        lines.add(Component.translatable(homes == 0 ? "slopmatica.storage.tooltip.no_home" : homes == 1 ? "slopmatica.storage.tooltip.home" : "slopmatica.storage.tooltip.homes", g.name(), homes).withColor(homes == 0 ? 0xFFB0B0B0 : HOME));
    }

    /** The stack is one of the items, or a shulker box or bundle with one inside. */
    static boolean holds(ItemStack stack, Set<String> ids) {
        if (stack.isEmpty()) {
            return false;
        }
        if (ids.contains(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) {
            return true;
        }
        ItemContainerContents inside = stack.get(DataComponents.CONTAINER);
        if (inside != null && inside.nonEmptyItemCopyStream().anyMatch(s -> holds(s, ids))) {
            return true;
        }
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        return bundle != null && bundle.itemCopies().anyMatch(s -> holds(s, ids));
    }

    /** HUD, bottom left above the other boxes there: what's highlighted, and how many containers still hold it. */
    public void extractHud(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null) {
            return;
        }
        int y = g.guiHeight() - 24
            - (com.sputnikboi.slopmatica.build.ReplaceBlock.INSTANCE.enabled() ? 24 : 0)
            - (com.sputnikboi.slopmatica.build.RemovalMarks.INSTANCE.count() > 0 ? 24 : 0)
            - (com.sputnikboi.slopmatica.build.SelectionLock.active() ? 24 : 0);
        Active a = active(mc);
        if (a != null) {
            int left = 0;
            for (StorageScan.Box b : StorageScan.INSTANCE.boxes(mc)) {
                if (!a.home(b.key()) && b.items().keySet().stream().anyMatch(a.ids()::contains)) {
                    left++;
                }
            }
            String text = a.homeOnly()
                ? Component.translatable("slopmatica.storage.put_away.hud", a.name(), a.homes().size()).getString()
                : Component.translatable(a.item() ? "slopmatica.storage.find.hud" : "slopmatica.storage.highlight.hud", a.name(), left).getString();
            box(g, mc, y, a.icon(), text, a.homeOnly() ? HOME : SOURCE);
            y -= 24;
        }
        int rescan = StorageScan.INSTANCE.rescanLeft().size();
        if (rescan > 0) {
            box(g, mc, y, new ItemStack(net.minecraft.world.item.Items.CHEST), Component.translatable("slopmatica.storage.rescan.hud", rescan).getString(), RESCAN);
        }
    }

    private static void box(GuiGraphicsExtractor g, Minecraft mc, int y, ItemStack icon, String text, int color) {
        int x = 4, w = 20 + mc.font.width(text) + 6;
        g.fill(x, y, x + w, y + 20, 0x90000000);
        g.item(icon, x + 2, y + 2);
        g.text(mc.font, text, x + 21, y + 6, color);
    }
}
