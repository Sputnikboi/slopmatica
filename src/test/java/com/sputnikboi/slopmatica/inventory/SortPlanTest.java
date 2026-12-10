package com.sputnikboi.slopmatica.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sputnikboi.slopmatica.inventory.SortPlan.Stack;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SortPlanTest {
    private static Stack s(String kind, int n) {
        return new Stack(kind, n, kind.startsWith("pearl") ? 16 : kind.startsWith("sword") ? 1 : 64);
    }

    /** Plays the clicks and returns the result, checking nothing was made or lost. */
    private static List<Stack> run(List<Stack> before) {
        List<Integer> clicks = SortPlan.clicks(before, SortPlan.byString());
        SortPlan.Sim sim = new SortPlan.Sim(before);
        for (int c : clicks) {
            sim.click(c);
        }
        assertNull(sim.cursor(), "nothing left on the cursor");
        assertEquals(totals(before), totals(sim.slots()), "the same items, no more no less");
        return sim.slots();
    }

    private static Map<Object, Integer> totals(List<Stack> slots) {
        Map<Object, Integer> out = new HashMap<>();
        for (Stack x : slots) {
            if (x != null) {
                out.merge(x.kind(), x.count(), Integer::sum);
            }
        }
        return out;
    }

    @Test
    void sortsAndMerges() {
        List<Stack> after = run(Arrays.asList(s("stone", 10), null, s("dirt", 64), s("stone", 60), s("apple", 3), null, s("dirt", 5)));
        assertEquals(Arrays.asList(s("apple", 3), s("dirt", 64), s("dirt", 5), s("stone", 64), s("stone", 6), null, null), after);
    }

    @Test
    void keepsStackLimits() {
        List<Stack> after = run(Arrays.asList(s("pearl", 10), s("sword", 1), s("pearl", 10), s("sword", 1)));
        assertEquals(Arrays.asList(s("pearl", 16), s("pearl", 4), s("sword", 1), s("sword", 1)), after);
    }

    @Test
    void sortedAlreadyNeedsNoClicks() {
        assertTrue(SortPlan.clicks(Arrays.asList(s("a", 64), s("b", 3), null), SortPlan.byString()).isEmpty());
    }

    @Test
    void randomChestsComeOutSorted() {
        Random random = new Random(7);
        String[] kinds = {"a", "b", "c", "pearl", "sword", "z"};
        for (int round = 0; round < 500; round++) {
            List<Stack> slots = new ArrayList<>();
            for (int i = 0; i < 27; i++) {
                if (random.nextInt(3) == 0) {
                    slots.add(null);
                } else {
                    String k = kinds[random.nextInt(kinds.length)];
                    Stack proto = s(k, 1);
                    slots.add(new Stack(k, 1 + random.nextInt(proto.max()), proto.max()));
                }
            }
            List<Stack> after = run(slots);
            int partials = 0;
            String last = "";
            boolean gap = false;
            Map<Object, Integer> partialOf = new HashMap<>();
            for (Stack x : after) {
                if (x == null) {
                    gap = true;
                    continue;
                }
                assertTrue(!gap, "no stacks after an empty slot");
                assertTrue(last.compareTo((String) x.kind()) <= 0, "in order");
                last = (String) x.kind();
                if (x.count() < x.max()) {
                    partialOf.merge(x.kind(), 1, Integer::sum);
                }
            }
            partialOf.values().forEach(n -> assertTrue(n <= 1, "merged: at most one partial stack per kind"));
            assertTrue(SortPlan.clicks(slots, SortPlan.byString()).size() <= 27 * 3 + 27 * 27 * 3);
        }
    }
}
