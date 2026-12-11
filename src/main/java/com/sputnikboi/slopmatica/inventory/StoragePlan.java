package com.sputnikboi.slopmatica.inventory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shares groups of items out over the containers the player marked as storage. Pure.
 *
 * <p>Containers are filled in the order given (the order they were marked), groups in their own order, so neighbouring
 * groups land in neighbouring chests. With enough containers each group gets its own (whole containers, a big group
 * spread over several: "Stone 1/3"); with too few, small groups share a container instead.
 */
public final class StoragePlan {
    /** A marked container and how many slots it has. */
    public record Bin(String key, int slots) {
    }

    /** Part {@code part} of {@code parts} of group {@code group} (1 of 1 when the group fits in one container). */
    public record Piece(int group, int part, int parts) {
    }

    /** What goes where; groups that didn't fit; containers left over. */
    public record Result(Map<String, List<Piece>> bins, List<Integer> unplaced, List<String> spare) {
    }

    private StoragePlan() {
    }

    /** Slots to keep for a group of {@code stacks} stacks: a quarter more and 5 besides, so it has room to grow. */
    public static int withRoom(int stacks) {
        return stacks + (stacks + 3) / 4 + 5;
    }

    /**
     * Like {@link #assign(List, List)}, but groups first claim the containers already holding most of them, so as
     * little as possible has to move: {@code overlap[g][b]} is how many stacks of group {@code g} container {@code b}
     * holds now. The containers' room left over after that, and the unclaimed ones, are shared out as usual.
     */
    public static Result assign(List<Integer> sizes, List<Bin> bins, int[][] overlap) {
        int groups = sizes.size();
        int[] need = new int[groups];
        for (int g = 0; g < groups; g++) {
            need[g] = sizes.get(g);
        }
        boolean[] claimed = new boolean[bins.size()];
        List<List<Integer>> got = new ArrayList<>();
        for (int g = 0; g < groups; g++) {
            got.add(new ArrayList<>());
        }
        List<int[]> pairs = new ArrayList<>();
        for (int g = 0; g < groups; g++) {
            for (int b = 0; b < bins.size(); b++) {
                if (overlap[g][b] > 0) {
                    pairs.add(new int[] {g, b});
                }
            }
        }
        // Most already in place first; ties by container order, then group order.
        pairs.sort((x, y) -> overlap[y[0]][y[1]] != overlap[x[0]][x[1]] ? overlap[y[0]][y[1]] - overlap[x[0]][x[1]]
            : x[1] != y[1] ? x[1] - y[1] : x[0] - y[0]);
        for (int[] p : pairs) {
            int g = p[0], b = p[1];
            if (!claimed[b] && need[g] > 0 && sizes.get(g) > 0) {
                claimed[b] = true;
                got.get(g).add(b);
                need[g] -= bins.get(b).slots();
            }
        }
        // Everything else: the unclaimed containers in order, then the room left in claimed ones.
        List<Bin> rest = new ArrayList<>();
        List<Integer> restIndex = new ArrayList<>();
        for (int b = 0; b < bins.size(); b++) {
            if (!claimed[b]) {
                rest.add(bins.get(b));
                restIndex.add(b);
            }
        }
        for (int g = 0; g < groups; g++) {
            if (need[g] < 0 && !got.get(g).isEmpty()) {
                int last = got.get(g).get(got.get(g).size() - 1);
                rest.add(new Bin(bins.get(last).key(), -need[g]));
                restIndex.add(last);
            }
        }
        List<Integer> todo = new ArrayList<>();
        List<Integer> todoSize = new ArrayList<>();
        for (int g = 0; g < groups; g++) {
            if (need[g] > 0 && sizes.get(g) > 0) {
                todo.add(g);
                todoSize.add(need[g]);
            }
        }
        Result second = assign(todoSize, rest);
        second.bins().forEach((key, pieces) -> {
            for (Piece piece : pieces) {
                int g = todo.get(piece.group());
                // Which container: the first in rest with this key (a claimed one's leftover keeps its key).
                for (int i = 0; i < rest.size(); i++) {
                    if (rest.get(i).key().equals(key)) {
                        int b = restIndex.get(i);
                        if (!got.get(g).contains(b)) {
                            got.get(g).add(b);
                        }
                        break;
                    }
                }
            }
        });
        Map<String, List<Piece>> out = new LinkedHashMap<>();
        List<Integer> unplaced = new ArrayList<>();
        for (int g = 0; g < groups; g++) {
            List<Integer> where = got.get(g);
            where.sort(null); // Parts numbered in container order.
            if (where.isEmpty()) {
                if (sizes.get(g) > 0) {
                    unplaced.add(g);
                }
                continue;
            }
            for (int i = 0; i < where.size(); i++) {
                out.computeIfAbsent(bins.get(where.get(i)).key(), k -> new ArrayList<>()).add(new Piece(g, i + 1, where.size()));
            }
        }
        // In container order, each container's groups in group order.
        Map<String, List<Piece>> ordered = new LinkedHashMap<>();
        for (Bin bin : bins) {
            List<Piece> here = out.get(bin.key());
            if (here != null) {
                here.sort(java.util.Comparator.comparingInt(Piece::group));
                ordered.put(bin.key(), here);
            }
        }
        List<String> spare = new ArrayList<>();
        for (Bin bin : bins) {
            if (!ordered.containsKey(bin.key())) {
                spare.add(bin.key());
            }
        }
        return new Result(ordered, unplaced, spare);
    }

    /** @param stacks stacks per group, in group order */
    public static Result assign(List<Integer> stacks, List<Bin> bins) {
        Map<String, List<Piece>> out = new LinkedHashMap<>();
        List<Integer> unplaced = new ArrayList<>();
        int needAlone = 0;
        for (int i = 0, b = 0; i < stacks.size(); i++) {
            // How many containers the group would take on its own, starting at the next container.
            int n = containersFor(stacks.get(i), bins, b);
            needAlone += n;
            b += n;
        }
        boolean alone = needAlone <= bins.size();
        int b = 0, free = bins.isEmpty() ? 0 : bins.get(0).slots();
        boolean used = false;
        for (int g = 0; g < stacks.size(); g++) {
            int s = stacks.get(g);
            if (s <= 0) {
                continue;
            }
            if (used && (alone || s > free)) {
                b++; // Next container: this one's taken (or too full for the whole group).
                free = b < bins.size() ? bins.get(b).slots() : 0;
                used = false;
            }
            if (b >= bins.size()) {
                unplaced.add(g);
                continue;
            }
            if (s <= free) {
                out.computeIfAbsent(bins.get(b).key(), k -> new ArrayList<>()).add(new Piece(g, 1, 1));
                free -= s;
                used = true;
                continue;
            }
            // Bigger than one container: whole containers from here on.
            int parts = containersFor(s, bins, b);
            if (b + parts > bins.size()) {
                unplaced.add(g);
                continue;
            }
            for (int p = 1; p <= parts; p++) {
                out.computeIfAbsent(bins.get(b).key(), k -> new ArrayList<>()).add(new Piece(g, p, parts));
                s -= bins.get(b).slots();
                if (p < parts) {
                    b++;
                }
            }
            free = Math.max(0, -s);
            used = true;
        }
        List<String> spare = new ArrayList<>();
        for (Bin bin : bins) {
            if (!out.containsKey(bin.key())) {
                spare.add(bin.key());
            }
        }
        return new Result(out, unplaced, spare);
    }

    /** Containers needed for {@code stacks}, using bins from index {@code from} (a 27-slot size past the end). */
    private static int containersFor(int stacks, List<Bin> bins, int from) {
        int n = 0;
        for (int left = stacks; left > 0; n++) {
            left -= from + n < bins.size() ? Math.max(1, bins.get(from + n).slots()) : 27;
        }
        return n;
    }
}
