package com.sputnikboi.slopmatica.inventory;

import com.sputnikboi.slopmatica.config.SlopmaticaConfig;
import com.sputnikboi.slopmatica.config.SlopmaticaConfig.StorageGrouping;
import org.jspecify.annotations.Nullable;

/** Edits to the player's own storage grouping (see {@link StorageGroups}). Editing any suggested grouping starts a custom one from it. */
public final class CustomGrouping {
    private CustomGrouping() {
    }

    /** Switches to the custom grouping, starting from the one shown if it isn't custom already. */
    public static void ensure() {
        SlopmaticaConfig c = SlopmaticaConfig.get();
        if (c.storageGrouping != StorageGrouping.CUSTOM) {
            if (c.storageCustomBase != c.storageGrouping) {
                c.storageCustomNames.clear(); // Renames name the old suggestion's groups: no use with a new one.
            }
            c.storageCustomBase = c.storageGrouping;
            c.storageGrouping = StorageGrouping.CUSTOM;
        }
    }

    /** Renames a group (to another group's name: merges them). A blank name goes back to the suggested name. */
    public static void rename(StorageGroups.Group group, String name) {
        ensure();
        StorageScan.INSTANCE.regroup(java.util.List.of(group));
        SlopmaticaConfig c = SlopmaticaConfig.get();
        String old = group.name().getString();
        String now = name.strip();
        if (!now.isEmpty()) {
            c.storageCustomItems.replaceAll((id, g) -> g.equalsIgnoreCase(old) ? now : g);
        }
        for (String id : group.from()) {
            if (now.isEmpty()) {
                c.storageCustomNames.remove(id);
            } else {
                c.storageCustomNames.put(id, now);
            }
        }
        if (group.from().isEmpty() && !now.isEmpty()) {
            StorageScan.INSTANCE.regroup(group.id(), "custom:" + now.toLowerCase(java.util.Locale.ROOT));
        }
        done(c);
    }

    /** Moves an item to the named group (a new one if no group has that name); null: back to its suggested group. */
    public static void move(String itemId, @Nullable String group) {
        ensure();
        SlopmaticaConfig c = SlopmaticaConfig.get();
        if (group == null || group.isBlank()) {
            c.storageCustomItems.remove(itemId);
        } else {
            c.storageCustomItems.put(itemId, group.strip());
        }
        done(c);
    }

    public static boolean moved(String itemId) {
        return SlopmaticaConfig.get().storageCustomItems.containsKey(itemId);
    }

    public static void setBase(StorageGrouping base) {
        SlopmaticaConfig c = SlopmaticaConfig.get();
        if (base != c.storageCustomBase) {
            c.storageCustomNames.clear();
            c.storageCustomBase = base;
        }
        done(c);
    }

    /** Forgets every rename and move. */
    public static void reset() {
        SlopmaticaConfig c = SlopmaticaConfig.get();
        StorageScan.INSTANCE.regroup(StorageScan.INSTANCE.plan(net.minecraft.client.Minecraft.getInstance()).groups());
        c.storageCustomNames.clear();
        c.storageCustomItems.clear();
        done(c);
    }

    private static void done(SlopmaticaConfig c) {
        c.save();
        StorageScan.INSTANCE.changed();
    }
}
