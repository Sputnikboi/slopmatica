package com.sputnikboi.slopmatica.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PackFilesTest {
    @Test
    void namesMatchTheWebsitesDownloads() {
        assertEquals("Fruitbowl v13.2.zip", PackFiles.fileName("v13.2"));
        assertEquals("v13.2", PackFiles.versionOf("Fruitbowl v13.2.zip"));
        assertEquals("v9", PackFiles.versionOfId("file/Fruitbowl v9.zip"));
        assertNull(PackFiles.versionOf("Fruitbowl v13.2 (1).zip"), "a browser's duplicate isn't ours to manage");
        assertNull(PackFiles.versionOf("Other v1.zip"));
        assertNull(PackFiles.versionOfId("vanilla"));
    }

    @Test
    void versionsCompareAsNumbers() {
        assertTrue(PackFiles.newer("v13.10", "v13.9"));
        assertTrue(PackFiles.newer("v14", "v13.9"));
        assertTrue(PackFiles.newer("v13.2.1", "v13.2"));
        assertFalse(PackFiles.newer("v13.2", "v13.2"));
        assertFalse(PackFiles.newer("v13.2", "13.3"));
        assertEquals("v13.10", PackFiles.newest(List.of("v13.2", "v13.10", "v9.9")));
        assertNull(PackFiles.newest(List.of()));
    }

    @Test
    void anUpdateKeepsThePacksPlace() {
        List<String> selected = List.of("vanilla", "file/Fruitbowl v13.1.zip", "file/Faithful.zip");
        assertEquals(List.of("vanilla", "file/Fruitbowl v13.2.zip", "file/Faithful.zip"),
            PackFiles.withPack(selected, "file/Fruitbowl v13.2.zip", false));
        // Two old copies selected: one place, the other dropped.
        assertEquals(List.of("vanilla", "file/Fruitbowl v13.2.zip"),
            PackFiles.withPack(List.of("vanilla", "file/Fruitbowl v12.zip", "file/Fruitbowl v13.1.zip"), "file/Fruitbowl v13.2.zip", false));
        // Not selected: left off unless asked, then on top.
        assertEquals(List.of("vanilla"), PackFiles.withPack(List.of("vanilla"), "file/Fruitbowl v13.2.zip", false));
        assertEquals(List.of("vanilla", "file/Fruitbowl v13.2.zip"), PackFiles.withPack(List.of("vanilla"), "file/Fruitbowl v13.2.zip", true));
    }
}
