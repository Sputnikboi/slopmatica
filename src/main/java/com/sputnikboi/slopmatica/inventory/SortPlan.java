package com.sputnikboi.slopmatica.inventory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Works out the slot clicks that sort a run of slots, using only plain left clicks (pick up / put down /
 * swap / top up), so the server does the moving exactly as if the player clicked: nothing is created or
 * lost, and it works on any server. Pure: tested without the game.
 *
 * <p>First stacks of the same thing are merged (fullest first), then every stack is moved to its place in
 * the sorted order with at most three clicks. The cursor is empty before and after each move.
 */
public final class SortPlan {
    private SortPlan() {
    }

    /**
     * One slot's content. {@code kind} decides what stacks together (equal kinds merge); {@code order} sorts.
     */
    public record Stack(Object kind, int count, int max) {
        public Stack {
            if (count <= 0 || max <= 0) {
                throw new IllegalArgumentException("a stack holds something and has room: " + count + "/" + max);
            }
        }

        Stack withCount(int n) {
            return n <= 0 ? null : new Stack(kind, n, max);
        }
    }

    /** The clicks (positions in {@code slots}) that sort them by {@code order}, then fuller stacks first. */
    public static List<Integer> clicks(List<@Nullable Stack> slots, Comparator<Object> order) {
        Sim sim = new Sim(slots);
        merge(sim);
        List<Stack> target = new ArrayList<>();
        for (Stack s : sim.slots) {
            if (s != null) {
                target.add(s);
            }
        }
        target.sort(Comparator.comparing(Stack::kind, order).thenComparing(Comparator.comparingInt(Stack::count).reversed()));
        for (int i = 0; i < sim.slots.length; i++) {
            Stack want = i < target.size() ? target.get(i) : null;
            if (same(sim.slots[i], want)) {
                continue;
            }
            if (want == null) {
                break; // Everything is in place before the empty tail.
            }
            int j = -1;
            for (int k = i + 1; k < sim.slots.length; k++) {
                if (same(sim.slots[k], want)) {
                    j = k;
                    break;
                }
            }
            if (j < 0) {
                throw new IllegalStateException("lost track of " + want);
            }
            sim.click(j);
            sim.click(i);
            if (sim.cursor != null) {
                sim.click(j);
            }
        }
        return sim.clicks;
    }

    /** Tops up each partial stack from later stacks of the same kind. */
    private static void merge(Sim sim) {
        Stack[] s = sim.slots;
        for (int a = 0; a < s.length; a++) {
            for (int b = s.length - 1; b > a && s[a] != null && s[a].count() < s[a].max(); b--) {
                if (s[b] != null && s[b].kind().equals(s[a].kind())) {
                    sim.click(b);
                    sim.click(a);
                    if (sim.cursor != null) {
                        sim.click(b);
                    }
                }
            }
        }
    }

    private static boolean same(@Nullable Stack a, @Nullable Stack b) {
        return a == null ? b == null : b != null && a.kind().equals(b.kind()) && a.count() == b.count();
    }

    /** A left click's effect on a slot and the cursor, as the game does it (one container, so any stack fits). */
    public static final class Sim {
        final Stack[] slots;
        @Nullable Stack cursor;
        final List<Integer> clicks = new ArrayList<>();

        public Sim(List<@Nullable Stack> slots) {
            this.slots = slots.toArray(new Stack[0]);
        }

        public void click(int i) {
            clicks.add(i);
            Stack slot = slots[i];
            if (cursor == null) {
                slots[i] = null;
                cursor = slot;
            } else if (slot == null) {
                slots[i] = cursor;
                cursor = null;
            } else if (slot.kind().equals(cursor.kind())) {
                int moved = Math.min(cursor.count(), slot.max() - slot.count());
                slots[i] = slot.withCount(slot.count() + moved);
                cursor = cursor.withCount(cursor.count() - moved);
            } else {
                slots[i] = cursor;
                cursor = slot;
            }
        }

        public List<@Nullable Stack> slots() {
            return Arrays.asList(slots);
        }

        public @Nullable Stack cursor() {
            return cursor;
        }
    }

    /** For tests: an order on kinds that are strings. */
    static Comparator<Object> byString() {
        return Comparator.comparing(o -> Objects.toString(o));
    }
}
