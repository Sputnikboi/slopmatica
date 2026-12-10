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
            Map.entry("glowstone", Group.NETHER), Map.entry("nether_bricks", Group.NETHER), Map.entry("netherite_ingot", Group.NETHERITE),
            Map.entry("end_stone", Group.END), Map.entry("stone_bricks", Group.STONE), Map.entry("bricks", Group.CLAY), Map.entry("orange_terracotta", Group.CLAY), Map.entry("cobblestone", Group.STONE),
            Map.entry("deepslate", Group.STONE), Map.entry("white_wool", Group.WOOL), Map.entry("red_stained_glass", Group.GLASS),
            Map.entry("iron_ingot", Group.IRON), Map.entry("raw_gold", Group.GOLD), Map.entry("diamond", Group.GEMS),
            Map.entry("melon_slice", Group.FOOD), Map.entry("packed_ice", Group.ICE), Map.entry("sand", Group.EARTH),
            Map.entry("dirt", Group.EARTH), Map.entry("poppy", Group.PLANTS), Map.entry("bone", Group.MOB_DROPS),
            Map.entry("zombie_spawn_egg", Group.SPAWN_EGGS), Map.entry("prismarine_shard", Group.OCEAN),
            Map.entry("copper_ingot", Group.COPPER), Map.entry("totem_of_undying", Group.OTHER), Map.entry("pink_wool", Group.WOOL),
            Map.entry("ink_sac", Group.MOB_DROPS), Map.entry("blackstone", Group.NETHER), Map.entry("lapis_lazuli", Group.GEMS));
        want.forEach((id, g) -> assertEquals(g, Materials.of(id), id));
    }
}
