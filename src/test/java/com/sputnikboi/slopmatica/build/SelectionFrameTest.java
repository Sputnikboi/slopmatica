package com.sputnikboi.slopmatica.build;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

/** The selection's frame (the cursor tool's box) after parts are cut out of it. */
class SelectionFrameTest {
    private static SelectionShape.Part add(int x0, int y0, int z0, int x1, int y1, int z1) {
        return new SelectionShape.Part(new SelectionShape.Box(new BoundingBox(x0, y0, z0, x1, y1, z1)), false);
    }

    private static SelectionShape.Part cut(int x0, int y0, int z0, int x1, int y1, int z1) {
        return new SelectionShape.Part(new SelectionShape.Box(new BoundingBox(x0, y0, z0, x1, y1, z1)), true);
    }

    @Test
    void cuttingTheTopOffLowersTheFrame() {
        BoundingBox f = new BoundingBox(0, 0, 0, 9, 9, 9);
        assertEquals(new BoundingBox(0, 0, 0, 9, 5, 9), Selection.trim(List.of(add(0, 0, 0, 9, 9, 9), cut(-5, 6, -5, 15, 20, 15)), f));
    }

    @Test
    void cuttingASideNarrowsIt() {
        BoundingBox f = new BoundingBox(0, 0, 0, 9, 9, 9);
        assertEquals(new BoundingBox(3, 0, 0, 9, 9, 9), Selection.trim(List.of(add(0, 0, 0, 9, 9, 9), cut(0, 0, 0, 2, 9, 9)), f));
    }

    @Test
    void aHoleInTheMiddleLeavesItAlone() {
        BoundingBox f = new BoundingBox(0, 0, 0, 9, 9, 9);
        assertEquals(f, Selection.trim(List.of(add(0, 0, 0, 9, 9, 9), cut(3, 3, 3, 6, 6, 6)), f));
    }

    @Test
    void addedBackAfterTheCutCounts() {
        BoundingBox f = new BoundingBox(0, 0, 0, 9, 9, 9);
        // The top cut off, then one column added back on top: the frame reaches it again.
        assertEquals(f, Selection.trim(List.of(add(0, 0, 0, 9, 9, 9), cut(0, 5, 0, 9, 9, 9), add(4, 9, 4, 4, 9, 4)), f));
    }
}
