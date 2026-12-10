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
