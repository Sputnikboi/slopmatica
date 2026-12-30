package com.sputnikboi.slopmatica.quick;

import com.sputnikboi.slopmatica.SlopmaticaActions;
import com.sputnikboi.slopmatica.build.Clipboard;
import com.sputnikboi.slopmatica.build.EasyPlace;
import com.sputnikboi.slopmatica.build.Selection;
import com.sputnikboi.slopmatica.config.SlopmaticaConfig;
import com.sputnikboi.slopmatica.gui.InventoryPlanScreen;
import com.sputnikboi.slopmatica.online.Online;
import com.sputnikboi.slopmatica.gui.MaterialListScreen;
import com.sputnikboi.slopmatica.gui.PlacementsScreen;
import com.sputnikboi.slopmatica.gui.SaveSelectionScreen;
import com.sputnikboi.slopmatica.gui.SchematicBrowserScreen;
import com.sputnikboi.slopmatica.gui.SlopmaticaKeyBindsScreen;
import com.sputnikboi.slopmatica.gui.SlopmaticaMenuScreen;
import com.sputnikboi.slopmatica.gui.SlopmaticaOptionsScreen;
import com.sputnikboi.slopmatica.placement.Layers;
import com.sputnikboi.slopmatica.placement.PlacementManager;
import com.sputnikboi.slopmatica.plan.InventoryPlanner;
import com.sputnikboi.slopmatica.render.HologramRenderer;
import com.sputnikboi.slopmatica.spawn.SpawnCheck;
import com.sputnikboi.slopmatica.view.PlacementView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * Something the Quick Menu (or a key of its own) can do. Built-in actions have fixed ids; setting
 * toggles are made by the player ({@link SettingToggle}, id {@code toggle:...}). New features
 * should add an action here so they can be put in the Quick Menu.
 *
 * @param standard  part of the default Quick Menu
 * @param available null when it can always run; otherwise whether it can now (greyed out if not)
 * @param state     optional on/off to show on the icon (Easy Place, spawn check...)
 */
public record QuickAction(String id, Supplier<Component> label, Supplier<ItemStack> icon, Consumer<Minecraft> run, boolean standard,
                          @Nullable Predicate<Minecraft> available, @Nullable Supplier<Boolean> state) {

    private static final Map<String, QuickAction> BUILT_IN = new LinkedHashMap<>();

    public static final List<String> DEFAULT_LAYOUT = QuickLayout.DEFAULT;

    static {
        // The default set.
        add("build_view", Items.SPYGLASS, mc -> PlacementView.INSTANCE.toggle(mc), true, null, () -> PlacementView.INSTANCE.active());
        add("easy_place", Items.BRICKS, mc -> EasyPlace.INSTANCE.toggle(), true, null, () -> EasyPlace.INSTANCE.enabled());
        add("plan", Items.CHEST, mc -> InventoryPlanner.INSTANCE.calculate(mc), true, mc -> !PlacementManager.INSTANCE.placements().isEmpty(), null);
        add("undo", Items.CLOCK, mc -> PlacementView.INSTANCE.undo(mc), true, null, null);
        add("menu", Items.BOOK, mc -> mc.gui.setScreen(new SlopmaticaMenuScreen(null)), true, null, null);
        add("materials", Items.PAPER, mc -> PlacementManager.INSTANCE.selected().ifPresent(p -> mc.gui.setScreen(new MaterialListScreen(null, p))), true,
            mc -> PlacementManager.INSTANCE.selected().isPresent(), null);
        // Optional ones, for the player to add.
        add("replace_block", Items.STONE_PICKAXE, mc -> com.sputnikboi.slopmatica.build.ReplaceBlock.INSTANCE.toggle(), false, null,
            () -> com.sputnikboi.slopmatica.build.ReplaceBlock.INSTANCE.enabled());
        add("load", Items.MAP, mc -> mc.gui.setScreen(new SchematicBrowserScreen(null, false)), false, null, null);
        add("placements", Items.ITEM_FRAME, mc -> mc.gui.setScreen(new PlacementsScreen(null)), false, null, null);
        add("plan_off", Items.STRUCTURE_VOID, mc -> InventoryPlanner.INSTANCE.turnOff(), false, mc -> InventoryPlanner.INSTANCE.plan() != null, null);
        add("split", Items.SHEARS, mc -> PlacementManager.INSTANCE.selected().ifPresent(p -> mc.gui.setScreen(new com.sputnikboi.slopmatica.gui.SplitScreen(null, p))), false,
            mc -> PlacementManager.INSTANCE.selected().isPresent(), null);
        add("plan_screen", Items.ENDER_CHEST, mc -> mc.gui.setScreen(new InventoryPlanScreen(null)), false, null, null);
        add("options", Items.COMPARATOR, mc -> mc.gui.setScreen(new SlopmaticaOptionsScreen(null)), false, null, null);
        add("keybinds", Items.TRIPWIRE_HOOK, mc -> mc.gui.setScreen(new SlopmaticaKeyBindsScreen(null)), false, null, null);
        add("spawn_check", Items.ZOMBIE_HEAD, mc -> SpawnCheck.INSTANCE.toggle(mc), false, null, () -> SpawnCheck.INSTANCE.active());
        add("reload_outlines", Items.RECOVERY_COMPASS, mc -> com.sputnikboi.slopmatica.render.ReloadOutlines.run(), false, null, null);
        add("hologram", Items.GLASS, mc -> HologramRenderer.INSTANCE.setHidden(!HologramRenderer.INSTANCE.hidden()), false, null,
            () -> !HologramRenderer.INSTANCE.hidden());
        add("layer_mode", Items.SANDSTONE_SLAB, mc -> {
            Layers.INSTANCE.cycleMode(Layers.here(mc));
            SlopmaticaActions.actionBar(com.sputnikboi.slopmatica.SlopmaticaKeys.layersMessage());
        }, false, null, () -> Layers.INSTANCE.mode() != Layers.Mode.ALL);
        add("layer_up", Items.LADDER, mc -> {
            Layers.INSTANCE.move(1);
            SlopmaticaActions.actionBar(com.sputnikboi.slopmatica.SlopmaticaKeys.layersMessage());
        }, false, mc -> Layers.INSTANCE.mode() != Layers.Mode.ALL, null);
        add("layer_down", Items.SCAFFOLDING, mc -> {
            Layers.INSTANCE.move(-1);
            SlopmaticaActions.actionBar(com.sputnikboi.slopmatica.SlopmaticaKeys.layersMessage());
        }, false, mc -> Layers.INSTANCE.mode() != Layers.Mode.ALL, null);
        add("layer_here", Items.COMPASS, mc -> {
            Layers.INSTANCE.layerHere(Layers.here(mc));
            SlopmaticaActions.actionBar(com.sputnikboi.slopmatica.SlopmaticaKeys.layersMessage());
        }, false, null, null);
        add("corner", Items.STONE_BUTTON, Selection.INSTANCE::setCorner, false, null, null);
        add("clear_selection", Items.BARRIER, mc -> {
            com.sputnikboi.slopmatica.view.UndoStack.INSTANCE.saveSelection();
            Selection.INSTANCE.clear();
        }, false, mc -> Selection.INSTANCE.box() != null, null);
        add("fit_selection", Items.SHEARS, mc -> PlacementView.INSTANCE.fitSelection(mc), false, mc -> Selection.INSTANCE.box() != null, null);
        add("copy", Items.WRITABLE_BOOK, mc -> Clipboard.INSTANCE.copy(mc), false, mc -> Selection.INSTANCE.box() != null, null);
        add("save_selection", Items.WRITTEN_BOOK, mc -> mc.gui.setScreen(new SaveSelectionScreen(null)), false, mc -> Selection.INSTANCE.box() != null, null);
        add("paste", Items.SLIME_BALL, mc -> Clipboard.INSTANCE.paste(mc), false, null, null);
        add("selection_tools", Items.BRUSH, mc -> mc.gui.setScreen(new com.sputnikboi.slopmatica.gui.SelectionToolsScreen(null)), false, null, null);
        add("next_selection_tool", Items.SPYGLASS, mc -> com.sputnikboi.slopmatica.gui.SelectionToolsScreen.nextTool(), false, null, null);
        add("selection_mode", Items.SHEARS, mc -> com.sputnikboi.slopmatica.gui.SelectionToolsScreen.nextMode(), false, null, null);
        add("lock_selection", Items.IRON_BARS, mc -> com.sputnikboi.slopmatica.build.SelectionLock.toggle(), false, null,
            com.sputnikboi.slopmatica.build.SelectionLock::enabled);
        add("mark_removal", Items.IRON_PICKAXE, mc -> com.sputnikboi.slopmatica.build.RemovalMarks.INSTANCE.toggleSelection(mc), false,
            mc -> Selection.INSTANCE.box() != null || com.sputnikboi.slopmatica.build.RemovalMarks.INSTANCE.count() > 0,
            () -> com.sputnikboi.slopmatica.build.RemovalMarks.INSTANCE.count() > 0);
        add("clear_removal", Items.MILK_BUCKET, mc -> com.sputnikboi.slopmatica.build.RemovalMarks.INSTANCE.clear(), false,
            mc -> com.sputnikboi.slopmatica.build.RemovalMarks.INSTANCE.count() > 0, null);
        add("storage_scan", Items.BARREL, mc -> {
            boolean on = !com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.on();
            com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE.setOn(on);
            SlopmaticaActions.actionBar(Component.translatable(on ? "slopmatica.storage.scanning.now_on" : "slopmatica.storage.scanning.now_off").withColor(SlopmaticaActions.ACCENT));
        }, false, null, com.sputnikboi.slopmatica.inventory.StorageScan.INSTANCE::on);
        add("stop_put_away", Items.BARRIER, mc -> com.sputnikboi.slopmatica.inventory.StorageHighlight.INSTANCE.off(), false,
            mc -> com.sputnikboi.slopmatica.inventory.StorageHighlight.INSTANCE.anyOn(), null);
        add("storage_screen", Items.CHEST_MINECART, mc -> mc.gui.setScreen(new com.sputnikboi.slopmatica.gui.StorageScanScreen(null)), false, null, null);
        if (Online.available()) {
            add("cloud_browser", Items.FILLED_MAP, mc -> mc.gui.setScreen(new SchematicBrowserScreen(null, true)), false, null, null);
            add("cloud", Items.PHANTOM_MEMBRANE, mc -> mc.gui.setScreen(Online.cloudScreen(null)), false, null, null);
            add("board_browser", Items.KNOWLEDGE_BOOK, mc -> mc.gui.setScreen(Online.boardBrowser(null)), false, null, null);
            add("bug_report", Items.SPIDER_EYE, mc -> mc.gui.setScreen(Online.bugReport(null)), false, null, null);
        }
    }

    /** The group each built-in action is listed under in the Quick Menu editor. */
    private static final Map<String, String> CATEGORY = new java.util.HashMap<>();

    static {
        for (String id : List.of("build_view", "easy_place", "replace_block", "paste", "undo", "hologram", "reload_outlines", "load", "placements", "materials", "plan", "plan_off", "plan_screen", "split")) {
            CATEGORY.put(id, "build");
        }
        for (String id : List.of("corner", "selection_tools", "next_selection_tool", "selection_mode", "copy", "save_selection", "fit_selection", "clear_selection",
            "mark_removal", "clear_removal", "lock_selection")) {
            CATEGORY.put(id, "selection");
        }
        for (String id : List.of("layer_mode", "layer_up", "layer_down", "layer_here", "spawn_check")) {
            CATEGORY.put(id, "view");
        }
        for (String id : List.of("storage_scan", "stop_put_away", "storage_screen")) {
            CATEGORY.put(id, "storage");
        }
        for (String id : List.of("menu", "options", "keybinds")) {
            CATEGORY.put(id, "menus");
        }
        for (String id : List.of("cloud_browser", "cloud", "board_browser", "bug_report")) {
            CATEGORY.put(id, "online");
        }
    }

    /** Its group in the editor ("build", "selection"...; "custom" for your own setting toggles). */
    public String category() {
        return id.startsWith(SettingToggle.PREFIX) ? "custom" : CATEGORY.getOrDefault(id, "other");
    }

    /** The built-in actions (no setting toggles). */
    public static List<QuickAction> builtIn() {
        return List.copyOf(BUILT_IN.values());
    }

    private static void add(String id, net.minecraft.world.item.Item icon, Consumer<Minecraft> run, boolean standard,
                            @Nullable Predicate<Minecraft> available, @Nullable Supplier<Boolean> state) {
        BUILT_IN.put(id, new QuickAction(id, () -> Component.translatable("slopmatica.quick." + id), () -> com.sputnikboi.slopmatica.gui.Icons.of(icon), run, standard, available, state));
    }

    /** Every action there is: the built-in ones and the player's setting toggles. */
    public static List<QuickAction> all() {
        List<QuickAction> out = new ArrayList<>(BUILT_IN.values());
        for (String id : SlopmaticaConfig.get().quickToggles) {
            QuickAction toggle = get(id);
            if (toggle != null) {
                out.add(toggle);
            }
        }
        return out;
    }

    public static @Nullable QuickAction get(@Nullable String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        if (id.startsWith(SettingToggle.PREFIX)) {
            SettingToggle toggle = SettingToggle.parse(id);
            return toggle == null ? null : toggle.action();
        }
        return BUILT_IN.get(id);
    }

    public boolean availableNow(Minecraft mc) {
        return available == null || available.test(mc);
    }

    /** Whether each action has a drawn icon ({@code textures/gui/sprites/quick/<id>.png}), looked up once. */
    private static final Map<String, Boolean> SPRITES = new java.util.concurrent.ConcurrentHashMap<>();

    /** Its 16x16 icon: a drawn one if the mod ships it, else the item. */
    public void drawIcon(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y) {
        // Setting toggles share one icon; their ids aren't resource paths.
        String name = id.startsWith(SettingToggle.PREFIX) ? "toggle" : id;
        net.minecraft.resources.Identifier sprite = net.minecraft.resources.Identifier.fromNamespaceAndPath("slopmatica", "quick/" + name);
        boolean drawn = SPRITES.computeIfAbsent(name, n -> Minecraft.getInstance().getResourceManager()
            .getResource(net.minecraft.resources.Identifier.fromNamespaceAndPath("slopmatica", "textures/gui/sprites/quick/" + n + ".png")).isPresent());
        if (drawn) {
            g.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite, x, y, 16, 16);
        } else {
            g.item(icon.get(), x, y);
        }
    }
}
