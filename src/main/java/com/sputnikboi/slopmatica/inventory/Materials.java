package com.sputnikboi.slopmatica.inventory;

import java.util.List;
import java.util.Map;

/** What an item is made of, guessed from its id (works for most vanilla items and many modded ones). Pure. */
public final class Materials {
    /** A group and the words in an id that put an item in it. Checked in order: the first match wins. */
    public enum Group {
        SPAWN_EGGS("spawn_egg"),
        NETHERITE("netherite", "ancient_debris"),
        REDSTONE("redstone", "repeater", "comparator", "piston", "observer", "hopper", "dropper", "dispenser", "lever", "pressure_plate",
            "tripwire", "rail", "tnt", "daylight_detector", "target", "note_block", "crafter", "_button"),
        END("end_", "ender_chest", "purpur", "chorus", "shulker", "elytra", "dragon", "ender_eye"),
        NETHER("nether", "blackstone", "basalt", "soul", "magma", "quartz", "glowstone", "shroomlight", "ghast", "blaze", "wither", "nylium", "fungus", "wart", "weeping_vines", "twisting_vines", "crimson_roots", "warped_roots"),
        FOOD("apple", "bread", "beef", "porkchop", "chicken", "mutton", "rabbit", "cod", "salmon", "tropical_fish", "pufferfish", "cookie",
            "cake", "pie", "stew", "soup", "carrot", "potato", "beetroot", "melon", "pumpkin", "berries", "wheat", "sugar", "egg", "honey",
            "cocoa", "kelp", "chorus_fruit", "milk", "potion"),
        WOOD("oak", "spruce", "birch", "jungle", "acacia", "mangrove", "cherry", "bamboo", "poplar", "crimson", "warped", "planks", "_log",
            "_wood", "wooden", "stick", "barrel", "chest$", "crafting_table", "bookshelf", "lectern", "ladder", "_sign", "boat", "composter"),
        WOOL("wool", "carpet", "_bed", "banner", "cushion"),
        DYES("dye"),
        GLASS("glass"),
        CONCRETE("concrete"),
        OCEAN("prismarine", "sea", "coral", "sponge", "nautilus", "conduit", "turtle", "scute", "heart_of_the_sea"),
        COPPER("copper", "lightning_rod"),
        IRON("iron", "chain", "anvil", "cauldron", "bucket", "shears", "minecart"),
        GOLD("gold", "gilded"),
        GEMS("diamond", "emerald", "lapis", "amethyst", "coal", "charcoal", "cinnabar", "sulfur", "echo_shard", "resin"),
        ICE("ice", "snow"),
        STONE("stone", "cobble", "granite", "diorite", "andesite", "deepslate", "tuff", "calcite", "dripstone", "furnace", "smoker",
            "obsidian", "lodestone", "bedrock", "flint"),
        CLAY("terracotta", "clay", "brick", "decorated_pot", "pottery"),
        EARTH("sand", "gravel", "dirt", "grass", "mud", "moss", "podzol", "mycelium", "farmland", "path"),
        PLANTS("leaves", "sapling", "seed", "flower", "tulip", "rose", "dandelion", "poppy", "orchid", "allium", "bluet", "daisy",
            "cornflower", "lily", "peony", "lilac", "sunflower", "fern", "bush", "vine", "mushroom", "fungus", "roots", "cactus", "sugar_cane",
            "azalea", "dripleaf", "spore", "propagule", "petals", "hanging_moss", "eyeblossom", "torchflower", "bone_meal"),
        MOB_DROPS("string", "cobweb", "bone", "gunpowder", "spider_eye", "rotten_flesh", "slime", "ender_pearl", "leather", "feather", "ink_sac", "phantom",
            "rabbit_hide", "breeze_rod", "armadillo", "honeycomb", "egg"),
        SCULK("sculk", "echo_shard", "recovery_compass"),
        LIGHT("torch", "lantern", "froglight", "end_rod", "candle$", "campfire", "glowstone", "shroomlight", "beacon", "=light", "glow_lichen"),
        MUSIC("music_disc", "disc_fragment", "jukebox"),
        WORKSTATIONS("crafting_table", "furnace", "smoker", "stonecutter", "loom", "cartography_table", "fletching_table", "smithing_table",
            "grindstone", "enchanting_table", "brewing_stand", "lectern", "composter", "anvil", "cauldron"),
        ARMOR_TRIMS("smithing_template"),
        OTHER();

        private final List<String> words;

        Group(String... words) {
            this.words = List.of(words);
        }
    }

    /** Exceptions checked before the groups: names whose first word misleads (oak_leaves is a plant, not wood). */
    private static final List<Map.Entry<String, Group>> FIRST = List.of(
        Map.entry("=light", Group.LIGHT), Map.entry("torchflower", Group.PLANTS), Map.entry("echo_shard", Group.SCULK),
        Map.entry("music_disc", Group.MUSIC), Map.entry("disc_fragment", Group.MUSIC), Map.entry("jukebox", Group.MUSIC),
        Map.entry("pitcher", Group.PLANTS), Map.entry("hay_block", Group.FOOD), Map.entry("=skeleton_skull", Group.MOB_DROPS), Map.entry("=wither_skeleton_skull", Group.MOB_DROPS),
        Map.entry("=zombie_head", Group.MOB_DROPS), Map.entry("=creeper_head", Group.MOB_DROPS), Map.entry("=piglin_head", Group.MOB_DROPS),
        Map.entry("=player_head", Group.MOB_DROPS), Map.entry("=dragon_head", Group.END),
        Map.entry("redstone_torch", Group.REDSTONE), Map.entry("redstone_wall_torch", Group.REDSTONE), Map.entry("candle_cake", Group.FOOD),
        Map.entry("furnace_minecart", Group.IRON), Map.entry("sculk", Group.SCULK), Map.entry("calibrated_sculk", Group.SCULK),
        Map.entry("smithing_template", Group.ARMOR_TRIMS), Map.entry("spyglass", Group.COPPER),
        Map.entry("torch", Group.LIGHT), Map.entry("lantern", Group.LIGHT), Map.entry("campfire", Group.LIGHT), Map.entry("glowstone", Group.LIGHT),
        Map.entry("shroomlight", Group.LIGHT), Map.entry("end_rod", Group.LIGHT), Map.entry("candle$", Group.LIGHT), Map.entry("froglight", Group.LIGHT),
        Map.entry("crafting_table", Group.WORKSTATIONS), Map.entry("furnace", Group.WORKSTATIONS), Map.entry("smoker", Group.WORKSTATIONS),
        Map.entry("stonecutter", Group.WORKSTATIONS), Map.entry("lectern", Group.WORKSTATIONS), Map.entry("composter", Group.WORKSTATIONS),
        Map.entry("anvil", Group.WORKSTATIONS), Map.entry("cauldron", Group.WORKSTATIONS), Map.entry("smithing_table", Group.WORKSTATIONS),
        Map.entry("leaves", Group.PLANTS), Map.entry("sapling", Group.PLANTS), Map.entry("propagule", Group.PLANTS),
        Map.entry("short_grass", Group.PLANTS), Map.entry("tall_grass", Group.PLANTS), Map.entry("short_dry_grass", Group.PLANTS),
        Map.entry("tall_dry_grass", Group.PLANTS), Map.entry("hanging_moss", Group.PLANTS), Map.entry("leaf_litter", Group.PLANTS),
        Map.entry("wildflowers", Group.PLANTS),
        Map.entry("copper_chest", Group.COPPER), Map.entry("copper_golem_statue", Group.COPPER),
        Map.entry("map$", Group.OTHER), Map.entry("command_block", Group.OTHER),
        Map.entry("debug_stick", Group.OTHER), Map.entry("banner_pattern", Group.OTHER),
        Map.entry("rabbit_hide", Group.MOB_DROPS), Map.entry("rabbit_foot", Group.MOB_DROPS), Map.entry("armadillo_scute", Group.MOB_DROPS),
        Map.entry("spawn_egg", Group.SPAWN_EGGS));

    /** Item kinds the Type grouping files on their own, whichever creative tab they're in. */
    public enum Kind {
        ARMOR, WEAPONS, TOOLS, TRANSPORT
    }

    /** Armor, weapon, tool or transport, from the id's words; null for anything else. */
    public static @org.jspecify.annotations.Nullable Kind kind(String path) {
        if (path.endsWith("smithing_template") || path.endsWith("_spawn_egg")) {
            return null;
        }
        List<String> words = List.of(path.split("_"));
        String last = words.get(words.size() - 1);
        if (List.of("helmet", "chestplate", "leggings", "boots", "shield", "elytra").contains(last) || path.endsWith("horse_armor")
            || path.endsWith("wolf_armor") || path.endsWith("nautilus_armor") || path.equals("turtle_helmet")) {
            return Kind.ARMOR;
        }
        if (List.of("sword", "bow", "crossbow", "arrow", "trident", "mace", "spear").contains(last) || path.equals("wind_charge")) {
            return Kind.WEAPONS;
        }
        if (List.of("pickaxe", "axe", "shovel", "hoe", "shears", "brush").contains(last) || path.equals("fishing_rod")
            || path.equals("flint_and_steel") || path.equals("spyglass")) {
            return Kind.TOOLS;
        }
        if (List.of("boat", "raft", "minecart", "saddle", "harness").contains(last) || path.endsWith("_on_a_stick")) {
            return Kind.TRANSPORT;
        }
        return null;
    }

    private Materials() {
    }

    /** The group for an item id path such as "oak_planks". */
    public static Group of(String path) {
        for (Map.Entry<String, Group> e : FIRST) {
            if (matches(path, e.getKey())) {
                return e.getValue();
            }
        }
        for (Group g : Group.values()) {
            for (String w : g.words) {
                if (matches(path, w)) {
                    return g;
                }
            }
        }
        return Group.OTHER;
    }

    /**
     * A word must start one of the id's underscore-separated parts ("egg" is in turtle_egg, not diamond_leggings);
     * "=light" must be the whole id; "chest$" must be a whole part (chest, trapped_chest, not diamond_chestplate); "_log" may sit anywhere.
     */
    static boolean matches(String path, String word) {
        if (word.startsWith("=")) {
            return path.equals(word.substring(1));
        }
        if (word.endsWith("$")) {
            return ("_" + path + "_").contains("_" + word.substring(0, word.length() - 1) + "_");
        }
        if (word.startsWith("_")) {
            return path.contains(word);
        }
        return path.startsWith(word) || path.contains("_" + word);
    }
}
