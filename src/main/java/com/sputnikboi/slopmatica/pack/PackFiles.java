package com.sputnikboi.slopmatica.pack;

import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Names and versions of the Fruitbowl resource pack's zips in the resourcepacks folder. The mod saves
 * them as the website names its downloads ({@code Fruitbowl v13.2.zip}), so a copy someone downloaded
 * from the site by hand counts as installed too.
 */
public final class PackFiles {
    private static final Pattern FILE = Pattern.compile("Fruitbowl (v?\\d+(?:\\.\\d+)*)\\.zip");
    /** Minecraft's id for a zip in the resourcepacks folder. */
    public static final String ID_PREFIX = "file/";

    private PackFiles() {
    }

    public static String fileName(String version) {
        return "Fruitbowl " + version + ".zip";
    }

    public static String packId(String version) {
        return ID_PREFIX + fileName(version);
    }

    /** The version a file name is for, or null if it isn't a Fruitbowl pack zip. */
    public static @Nullable String versionOf(String fileName) {
        Matcher m = FILE.matcher(fileName);
        return m.matches() ? m.group(1) : null;
    }

    /** The version a pack id is for ({@code file/Fruitbowl v13.2.zip}), or null. */
    public static @Nullable String versionOfId(String id) {
        return id.startsWith(ID_PREFIX) ? versionOf(id.substring(ID_PREFIX.length())) : null;
    }

    /** Whether version a is newer than b: dotted numbers, a leading "v" ignored ("v13.10" > "v13.9"). */
    public static boolean newer(String a, String b) {
        int[] x = parts(a), y = parts(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int xi = i < x.length ? x[i] : 0, yi = i < y.length ? y[i] : 0;
            if (xi != yi) {
                return xi > yi;
            }
        }
        return false;
    }

    /** The newest of some versions, or null for none. */
    public static @Nullable String newest(Collection<String> versions) {
        String best = null;
        for (String v : versions) {
            if (best == null || newer(v, best)) {
                best = v;
            }
        }
        return best;
    }

    /**
     * The selected resource packs with every Fruitbowl pack swapped for {@code newId}: it takes the place
     * of the first one (so the player's pack order is kept) and the rest are dropped. With none selected,
     * it is added on top only if {@code addIfNone}.
     */
    public static List<String> withPack(List<String> selected, String newId, boolean addIfNone) {
        List<String> out = new java.util.ArrayList<>(selected.size() + 1);
        boolean placed = false;
        for (String id : selected) {
            if (id.equals(newId) || versionOfId(id) != null) {
                if (!placed) {
                    out.add(newId);
                    placed = true;
                }
            } else {
                out.add(id);
            }
        }
        if (!placed && addIfNone) {
            out.add(newId); // Last is on top.
        }
        return out;
    }

    private static int[] parts(String version) {
        String v = version.startsWith("v") || version.startsWith("V") ? version.substring(1) : version;
        String[] p = v.split("\\.");
        int[] out = new int[p.length];
        for (int i = 0; i < p.length; i++) {
            try {
                out[i] = Integer.parseInt(p[i]);
            } catch (NumberFormatException e) {
                out[i] = 0;
            }
        }
        return out;
    }
}
