package com.sputnikboi.slopmatica.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.sputnikboi.slopmatica.build.PlacementBuilder;
import com.sputnikboi.slopmatica.schematic.SchematicFormats;
import com.sputnikboi.slopmatica.verify.BlockStatus;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * User options, stored as {@code config/slopmatica.json}. Keybinds are deliberately not here: they
 * live in vanilla's Controls screen and options.txt like every other key.
 */
public final class SlopmaticaConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("Slopmatica");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static SlopmaticaConfig instance;

    public float ghostOpacity = 0.65F;
    public boolean showGhosts = true;
    /** The whole hologram hidden (menu or key), as it was left. */
    public boolean hologramHidden = false;
    /** Ghost blocks drawn fully solid instead of see-through. */
    public boolean solidGhosts = false;
    /** Show the technical options (thickness, fading, formats, cloud address...). */
    public boolean showAdvanced = false;
    /** The welcome screen has been seen (finished or skipped), so it no longer opens by itself. */
    public boolean welcomeShown = false;
    /** This instance uses the shared folder's schematics (a "Shared" tab in the browser). */
    public boolean shareSchematics = false;
    /** This instance's settings follow the shared folder's (and changes here go there too). */
    public boolean shareSettings = false;
    /** A custom shared folder, or null for the default one every install checks. */
    public @org.jspecify.annotations.Nullable String sharedFolder;
    /** The cloud settings profile this instance follows (its id), or null. */
    public @org.jspecify.annotations.Nullable String cloudProfile;
    /** Changes here go to the cloud profile, and its changes come here. */
    public boolean cloudProfileSync = false;
    /** The "pick a settings profile" question was asked in this instance. */
    public boolean profilePromptShown = false;
    /** When the profile was last taken from the cloud (server time, seconds). */
    public long cloudProfilePulled = 0;
    /** The Quick Menu's nine slots: action ids, "" for empty. */
    public java.util.List<String> quickMenu = new java.util.ArrayList<>(com.sputnikboi.slopmatica.quick.QuickLayout.DEFAULT);
    public com.sputnikboi.slopmatica.quick.QuickMenu.Mode quickMode = com.sputnikboi.slopmatica.quick.QuickMenu.Mode.RELEASE;
    /**
     * Which Quick Menu defaults this file has had (2: wheel, hold to use; 3: 0.61 layouts). Missing from older files,
     * so it starts at 0 and the check on load moves them over once.
     */
    public int quickDefaults = 0;
    /** Close the Quick Menu after running an action (otherwise it stays open until its key is pressed again). */
    public boolean quickCloseAfterUse = false;
    /** What the Quick Menu key opens: the hotbar of actions or the action wheel. */
    public com.sputnikboi.slopmatica.quick.QuickMenu.Style quickStyle = com.sputnikboi.slopmatica.quick.QuickMenu.Style.WHEEL;
    /** The action wheel's pages, each {@link com.sputnikboi.slopmatica.quick.QuickLayout#WHEEL_SLOTS} action ids ("" for empty). */
    public java.util.List<java.util.List<String>> wheelPages = wheelDefault();
    /** Close the wheel after running an action. Actions that open a screen close it anyway. */
    public boolean wheelCloseAfterUse = true;
    /** Open the wheel on its first page each time (otherwise where you left it). */
    public boolean wheelResetPage = false;
    /** The wheel's size, percent (50-200). */
    public int wheelSize = 150;
    /** Setting toggles the player made, offered in the Quick Menu editor (ids, see SettingToggle). */
    public java.util.List<String> quickToggles = new java.util.ArrayList<>();
    /** Keys bound straight to actions: action id -> key name (key.keyboard.x). */
    public java.util.Map<String, String> quickKeys = new java.util.LinkedHashMap<>();
    /** Developer frame-time overlay (advanced settings). */
    public boolean devOverlay = false;
    /** Opted in to sending anonymous usage data to the Slopmatica cloud server. Off unless chosen. */
    public boolean telemetry = false;
    /** Outline colours, ARGB; null means the default. */
    public Integer colorMissing, colorMatch, colorVariant, colorWrong;
    /** The placement view detaches the camera; off keeps you in your body (no freecam). */
    public boolean viewFreecam = true;
    /** Which missing block Easy Place places first on a right click. */
    public EasyPlaceOrder easyPlaceOrder = EasyPlaceOrder.FURTHEST;
    /** Keys listed in vanilla's Controls screen; null means the default set (the main ones). */
    public java.util.Set<String> controlsKeys;
    /** Master switch for every outline, flipped by its hotkey; the per-status switches below stay as set. */
    public boolean showOutlines = true;
    public boolean outlineMissing = true;
    public boolean outlineMatch = true;
    public boolean outlineVariant = true;
    public boolean outlineWrong = true;
    /** Outline (in the Wrong Block colour) real blocks where the schematic has air. */
    public boolean outlineExtra = true;
    /** Missing blocks you carry the item for have outlines that pulse. */
    public boolean pulseCarried = true;
    /** Multiplier on {@code HologramRenderer.BASE_LINE_WIDTH}, half of vanilla's block outline. */
    public float outlineWidth = 1.0F;
    public boolean fadeOutlines = true;
    /** Top-right panel naming the schematic block under the crosshair and what is wrong with it. */
    public boolean blockInfo = true;
    /** Survival/adventure: getting hurt drops you out of the placement view, back to your body. */
    public boolean exitViewWhenHurt = true;
    /** The placement view's camera bumps into blocks instead of flying through them. */
    public boolean viewCollision = true;
    /** Right-clicking a missing ghost block places exactly that block (toggled with its key). */
    public boolean easyPlace = false;
    /** Easy Place may turn the player for a click to get a block's facing right (angle placement). */
    public boolean easyPlaceRotate = true;
    /** Easy Place may place blocks in mid-air, with nothing next to them (angel placement). */
    public boolean easyPlaceAngel = false;
    /** With Easy Place on, refuse normal placements that disagree with the schematic. */
    public boolean easyPlaceRestrict = true;
    /** With Easy Place on, refuse normal placements outside every schematic's area. */
    public boolean easyPlaceInsideOnly = true;
    /** Easy Place uses tools on blocks they turn into the schematic's (paths, stripped logs, copper stages and wax). */
    public boolean easyPlaceTools = true;
    /** Replace Block: blocks the player breaks are replaced with the offhand's block. One or the other with Easy Place. */
    public boolean replaceBlock = false;
    /** Replace Block leaves shulker boxes alone: a broken one isn't replaced, one in the offhand isn't placed. */
    public boolean replaceIgnoreShulkers = true;
    /** In a single-layer or up-to-layer view, move up a layer once every block in it is right. */
    public boolean autoLayer = true;
    /** Copy block entity data (chest contents, sign text) and entities (frames, armor stands), and paste them. */
    public boolean includeNbt = true;
    /** Copying saves the selection's air as structure void ("leave whatever is there") instead of "must be empty". */
    public boolean saveAirAsVoid = false;
    /** Fruitbowl members: download new Fruitbowl resource pack versions by themselves and switch to them. */
    public boolean fruitbowlPackAutoUpdate = false;
    /** How container sort orders items. */
    public SortOrder sortOrder = SortOrder.ITEM;
    /** The sort key also sorts your own inventory (off: it only sorts containers). */
    public boolean sortInventory = false;
    /** Record what's in each container the player opens (storage scan). */
    public boolean storageScan = false;
    /** Whether the storage scan counts the ender chest (off: it's usually kept apart from main storage). */
    public boolean storageScanEnderChest = false;
    /** Marked storage containers show their planned label as their title. */
    public boolean storageTitles = true;
    /** Custom grouping: the suggested grouping it starts from, groups renamed (suggested group id -> name), items moved (item id -> group name). */
    public StorageGrouping storageCustomBase = StorageGrouping.TYPE;
    public java.util.Map<String, String> storageCustomNames = new java.util.LinkedHashMap<>();
    public java.util.Map<String, String> storageCustomItems = new java.util.LinkedHashMap<>();
    /** Marked storage containers show their planned label floating above them. */
    public boolean storageFloatingLabels = false;
    /** While scanning, holding Shift over an item adds its storage group (and where it goes) to the tooltip. */
    public boolean storageTooltip = true;
    /** How the storage scan screen groups items. */
    public StorageGrouping storageGrouping = StorageGrouping.USE;
    /** Where the Fruitbowl pack is published (its site's /api/pack/info). */
    public String fruitbowlPackSite = "https://fruitbowl.gay";
    /** The file format copies are saved in. */
    public SchematicFormats copyFormat = SchematicFormats.SLOPMATIC;
    public CornerMode cornerMode = CornerMode.DYNAMIC;
    /** What the selection key does (box corners, sphere, brush...). */
    public com.sputnikboi.slopmatica.build.SelectionTool selectionTool = com.sputnikboi.slopmatica.build.SelectionTool.BOX;
    /** Whether a new selection shape replaces the selection, adds to it or is cut out of it. */
    public com.sputnikboi.slopmatica.build.SelectionTool.Mode selectionMode = com.sputnikboi.slopmatica.build.SelectionTool.Mode.REPLACE;
    /** The tools (by name) that only take surface blocks: solid ones with a side open to air. */
    public java.util.Set<String> surfaceTools = new java.util.LinkedHashSet<>(java.util.List.of("BRUSH"));
    /** The brush's radius in blocks (0 is one block). */
    /** Lock to Selection: only break, place and use blocks inside the selection. */
    public boolean lockToSelection = false;
    /** Lock to Selection also stops doors, trapdoors, fence gates, levers, buttons and the like outside the selection. */
    public boolean lockInteractables = false;
    /** Lock to Selection also stops containers and tool stations outside the selection from opening. */
    public boolean lockContainers = false;
    public int brushRadius = 2;
    public com.sputnikboi.slopmatica.build.SelectionTool.BrushShape brushShape = com.sputnikboi.slopmatica.build.SelectionTool.BrushShape.SPHERE;
    /** Magic select only takes blocks in exactly the same state (stairs facing the same way...), not just the same block. */
    public boolean magicExact = false;
    /** Don't warn when a placement differs from what its schematic recommends (biome, position...). */
    public boolean ignoreRecommendations = false;
    /** What pasting into the world may overwrite. */
    public PlacementBuilder.Replace pasteReplace = PlacementBuilder.Replace.NONE;
    /**
     * How far blue and green outlines reach before fading, as a percentage like Minecraft's
     * Entity Distance: 100% fades from 24 to 48 blocks, 200% from 48 to 96.
     */
    public int outlineDistance = 100;

    // Inventory plan (see InventoryPlanner).
    public com.sputnikboi.slopmatica.plan.InventoryPlanner.Scope planScope = com.sputnikboi.slopmatica.plan.InventoryPlanner.Scope.NEXT_BOTTOM_UP;
    /** Use every free inventory slot; off uses {@link #planSlots} instead. */
    public boolean planAutoSlots = true;
    public int planSlots = 27;
    /** New shulker boxes to fill: up to 27 carried plus 26 in the ender chest, unless unlimited. */
    public int planShulkers = 0;
    public boolean planUnlimitedShulkers = false;
    /** Also fill empty slots of shulker boxes already carried. */
    public boolean planUseCarriedShulkers = false;
    /** Count carried items whatever their data (names, enchantments...); off counts only plain ones. */
    public boolean planIgnoreNbt = true;
    /** Bring the plain block for stripped wood (plus an axe) and waxed copper (plus honeycomb). */
    public boolean planVariants = false;
    public com.sputnikboi.slopmatica.plan.InventoryPlanner.Sort planSort = com.sputnikboi.slopmatica.plan.InventoryPlanner.Sort.NEXT;
    /** Item ids left out of the plan. */
    public java.util.Set<String> planIgnored = new java.util.LinkedHashSet<>();
    /** Bring this much more (percent of the amount, plus a flat number) of each item the plan needs more than {@link #planExtraOver} of. */
    public int planExtraPercent = 0;
    public int planExtraFlat = 0;
    public int planExtraOver = 0;
    /** Forget the plan when leaving a world (otherwise it lasts until the game closes). */
    public boolean planForgetOnLeave = false;
    /** The list beside the inventory: what doesn't fit, ender chest boxes, tools. */
    public boolean planSideList = true;
    /** Ghost items in empty inventory slots and container highlights. */
    public boolean planShowInInventory = true;

    /** Settings that belong to one instance: never copied by shared folders or cloud profiles. */
    public static java.util.List<java.util.List<String>> wheelDefault() {
        java.util.List<java.util.List<String>> pages = new java.util.ArrayList<>();
        com.sputnikboi.slopmatica.quick.QuickLayout.WHEEL_DEFAULT.forEach(page -> pages.add(new java.util.ArrayList<>(page)));
        return pages;
    }

    public static final java.util.Set<String> INSTANCE_ONLY = java.util.Set.of("shareSchematics", "shareSettings", "sharedFolder", "welcomeShown",
        "cloudProfile", "cloudProfileSync", "profilePromptShown", "cloudProfilePulled");

    /** These settings as JSON, without the instance-only ones: what a shared copy or profile holds. */
    public com.google.gson.JsonObject shareableJson() {
        com.google.gson.JsonObject json = GSON.toJsonTree(this).getAsJsonObject();
        INSTANCE_ONLY.forEach(json::remove);
        return json;
    }

    /** Takes shared settings (from a shared folder or a profile), keeping this instance's own choices. */
    public void applyShared(com.google.gson.JsonObject shared) {
        com.google.gson.JsonObject merged = GSON.toJsonTree(this).getAsJsonObject();
        for (var e : shared.entrySet()) {
            if (!INSTANCE_ONLY.contains(e.getKey())) {
                merged.add(e.getKey(), e.getValue());
            }
        }
        SlopmaticaConfig loaded = GSON.fromJson(merged, SlopmaticaConfig.class).sanitized();
        try {
            for (var field : SlopmaticaConfig.class.getFields()) {
                if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    field.set(this, field.get(loaded));
                }
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    public static SlopmaticaConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    /** Where the corner key puts a selection corner. */
    public enum CornerMode {
        /** The block you look at, or your feet when you look at nothing. */
        DYNAMIC,
        /** Only the block you look at. */
        LOOK,
        /** Always where you stand. */
        FEET
    }

    /** Which missing ghost on the crosshair line Easy Place places (it never places off the line). */
    public enum StorageGrouping {
        USE,
        TYPE,
        MATERIAL,
        COLOR,
        CUSTOM
    }

    public enum SortOrder {
        ITEM,
        NAME,
        COLOR
    }

    public enum EasyPlaceOrder {
        /** The furthest one first, so blocks placed nearby never get in the way of ones further off. */
        FURTHEST,
        NEAREST
    }

    /** Where outline fading starts, in blocks. */
    public float fadeStartBlocks() {
        return 24 * outlineDistance / 100.0F;
    }

    /** Where outlines are gone, in blocks. */
    public float fadeEndBlocks() {
        return 48 * outlineDistance / 100.0F;
    }

    /** Solid view draws ghosts at full opacity, whatever the opacity slider says. */
    public float effectiveGhostOpacity() {
        return solidGhosts ? 1.0F : ghostOpacity;
    }

    public int colorFor(BlockStatus status) {
        Integer custom = switch (status) {
            case MISSING -> colorMissing;
            case MATCH -> colorMatch;
            case VARIANT -> colorVariant;
            case WRONG -> colorWrong;
        };
        return custom != null ? custom | 0xFF000000 : status.defaultColor();
    }

    public void setColor(BlockStatus status, @org.jspecify.annotations.Nullable Integer argb) {
        switch (status) {
            case MISSING -> colorMissing = argb;
            case MATCH -> colorMatch = argb;
            case VARIANT -> colorVariant = argb;
            case WRONG -> colorWrong = argb;
        }
    }

    public boolean showsOutline(BlockStatus status) {
        return switch (status) {
            case MISSING -> outlineMissing;
            case MATCH -> outlineMatch;
            case VARIANT -> outlineVariant;
            case WRONG -> outlineWrong;
        };
    }

    public void save() {
        Path file = path();
        try {
            Files.createDirectories(file.getParent());
            // Beside it first: a crash halfway through must not cost every setting.
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (Writer writer = Files.newBufferedWriter(tmp)) {
                GSON.toJson(this, writer);
            }
            try {
                Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("Could not save {}", file, e);
        }
        if (shareSettings) {
            com.sputnikboi.slopmatica.share.SharedFolder.push(this);
        }
        if (cloudProfileSync && cloudProfile != null) {
            com.sputnikboi.slopmatica.online.Online.settingsSaved();
        }
    }

    /** Copies a file that can't be read to {@code <name>.bad}, before a new one is saved over it. */
    public static void keepBad(Path file) {
        try {
            Files.copy(file, file.resolveSibling(file.getFileName() + ".bad"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOGGER.warn("Could not keep a copy of {}", file, e);
        }
    }

    private static SlopmaticaConfig load() {
        Path file = path();
        if (Files.isRegularFile(file)) {
            try (Reader reader = Files.newBufferedReader(file)) {
                SlopmaticaConfig config = GSON.fromJson(reader, SlopmaticaConfig.class);
                if (config != null) {
                    if (config.shareSettings) {
                        // Another instance may have changed the shared settings since this one last ran.
                        com.sputnikboi.slopmatica.share.SharedFolder.pull(config);
                    }
                    return config.sanitized();
                }
            } catch (IOException | JsonParseException e) {
                LOGGER.error("Could not read {}; using defaults", file, e);
                keepBad(file);
            }
        }
        return new SlopmaticaConfig();
    }

    private SlopmaticaConfig sanitized() {
        ghostOpacity = Math.clamp(ghostOpacity, 0.05F, 1.0F);
        outlineWidth = Math.clamp(outlineWidth, 0.01F, 4.0F);
        outlineDistance = Math.clamp(outlineDistance, 25, 500);
        if (easyPlaceOrder == null) {
            easyPlaceOrder = EasyPlaceOrder.FURTHEST;
        }
        replaceBlock &= !easyPlace; // one or the other
        if (copyFormat == null) {
            copyFormat = SchematicFormats.SLOPMATIC;
        }
        if (quickMenu == null || quickMenu.size() != 9) {
            quickMenu = new java.util.ArrayList<>(com.sputnikboi.slopmatica.quick.QuickLayout.DEFAULT);
        }
        if (quickStyle == null) {
            quickStyle = com.sputnikboi.slopmatica.quick.QuickMenu.Style.WHEEL;
        }
        if (quickDefaults < 2) {
            // Settings from before the wheel became the default: still at the old defaults means
            // never chosen, so they move to the new ones; a choice that was made is kept.
            if (quickStyle == com.sputnikboi.slopmatica.quick.QuickMenu.Style.HOTBAR && quickMode != com.sputnikboi.slopmatica.quick.QuickMenu.Mode.RELEASE) {
                quickStyle = com.sputnikboi.slopmatica.quick.QuickMenu.Style.WHEEL;
                quickMode = com.sputnikboi.slopmatica.quick.QuickMenu.Mode.RELEASE;
            }
            quickDefaults = 2;
        }
        if (quickDefaults < 3) {
            // 0.61's defaults: layouts still as they came move to the new ones; ones the player made are kept.
            if (com.sputnikboi.slopmatica.quick.QuickLayout.OLD_WHEEL_DEFAULT.equals(wheelPages)) {
                wheelPages = wheelDefault();
            }
            if (com.sputnikboi.slopmatica.quick.QuickLayout.OLD_DEFAULT.equals(quickMenu)) {
                quickMenu = new java.util.ArrayList<>(com.sputnikboi.slopmatica.quick.QuickLayout.DEFAULT);
            }
            quickDefaults = 3;
        }
        if (wheelPages == null || wheelPages.isEmpty() || wheelPages.stream().anyMatch(page -> page == null || page.size() != com.sputnikboi.slopmatica.quick.QuickLayout.WHEEL_SLOTS)) {
            wheelPages = wheelDefault();
        }
        if (quickMode == null) {
            quickMode = com.sputnikboi.slopmatica.quick.QuickMenu.Mode.RELEASE;
        }
        if (quickToggles == null) {
            quickToggles = new java.util.ArrayList<>();
        }
        if (quickKeys == null) {
            quickKeys = new java.util.LinkedHashMap<>();
        }
        if (cornerMode == null) {
            cornerMode = CornerMode.DYNAMIC;
        }
        if (selectionTool == null) {
            selectionTool = com.sputnikboi.slopmatica.build.SelectionTool.BOX;
        }
        if (selectionMode == null) {
            selectionMode = com.sputnikboi.slopmatica.build.SelectionTool.Mode.REPLACE;
        }
        if (surfaceTools == null) {
            surfaceTools = new java.util.LinkedHashSet<>(java.util.List.of("BRUSH"));
        }
        if (brushShape == null) {
            brushShape = com.sputnikboi.slopmatica.build.SelectionTool.BrushShape.SPHERE;
        }
        brushRadius = Math.clamp(brushRadius, 0, 16);
        if (pasteReplace == null) {
            pasteReplace = PlacementBuilder.Replace.NONE;
        }
        if (planScope == null) {
            planScope = com.sputnikboi.slopmatica.plan.InventoryPlanner.Scope.NEXT_BOTTOM_UP;
        }
        if (planSort == null) {
            planSort = com.sputnikboi.slopmatica.plan.InventoryPlanner.Sort.NEXT;
        }
        if (planIgnored == null) {
            planIgnored = new java.util.LinkedHashSet<>();
        }
        planSlots = Math.clamp(planSlots, 1, 36);
        planExtraPercent = Math.clamp(planExtraPercent, 0, 100);
        planExtraFlat = Math.clamp(planExtraFlat, 0, 64);
        planExtraOver = Math.clamp(planExtraOver, 0, 1728);
        planShulkers = Math.clamp(planShulkers, 0, planUnlimitedShulkers ? 200 : 53);
        return this;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("slopmatica.json");
    }
}
