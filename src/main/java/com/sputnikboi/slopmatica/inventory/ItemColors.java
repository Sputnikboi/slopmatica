package com.sputnikboi.slopmatica.inventory;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;

/** An item's colour for sorting: its dye colour if its name has one, else its texture's average, else its block's map colour. */
public final class ItemColors {
    private static final Map<Item, Integer> CACHE = new HashMap<>();
    private static Object cachedFor;

    private ItemColors() {
    }

    public static int of(Minecraft mc, Item item) {
        if (cachedFor != mc.getResourceManager()) { // Resource packs changed: textures may have too.
            CACHE.clear();
            cachedFor = mc.getResourceManager();
        }
        return CACHE.computeIfAbsent(item, i -> find(mc, i));
    }

    private static int find(Minecraft mc, Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        DyeColor dye = dyeIn(id.getPath());
        if (dye != null) {
            return com.sputnikboi.slopmatica.mc.Mc.dyeColor(dye) & 0xFFFFFF; // Keeps every red thing with every other red thing.
        }
        for (String folder : new String[] {"item", "block"}) {
            int rgb = texture(mc, Identifier.fromNamespaceAndPath(id.getNamespace(), "textures/" + folder + "/" + id.getPath() + ".png"));
            if (rgb != ColorKey.UNKNOWN) {
                return rgb;
            }
        }
        if (item instanceof BlockItem block) {
            return block.getBlock().defaultMapColor().col;
        }
        return ColorKey.UNKNOWN;
    }

    /** The dye colour named in an id like light_blue_wool or white_shulker_box (longest name wins). */
    static DyeColor dyeIn(String path) {
        DyeColor best = null;
        for (DyeColor c : DyeColor.values()) {
            String n = c.getName();
            boolean named = path.equals(n) || path.startsWith(n + "_") || path.endsWith("_" + n) || path.contains("_" + n + "_");
            if (named && (best == null || n.length() > best.getName().length())) {
                best = c;
            }
        }
        return best;
    }

    private static int texture(Minecraft mc, Identifier file) {
        Optional<Resource> res = mc.getResourceManager().getResource(file);
        if (res.isEmpty()) {
            return ColorKey.UNKNOWN;
        }
        try (InputStream in = res.get().open()) {
            BufferedImage img = ImageIO.read(in);
            if (img == null) {
                return ColorKey.UNKNOWN;
            }
            int w = img.getWidth(), h = Math.min(img.getHeight(), w); // Animated strips: first frame.
            return ColorKey.dominant(img.getRGB(0, 0, w, h, null, 0, w));
        } catch (Exception e) {
            return ColorKey.UNKNOWN;
        }
    }
}
