package com.sputnikboi.slopmatica.inventory;

import java.util.List;

/** What an item is made of, guessed from its id (works for most vanilla items and many modded ones). Pure. */
public final class Materials {
    /** A group and the words in an id that put an item in it. Checked in order: the first match wins. */
    public enum Group {
        SPAWN_EGGS("spawn_egg"),
        NETHERITE("netherite", "ancient_debris"),
        REDSTONE("redstone", "repeater", "comparator", "piston", "observer", "hopper", "dropper", "dispenser", "lever", "pressure_plate",
            "tripwire", "rail", "tnt", "daylight_detector", "target", "note_block", "sculk_sensor", "crafter", "_button"),
        FOOD("apple", "bread", "beef", "porkchop", "chicken", "mutton", "rabbit", "cod", "salmon", "tropical_fish", "pufferfish", "cookie",
            "cake", "pie", "stew", "soup", "carrot", "potato", "beetroot", "melon", "pumpkin", "berries", "wheat", "sugar", "egg", "honey",
            "cocoa", "kelp", "chorus_fruit", "milk", "potion"),
        WOOD("oak", "spruce", "birch", "jungle", "acacia", "mangrove", "cherry", "bamboo", "crimson", "warped", "planks", "_log",
            "_wood", "stick", "barrel", "chest", "crafting_table", "bookshelf", "lectern", "ladder", "_sign", "boat", "composter"),
        WOOL("wool", "carpet", "_bed", "banner", "string", "cobweb"),
        GLASS("glass"),
        CONCRETE("concrete"),
        END("end_", "purpur", "chorus", "shulker", "elytra", "dragon", "ender_eye"),
        NETHER("nether", "blackstone", "basalt", "soul", "magma", "quartz", "glowstone", "shroomlight", "ghast", "blaze", "wither", "nylium"),
        OCEAN("prismarine", "sea", "coral", "sponge", "nautilus", "conduit", "turtle", "scute", "heart_of_the_sea"),
        COPPER("copper", "lightning_rod"),
        IRON("iron", "chain", "anvil", "cauldron", "bucket", "shears", "minecart"),
        GOLD("gold", "gilded"),
        GEMS("diamond", "emerald", "lapis", "amethyst", "coal", "echo_shard", "resin"),
        ICE("ice", "snow"),
        STONE("stone", "cobble", "granite", "diorite", "andesite", "deepslate", "tuff", "calcite", "dripstone", "furnace", "smoker",
            "obsidian", "lodestone", "bedrock", "flint"),
        CLAY("terracotta", "clay", "brick", "decorated_pot"),
        EARTH("sand", "gravel", "dirt", "grass", "mud", "moss", "podzol", "mycelium", "farmland", "path"),
        PLANTS("leaves", "sapling", "seed", "flower", "tulip", "rose", "dandelion", "poppy", "orchid", "allium", "bluet", "daisy",
            "cornflower", "lily", "peony", "lilac", "sunflower", "fern", "bush", "vine", "mushroom", "fungus", "roots", "cactus", "sugar_cane",
            "azalea", "dripleaf", "spore", "propagule", "petals", "hanging_moss", "eyeblossom", "bone_meal"),
        MOB_DROPS("bone", "gunpowder", "spider_eye", "rotten_flesh", "slime", "ender_pearl", "leather", "feather", "ink_sac", "phantom",
            "rabbit_hide", "breeze_rod", "armadillo", "honeycomb", "egg"),
        OTHER();

        private final List<String> words;

        Group(String... words) {
            this.words = List.of(words);
        }
    }

    private Materials() {
    }

    /** The group for an item id path such as "oak_planks". */
    public static Group of(String path) {
        for (Group g : Group.values()) {
            for (String w : g.words) {
                if (path.contains(w)) {
                    return g;
                }
            }
        }
        return Group.OTHER;
    }
}
