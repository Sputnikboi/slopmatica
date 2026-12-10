package com.sputnikboi.slopmatica.inventory;

/** Pure colour maths for sorting by colour: average a texture, then place a colour on a rainbow. */
public final class ColorKey {
    /** No colour known: sorts after everything else. */
    public static final int UNKNOWN = -1;
    private static final int HUE_STEPS = 24; // 15 degrees each

    private ColorKey() {
    }

    /** Average RGB of the mostly-opaque pixels (ARGB ints), or UNKNOWN if there are none. */
    public static int average(int[] argb) {
        long r = 0, g = 0, b = 0, n = 0;
        for (int p : argb) {
            if ((p >>> 24) < 128) {
                continue;
            }
            r += (p >> 16) & 0xFF;
            g += (p >> 8) & 0xFF;
            b += p & 0xFF;
            n++;
        }
        return n == 0 ? UNKNOWN : (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }

    /**
     * Sort key, smaller first: colours red, orange, yellow, green, blue, purple, pink (light before dark
     * within a hue band), then greys white to black, then UNKNOWN.
     */
    public static long key(int rgb) {
        if (rgb == UNKNOWN) {
            return Long.MAX_VALUE;
        }
        float r = (rgb >> 16 & 0xFF) / 255F, g = (rgb >> 8 & 0xFF) / 255F, b = (rgb & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float sat = max == 0 ? 0 : (max - min) / max;
        int dark = Math.round((1 - max) * 1000); // brighter first
        if (sat < 0.2F || max < 0.12F) {
            return 1L << 40 | dark;
        }
        float hue;
        if (max == r) {
            hue = 60 * ((g - b) / (max - min));
        } else if (max == g) {
            hue = 60 * ((b - r) / (max - min) + 2);
        } else {
            hue = 60 * ((r - g) / (max - min) + 4);
        }
        hue = (hue + 360 + 7.5F) % 360; // so pure red (0) sits in the first band, not split by the wrap
        return (long) (hue / 360 * HUE_STEPS) << 20 | dark;
    }
}
