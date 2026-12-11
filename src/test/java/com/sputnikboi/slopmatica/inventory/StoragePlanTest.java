package com.sputnikboi.slopmatica.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sputnikboi.slopmatica.inventory.StoragePlan.Bin;
import com.sputnikboi.slopmatica.inventory.StoragePlan.Piece;
import com.sputnikboi.slopmatica.inventory.StoragePlan.Result;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StoragePlanTest {
    private static List<Bin> chests(int n) {
        List<Bin> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(new Bin("c" + i, 27));
        }
        return out;
    }

    @Test
    void oneGroupPerChestWhenThereAreEnough() {
        Result r = StoragePlan.assign(List.of(5, 3, 60), chests(6));
        assertEquals(List.of(new Piece(0, 1, 1)), r.bins().get("c0"));
        assertEquals(List.of(new Piece(1, 1, 1)), r.bins().get("c1"));
        assertEquals(List.of(new Piece(2, 1, 3)), r.bins().get("c2"));
        assertEquals(List.of(new Piece(2, 3, 3)), r.bins().get("c4"));
        assertEquals(List.of("c5"), r.spare());
        assertEquals(List.of(), r.unplaced());
    }

    @Test
    void smallGroupsShareWhenShort() {
        Result r = StoragePlan.assign(List.of(5, 3, 10, 20, 27), chests(3));
        assertEquals(List.of(new Piece(0, 1, 1), new Piece(1, 1, 1), new Piece(2, 1, 1)), r.bins().get("c0"));
        assertEquals(List.of(new Piece(3, 1, 1)), r.bins().get("c1"));
        assertEquals(List.of(new Piece(4, 1, 1)), r.bins().get("c2"));
        assertEquals(List.of(), r.unplaced());
    }

    @Test
    void whatDoesntFitIsReported() {
        Result r = StoragePlan.assign(List.of(20, 20, 20), chests(2));
        assertEquals(List.of(2), r.unplaced());
        assertEquals(List.of(), r.spare());
    }

    @Test
    void doubleChestsHoldMore() {
        Result r = StoragePlan.assign(List.of(50, 3), List.of(new Bin("big", 54), new Bin("small", 27)));
        assertEquals(List.of(new Piece(0, 1, 1)), r.bins().get("big"));
        assertEquals(List.of(new Piece(1, 1, 1)), r.bins().get("small"));
    }

    @Test
    void noContainers() {
        Result r = StoragePlan.assign(List.of(1, 2), List.of());
        assertEquals(List.of(0, 1), r.unplaced());
    }

    @Test
    void roomToGrow() {
        assertEquals(7, StoragePlan.withRoom(1)); // A quarter of one stack rounds up to one.
        assertEquals(10, StoragePlan.withRoom(4));
        assertEquals(27, StoragePlan.withRoom(17));
        assertEquals(30, StoragePlan.withRoom(20));
    }

    @Test
    void groupsStayWhereTheyAlreadyAre() {
        // Group 1 is mostly in c2 already, group 0 in c0: they keep those, group 2 takes the first free one.
        int[][] overlap = {{4, 0, 0}, {0, 1, 6}, {0, 0, 0}};
        Result r = StoragePlan.assign(List.of(9, 10, 8), chests(3), overlap);
        assertEquals(List.of(new Piece(0, 1, 1)), r.bins().get("c0"));
        assertEquals(List.of(new Piece(1, 1, 1)), r.bins().get("c2"));
        assertEquals(List.of(new Piece(2, 1, 1)), r.bins().get("c1"));
        assertEquals(List.of(), r.unplaced());
    }

    @Test
    void bigGroupKeepsEveryContainerItFills() {
        // Group 0 needs two chests and already fills c1 and c3.
        int[][] overlap = {{0, 20, 0, 18}, {0, 0, 0, 0}};
        Result r = StoragePlan.assign(List.of(50, 6), chests(4), overlap);
        assertEquals(List.of(new Piece(0, 1, 2)), r.bins().get("c1"));
        assertEquals(List.of(new Piece(0, 2, 2)), r.bins().get("c3"));
        assertEquals(List.of(new Piece(1, 1, 1)), r.bins().get("c0"));
    }

    @Test
    void leftoverRoomIsSharedWhenShort() {
        // Group 0 claims c0 but only needs 10 of its slots; with one chest, group 1 shares it.
        int[][] overlap = {{3}, {0}};
        Result r = StoragePlan.assign(List.of(10, 8), chests(1), overlap);
        assertEquals(List.of(new Piece(0, 1, 1), new Piece(1, 1, 1)), r.bins().get("c0"));
        assertEquals(List.of(), r.unplaced());
    }
}
