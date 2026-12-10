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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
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

    /** One scanned container. items: item id to count. pos is null for the ender chest (it's the same everywhere). */
    public record Box(String dim, @Nullable List<Integer> pos, String label, int slots, Map<String, Integer> items) {
    }

    private static final String ENDER = "ender";
    private Map<String, Box> boxes = new LinkedHashMap<>();
    private @Nullable Path loadedFile;
    private @Nullable String openKey;
    private @Nullable Box openBox;
    private @Nullable Object openScreen;
    /** The block the player last right-clicked, and when: a container screen opening soon after belongs to it. */
    private @Nullable BlockPos lastUsed;
    private long lastUsedAt;

    private StorageScan() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof AbstractContainerScreen<?>) {
                if (screen != INSTANCE.openScreen) { // Resizing re-inits the same screen: keep tracking it.
                    INSTANCE.openScreen = screen;
                    INSTANCE.opened(mc, screen.getTitle());
                }
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(INSTANCE::tick);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                INSTANCE.lastUsed = hit.getBlockPos();
                INSTANCE.lastUsedAt = System.currentTimeMillis();
            }
            return InteractionResult.PASS;
        });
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
        save();
    }

    /** A container screen opened: remember which block it belongs to (the one the player is looking at). */
    private void opened(Minecraft mc, Component title) {
        openKey = null;
        openBox = null;
        if (!on() || mc.level == null) {
            return;
        }
        BlockPos pos = lastUsed != null && System.currentTimeMillis() - lastUsedAt < 3000 ? lastUsed
            : mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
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
            openBox = new Box("", null, title.getString(), 0, Map.of());
            return;
        }
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
            if (other.compareTo(pos) < 0) {
                pos = other; // Either half of a double chest is the same box.
            }
        }
        openKey = dim + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
        openBox = new Box(dim, List.of(pos.getX(), pos.getY(), pos.getZ()), title.getString(), 0, Map.of());
    }

    /** While a scanned container is open, keep its record in step with what's in it. */
    private void tick(Minecraft mc) {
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
        Box now = new Box(openBox.dim(), openBox.pos(), openBox.label(), slots, items);
        Box before = boxes.get(openKey);
        if (Objects.equals(before, now)) {
            return;
        }
        boxes.put(openKey, now);
        save();
        if (before == null && mc.player != null) {
            mc.player.sendOverlayMessage(Component.translatable("slopmatica.storage.scanned", boxes.size()));
        }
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
        if (file == null || !Files.isRegularFile(file)) {
            return;
        }
        try {
            Map<String, Box> read = GSON.fromJson(Files.readString(file), new TypeToken<LinkedHashMap<String, Box>>() { }.getType());
            if (read != null) {
                boxes = read;
            }
        } catch (Exception e) {
            LOGGER.warn("Couldn't read the storage scan {}", file, e);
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
            Files.writeString(tmp, GSON.toJson(boxes));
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
