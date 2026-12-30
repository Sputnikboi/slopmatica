package com.sputnikboi.slopmatica.placement;

import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sputnikboi.slopmatica.SlopmaticaActions;
import com.sputnikboi.slopmatica.schematic.Schematic;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.storage.LevelResource;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps each world's placements across relogs and crashes: {@code <gamedir>/slopmatica/placements/
 * <world>.json}, one file per singleplayer save or server address. Written within a second of any
 * change (atomically, so a crash mid-write can't leave half a file), and read back on joining.
 *
 * <p>The file records which schematic file each placement came from, so it only stays valid
 * while that file exists. Entries whose file is missing, or still loading, are carried over
 * unchanged on every save, so a temporarily missing file doesn't lose the placement.
 */
public final class PlacementStore {
    public static final PlacementStore INSTANCE = new PlacementStore();

    private static final Logger LOGGER = LoggerFactory.getLogger("Slopmatica");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long SAVE_DELAY_MS = 1000;

    private @Nullable Path file;
    /** Saved entries not (yet) backed by a live placement: loading, or their schematic is missing. */
    private final List<JsonObject> pending = new ArrayList<>();
    /** Those of {@link #pending} whose file couldn't be read, and how many are still being read. */
    private final List<JsonObject> failed = new ArrayList<>();
    private int loading;
    private boolean dirty;
    private long dirtySince;
    /** Set while restoring, so the placements being re-added don't each trigger a save. */
    private boolean restoring;

    private PlacementStore() {
    }

    public void onJoin(Minecraft mc) {
        file = storeFile(mc);
        pending.clear();
        failed.clear();
        loading = 0;
        PlacementManager.INSTANCE.clear();
        dirty = false;
        if (file == null || !Files.isRegularFile(file)) {
            return;
        }
        JsonArray entries;
        try {
            entries = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("placements");
        } catch (IOException | RuntimeException e) {
            LOGGER.error("Could not read {}", file, e);
            com.sputnikboi.slopmatica.config.SlopmaticaConfig.keepBad(file);
            return;
        }
        for (JsonElement element : entries) {
            if (element.isJsonObject()) {
                restore(element.getAsJsonObject());
            }
        }
        reportFailed(); // All of them, if none could even be started on.
    }

    /** One message for every build that couldn't be restored, once the last one is done loading. */
    private void reportFailed() {
        if (loading > 0 || failed.isEmpty()) {
            return;
        }
        String names = String.join(", ", failed.stream().limit(5).map(PlacementStore::nameOf).toList()) + (failed.size() > 5 ? ", …" : "");
        SlopmaticaActions.chat(Component.translatable("slopmatica.placements.not_restored", failed.size(), names).withColor(SlopmaticaActions.ERROR));
    }

    private static String nameOf(JsonObject entry) {
        try {
            return entry.get("name").getAsString();
        } catch (RuntimeException e) {
            return "?";
        }
    }

    /** A saved placement whose schematic file is missing or unreadable. */
    public record Missing(String name, String file, JsonObject entry) {
    }

    /** Placements waiting for their file to come back, for the list of loaded ones. */
    public List<Missing> missing() {
        return failed.stream().filter(pending::contains).map(e -> new Missing(nameOf(e), e.has("file") ? e.get("file").getAsString() : "?", e)).toList();
    }

    /** Stops keeping a placement whose file is gone. */
    public void forget(Missing missing) {
        failed.remove(missing.entry());
        pending.remove(missing.entry());
        saveNow();
    }

    public void onDisconnect() {
        saveNow();
        file = null;
        pending.clear();
        failed.clear();
        restoring = true;
        PlacementManager.INSTANCE.clear();
        restoring = false;
    }

    /** PlacementManager listener: something changed, save soon. */
    public void markDirty() {
        if (file != null && !restoring && !dirty) {
            dirty = true;
            dirtySince = Util.getMillis();
        }
    }

    public void tick() {
        if (dirty && Util.getMillis() - dirtySince >= SAVE_DELAY_MS) {
            saveNow();
        }
    }

    private void restore(JsonObject entry) {
        Path source;
        try {
            source = resolve(entry.get("file").getAsString());
        } catch (RuntimeException e) {
            pending.add(entry);
            failed.add(entry);
            return;
        }
        pending.add(entry);
        loading++;
        CompletableFuture.supplyAsync(() -> {
            try {
                return Schematic.load(source);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, Util.ioPool()).whenCompleteAsync((schematic, error) -> {
            if (pending.stream().noneMatch(e -> e == entry)) {
                return; // Left the world meanwhile.
            }
            loading--;
            if (error != null) {
                // Keep the entry so it comes back once the file does.
                LOGGER.warn("Placement {} not restored: {} ({})", nameOf(entry), source, error.getCause() != null ? error.getCause().getMessage() : error.getMessage());
                failed.add(entry);
                reportFailed();
                return;
            }
            pending.remove(entry);
            JsonArray o = entry.getAsJsonArray("origin");
            restoring = true;
            Placement before = PlacementManager.INSTANCE.selected().orElse(null);
            try {
                Placement p = PlacementManager.INSTANCE.add(schematic, new BlockPos(o.get(0).getAsInt(), o.get(1).getAsInt(), o.get(2).getAsInt()),
                    entry.get("dimension").getAsString());
                p.setRotation(Rotation.valueOf(entry.get("rotation").getAsString()));
                p.setMirror(Mirror.valueOf(entry.get("mirror").getAsString()));
                p.setVisible(!entry.has("visible") || entry.get("visible").getAsBoolean());
                if (entry.has("crop") && entry.get("crop").isJsonArray()) {
                    JsonArray c = entry.getAsJsonArray("crop");
                    p.setCrop(new BoundingBox(c.get(0).getAsInt(), c.get(1).getAsInt(), c.get(2).getAsInt(), c.get(3).getAsInt(), c.get(4).getAsInt(), c.get(5).getAsInt()));
                }
                p.setSelectedMaterials(items(entry, "selectedMaterials"));
                p.ignoreWarnings = entry.has("ignoreWarnings") && entry.get("ignoreWarnings").getAsBoolean();
                p.setIgnoredMaterials(items(entry, "ignoredMaterials"));
                p.setHiddenMaterials(items(entry, "hiddenMaterials"));
                p.setIgnoreAir(entry.has("ignoreAir") && entry.get("ignoreAir").getAsBoolean());
                if (entry.has("panel") && entry.get("panel").isJsonObject()) {
                    JsonObject panel = entry.getAsJsonObject("panel");
                    p.panelOpen = panel.has("open") && panel.get("open").getAsBoolean();
                    p.panelPinned = panel.has("pinned") && panel.get("pinned").getAsBoolean();
                    p.panelX = panel.has("x") ? panel.get("x").getAsInt() : -1;
                    p.panelY = panel.has("y") ? panel.get("y").getAsInt() : -1;
                }
                // add() selects the new placement; keep the saved selection instead.
                if (before != null && !(entry.has("selected") && entry.get("selected").getAsBoolean())) {
                    PlacementManager.INSTANCE.select(before);
                }
                PlacementManager.INSTANCE.changed();
            } catch (RuntimeException e) {
                LOGGER.error("Bad placement entry {}", entry, e);
                pending.add(entry);
            } finally {
                restoring = false;
            }
            reportFailed();
        }, Minecraft.getInstance());
    }

    private void saveNow() {
        dirty = false;
        if (file == null) {
            return;
        }
        JsonArray entries = new JsonArray();
        Placement selected = PlacementManager.INSTANCE.selected().orElse(null);
        for (Placement p : PlacementManager.INSTANCE.placements()) {
            if (com.sputnikboi.slopmatica.dev.StressTest.INSTANCE.isTest(p)) {
                continue; // Developer test builds are throwaway.
            }
            Placement.Transform t = p.transform();
            JsonObject e = new JsonObject();
            e.addProperty("name", p.name());
            e.addProperty("file", relativize(p.schematic().source()));
            e.addProperty("dimension", p.dimension());
            JsonArray origin = new JsonArray();
            origin.add(t.origin().getX());
            origin.add(t.origin().getY());
            origin.add(t.origin().getZ());
            e.add("origin", origin);
            e.addProperty("rotation", t.rotation().name());
            e.addProperty("mirror", t.mirror().name());
            e.addProperty("visible", p.visible());
            e.addProperty("selected", p == selected);
            BoundingBox crop = p.crop();
            if (crop != null) {
                JsonArray c = new JsonArray();
                for (int v : new int[] {crop.minX(), crop.minY(), crop.minZ(), crop.maxX(), crop.maxY(), crop.maxZ()}) {
                    c.add(v);
                }
                e.add("crop", c);
            }
            e.add("selectedMaterials", items(p.selectedMaterials()));
            e.addProperty("ignoreWarnings", p.ignoreWarnings);
            e.add("ignoredMaterials", items(p.ignoredMaterials()));
            e.add("hiddenMaterials", items(p.hiddenMaterials()));
            e.addProperty("ignoreAir", p.ignoreAir());
            JsonObject panel = new JsonObject();
            panel.addProperty("open", p.panelOpen);
            panel.addProperty("pinned", p.panelPinned);
            panel.addProperty("x", p.panelX);
            panel.addProperty("y", p.panelY);
            e.add("panel", panel);
            entries.add(e);
        }
        pending.forEach(entries::add);
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        root.add("placements", entries);
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.error("Could not save placements to {}", file, e);
        }
    }

    private static JsonArray items(Set<Item> items) {
        JsonArray out = new JsonArray();
        items.forEach(item -> out.add(BuiltInRegistries.ITEM.getKey(item).toString()));
        return out;
    }

    /** Item ids from a saved list; unknown ids (a removed mod) are dropped. */
    private static Set<Item> items(JsonObject entry, String key) {
        Set<Item> out = new LinkedHashSet<>();
        if (entry.has(key) && entry.get(key).isJsonArray()) {
            for (JsonElement id : entry.getAsJsonArray(key)) {
                Identifier parsed = Identifier.tryParse(id.getAsString());
                if (parsed != null) {
                    BuiltInRegistries.ITEM.getOptional(parsed).ifPresent(out::add);
                }
            }
        }
        return out;
    }

    /** Inside the schematics folder, stored relative to it so the save survives moving the instance. */
    private static String relativize(Path source) {
        Path root = SlopmaticaActions.schematicsDir().toAbsolutePath().normalize();
        Path abs = source.toAbsolutePath().normalize();
        return abs.startsWith(root) ? root.relativize(abs).toString().replace('\\', '/') : abs.toString();
    }

    private static Path resolve(String stored) {
        Path p = Path.of(stored);
        return p.isAbsolute() ? p : SlopmaticaActions.schematicsDir().resolve(stored);
    }

    private static @Nullable Path storeFile(Minecraft mc) {
        return storeFile(mc, "placements");
    }

    /** This world's or server's file in {@code slopmatica/<folder>/}, or null when in neither. */
    public static @Nullable Path storeFile(Minecraft mc, String folder) {
        String key;
        IntegratedServer server = mc.getSingleplayerServer();
        ServerData data = mc.getCurrentServer();
        if (server != null) {
            Path world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            key = "singleplayer-" + world.getFileName();
        } else if (data != null) {
            key = "server-" + data.ip;
        } else {
            return null;
        }
        String safe = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "_");
        Path dir = mc.gameDirectory.toPath().resolve("slopmatica").resolve(folder);
        if (key.chars().allMatch(c -> c < 128)) {
            return dir.resolve(safe + ".json");
        }
        // Names in other alphabets all come out as "_", so tell those worlds apart by a hash of the full name.
        Path own = dir.resolve(safe + "-" + Integer.toHexString(key.hashCode()) + ".json"), shared = dir.resolve(safe + ".json");
        if (!Files.exists(own) && Files.exists(shared)) {
            try {
                Files.copy(shared, own); // From before the hash: whichever world it was, nothing gets lost.
            } catch (IOException e) {
                LOGGER.warn("Could not copy {}", shared, e);
                return shared;
            }
        }
        return own;
    }
}
