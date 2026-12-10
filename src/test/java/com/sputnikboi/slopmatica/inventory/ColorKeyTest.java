package com.sputnikboi.slopmatica.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ColorKeyTest {
    @Test
    void rainbowThenGreysThenUnknown() {
        int[] order = {0xFF0000, 0xFF8000, 0xFFFF00, 0x00C000, 0x0080FF, 0x0000FF, 0x8000FF, 0xFF00A0, 0xFFFFFF, 0x808080, 0x101010};
        for (int i = 1; i < order.length; i++) {
            assertTrue(ColorKey.key(order[i - 1]) < ColorKey.key(order[i]), Integer.toHexString(order[i - 1]) + " before " + Integer.toHexString(order[i]));
        }
        assertTrue(ColorKey.key(0x101010) < ColorKey.key(ColorKey.UNKNOWN));
        assertTrue(ColorKey.key(0xFF0000) < ColorKey.key(0x800000), "light before dark in a band");
        assertTrue(ColorKey.key(0xFF0008) < ColorKey.key(0xFF8000), "red just past 360 stays with red");
    }

    @Test
    void averageSkipsClearPixels() {
        assertEquals(0x804020, ColorKey.average(new int[] {0xFF804020, 0x00FFFFFF, 0x40FFFFFF}));
        assertEquals(0x7F7F7F, ColorKey.average(new int[] {0xFFFFFFFF, 0xFF000000}));
        assertEquals(ColorKey.UNKNOWN, ColorKey.average(new int[] {0, 0x10FFFFFF}));
    }
}
