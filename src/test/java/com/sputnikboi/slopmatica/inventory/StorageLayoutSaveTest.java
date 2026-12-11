package com.sputnikboi.slopmatica.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The storage layout is saved with the scan, so it has to come back from JSON as it went in. */
class StorageLayoutSaveTest {
    @Test
    void layoutRoundTrips() {
        Map<String, List<StorageScan.Placed>> layout = new LinkedHashMap<>();
        layout.put("minecraft:overworld 1 2 3", List.of(new StorageScan.Placed("tab:minecraft:redstone_blocks", "Redstone", 1, 1, false),
            new StorageScan.Placed("MATERIAL:WOOD", "Wood", 1, 1, false)));
        layout.put("minecraft:overworld 4 2 3", List.of(new StorageScan.Placed("MATERIAL:STONE", "Stone", 2, 3, false)));
        Gson gson = new Gson();
        Map<String, List<StorageScan.Placed>> back = gson.fromJson(gson.toJson(layout), new TypeToken<LinkedHashMap<String, List<StorageScan.Placed>>>() { }.getType());
        assertEquals(layout, back);
    }
}
