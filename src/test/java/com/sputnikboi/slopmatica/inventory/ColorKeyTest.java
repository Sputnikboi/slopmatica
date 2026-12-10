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

    @Test
    void names() {
        assertEquals(ColorKey.Name.RED, ColorKey.name(0xB02E26));
        assertEquals(ColorKey.Name.ORANGE, ColorKey.name(0xF9801D));
        assertEquals(ColorKey.Name.BROWN, ColorKey.name(0x835432));
        assertEquals(ColorKey.Name.YELLOW, ColorKey.name(0xFED83D));
        assertEquals(ColorKey.Name.GREEN, ColorKey.name(0x80C71F));
        assertEquals(ColorKey.Name.CYAN, ColorKey.name(0x169C9C));
        assertEquals(ColorKey.Name.BLUE, ColorKey.name(0x3C44AA));
        assertEquals(ColorKey.Name.PURPLE, ColorKey.name(0x8932B8));
        assertEquals(ColorKey.Name.PINK, ColorKey.name(0xF38BAA));
        assertEquals(ColorKey.Name.WHITE, ColorKey.name(0xF9FFFE));
        assertEquals(ColorKey.Name.LIGHT_GRAY, ColorKey.name(0x9D9D97));
        assertEquals(ColorKey.Name.GRAY, ColorKey.name(0x474F52));
        assertEquals(ColorKey.Name.BLACK, ColorKey.name(0x1D1D21));
        assertEquals(ColorKey.Name.NONE, ColorKey.name(ColorKey.UNKNOWN));
    }

    @Test
    void dominantPicksTheStrongColour() {
        int[] poppy = new int[30];
        for (int i = 0; i < 30; i++) {
            poppy[i] = i < 16 ? 0xFFE01010 : i < 28 ? 0xFF207020 : 0x00000000;
        }
        assertEquals(ColorKey.Name.RED, ColorKey.name(ColorKey.dominant(poppy)));
        int[] stone = new int[20];
        for (int i = 0; i < 20; i++) {
            stone[i] = i < 18 ? 0xFF7F7F7F : 0xFFA06030; // a couple of coloured specks
        }
        assertEquals(ColorKey.Name.GRAY, ColorKey.name(ColorKey.dominant(stone)));
        assertEquals(ColorKey.UNKNOWN, ColorKey.dominant(new int[] {0}));
    }
}
