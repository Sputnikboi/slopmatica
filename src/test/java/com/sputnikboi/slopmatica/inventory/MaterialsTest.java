package com.sputnikboi.slopmatica.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sputnikboi.slopmatica.inventory.Materials.Group;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MaterialsTest {
    @Test
    void commonItems() {
        Map<String, Group> want = Map.ofEntries(
            Map.entry("oak_planks", Group.WOOD), Map.entry("dark_oak_log", Group.WOOD), Map.entry("chest", Group.WOOD),
            Map.entry("redstone", Group.REDSTONE), Map.entry("redstone_block", Group.REDSTONE), Map.entry("stone_button", Group.REDSTONE),
            Map.entry("glowstone", Group.LIGHT), Map.entry("nether_bricks", Group.NETHER), Map.entry("netherite_ingot", Group.NETHERITE),
            Map.entry("end_stone", Group.END), Map.entry("stone_bricks", Group.STONE), Map.entry("bricks", Group.CLAY), Map.entry("orange_terracotta", Group.CLAY), Map.entry("cobblestone", Group.STONE),
            Map.entry("deepslate", Group.STONE), Map.entry("white_wool", Group.WOOL), Map.entry("red_stained_glass", Group.GLASS),
            Map.entry("iron_ingot", Group.IRON), Map.entry("raw_gold", Group.GOLD), Map.entry("diamond", Group.GEMS),
            Map.entry("melon_slice", Group.FOOD), Map.entry("packed_ice", Group.ICE), Map.entry("sand", Group.EARTH),
            Map.entry("dirt", Group.EARTH), Map.entry("poppy", Group.PLANTS), Map.entry("bone", Group.MOB_DROPS),
            Map.entry("zombie_spawn_egg", Group.SPAWN_EGGS), Map.entry("prismarine_shard", Group.OCEAN),
            Map.entry("copper_ingot", Group.COPPER), Map.entry("totem_of_undying", Group.OTHER), Map.entry("pink_wool", Group.WOOL),
            Map.entry("ink_sac", Group.MOB_DROPS), Map.entry("diamond_leggings", Group.GEMS), Map.entry("iron_leggings", Group.IRON),
            Map.entry("diamond_chestplate", Group.GEMS), Map.entry("trapped_chest", Group.WOOD), Map.entry("dragon_egg", Group.END),
            Map.entry("wooden_sword", Group.WOOD), Map.entry("charcoal", Group.GEMS), Map.entry("golden_apple", Group.FOOD),
            Map.entry("egg", Group.FOOD), Map.entry("string", Group.MOB_DROPS), Map.entry("cobweb", Group.MOB_DROPS), Map.entry("spyglass", Group.COPPER),
            Map.entry("stonecutter", Group.WORKSTATIONS), Map.entry("blast_furnace", Group.WORKSTATIONS), Map.entry("furnace_minecart", Group.IRON),
            Map.entry("sculk_sensor", Group.SCULK), Map.entry("sculk_catalyst", Group.SCULK), Map.entry("calibrated_sculk_sensor", Group.SCULK),
            Map.entry("echo_shard", Group.SCULK), Map.entry("wild_armor_trim_smithing_template", Group.ARMOR_TRIMS),
            Map.entry("netherite_upgrade_smithing_template", Group.ARMOR_TRIMS), Map.entry("soul_lantern", Group.LIGHT), Map.entry("torch", Group.LIGHT),
            Map.entry("redstone_torch", Group.REDSTONE), Map.entry("red_candle", Group.LIGHT), Map.entry("red_candle_cake", Group.FOOD),
            Map.entry("sea_lantern", Group.LIGHT), Map.entry("ochre_froglight", Group.LIGHT), Map.entry("copper_lantern", Group.LIGHT),
            Map.entry("chipped_anvil", Group.WORKSTATIONS), Map.entry("light", Group.LIGHT), Map.entry("light_blue_wool", Group.WOOL),
            Map.entry("light_gray_dye", Group.DYES), Map.entry("torchflower", Group.PLANTS), Map.entry("torchflower_seeds", Group.PLANTS),
            Map.entry("music_disc_pigstep", Group.MUSIC), Map.entry("music_disc_lava_chicken", Group.MUSIC), Map.entry("disc_fragment_5", Group.MUSIC),
            Map.entry("jukebox", Group.MUSIC), Map.entry("poplar_planks", Group.WOOD), Map.entry("poplar_leaves", Group.PLANTS),
            Map.entry("pitcher_pod", Group.PLANTS), Map.entry("angler_pottery_sherd", Group.CLAY), Map.entry("creeper_head", Group.MOB_DROPS),
            Map.entry("wither_skeleton_skull", Group.MOB_DROPS), Map.entry("skull_banner_pattern", Group.OTHER),
            Map.entry("skull_pottery_sherd", Group.CLAY), Map.entry("white_cushion", Group.WOOL), Map.entry("hay_block", Group.FOOD), Map.entry("oak_leaves", Group.PLANTS), Map.entry("cherry_sapling", Group.PLANTS),
            Map.entry("exposed_copper_chest", Group.COPPER), Map.entry("jungle_explorer_map", Group.OTHER), Map.entry("snowy_village_map", Group.OTHER),
            Map.entry("short_grass", Group.PLANTS), Map.entry("rabbit_hide", Group.MOB_DROPS),
            Map.entry("red_dye", Group.DYES), Map.entry("map", Group.OTHER), Map.entry("grass_block", Group.EARTH), Map.entry("crimson_nylium", Group.NETHER), Map.entry("warped_fungus", Group.NETHER),
            Map.entry("nether_wart", Group.NETHER), Map.entry("warped_wart_block", Group.NETHER), Map.entry("crimson_planks", Group.WOOD),
            Map.entry("warped_stem", Group.WOOD), Map.entry("magma_cream", Group.NETHER), Map.entry("brown_mushroom", Group.PLANTS), Map.entry("netherite_leggings", Group.NETHERITE), Map.entry("chainmail_boots", Group.IRON), Map.entry("blackstone", Group.NETHER), Map.entry("lapis_lazuli", Group.GEMS));
        want.forEach((id, g) -> assertEquals(g, Materials.of(id), id));
    }

    @Test
    void kinds() {
        assertEquals(Materials.Kind.ARMOR, Materials.kind("diamond_leggings"));
        assertEquals(Materials.Kind.ARMOR, Materials.kind("iron_horse_armor"));
        assertEquals(Materials.Kind.ARMOR, Materials.kind("shield"));
        assertEquals(Materials.Kind.WEAPONS, Materials.kind("netherite_sword"));
        assertEquals(Materials.Kind.WEAPONS, Materials.kind("tipped_arrow"));
        assertEquals(Materials.Kind.WEAPONS, Materials.kind("crossbow"));
        assertEquals(Materials.Kind.TOOLS, Materials.kind("golden_pickaxe"));
        assertEquals(Materials.Kind.TOOLS, Materials.kind("wooden_axe"));
        assertEquals(Materials.Kind.TOOLS, Materials.kind("flint_and_steel"));
        assertEquals(Materials.Kind.TRANSPORT, Materials.kind("oak_chest_boat"));
        assertEquals(Materials.Kind.TRANSPORT, Materials.kind("hopper_minecart"));
        assertEquals(Materials.Kind.TRANSPORT, Materials.kind("red_harness"));
        assertEquals(null, Materials.kind("bow_and_arrow_pottery_sherd".replace("bow_and_arrow_", "archer_")));
        assertEquals(null, Materials.kind("wild_armor_trim_smithing_template"));
        assertEquals(null, Materials.kind("oak_planks"));
        assertEquals(null, Materials.kind("axolotl_bucket"));
    }
}
