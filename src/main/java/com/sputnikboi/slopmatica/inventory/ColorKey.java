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
     * The colour a person would call the texture: pixels are binned by hue (greys in a bin of their own), each pixel
     * counting by how colourful it is, and the average of the heaviest bin wins. A poppy is red, not red-plus-stem brown.
     */
    public static int dominant(int[] argb) {
        int bins = 13; // 12 hues + grey
        double[] weight = new double[bins];
        long[][] sum = new long[bins][4];
        for (int p : argb) {
            if ((p >>> 24) < 128) {
                continue;
            }
            int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
            int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
            float sat = max == 0 ? 0 : (max - min) / (float) max;
            int bin;
            double w;
            if (sat < 0.2F || max < 30) {
                bin = 12;
                w = 0.5;
            } else {
                float hue = max == r ? 60F * (g - b) / (max - min) : max == g ? 60F * (b - r) / (max - min) + 120 : 60F * (r - g) / (max - min) + 240;
                bin = (int) (((hue + 360 + 15) % 360) / 30);
                w = sat;
            }
            weight[bin] += w;
            sum[bin][0] += r;
            sum[bin][1] += g;
            sum[bin][2] += b;
            sum[bin][3]++;
        }
        int best = -1;
        for (int i = 0; i < bins; i++) {
            if (sum[i][3] > 0 && (best < 0 || weight[i] > weight[best])) {
                best = i;
            }
        }
        if (best < 0) {
            return UNKNOWN;
        }
        long n = sum[best][3];
        return (int) (sum[best][0] / n) << 16 | (int) (sum[best][1] / n) << 8 | (int) (sum[best][2] / n);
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

    /** Colour groups for the storage scan, in rainbow order. */
    public enum Name {
        RED, ORANGE, BROWN, YELLOW, GREEN, CYAN, BLUE, PURPLE, PINK, WHITE, LIGHT_GRAY, GRAY, BLACK, NONE
    }

    /** The colour word a person would use for this colour. */
    public static Name name(int rgb) {
        if (rgb == UNKNOWN) {
            return Name.NONE;
        }
        float r = (rgb >> 16 & 0xFF) / 255F, g = (rgb >> 8 & 0xFF) / 255F, b = (rgb & 0xFF) / 255F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float sat = max == 0 ? 0 : (max - min) / max;
        if (sat < 0.2F || max < 0.12F) {
            return max > 0.8F ? Name.WHITE : max > 0.55F ? Name.LIGHT_GRAY : max > 0.28F ? Name.GRAY : Name.BLACK;
        }
        float hue = max == r ? 60 * ((g - b) / (max - min)) : max == g ? 60 * ((b - r) / (max - min) + 2) : 60 * ((r - g) / (max - min) + 4);
        hue = (hue + 360) % 360;
        if (hue >= 15 && hue < 50 && (max < 0.65F || sat < 0.45F)) {
            return Name.BROWN; // Dark or dull orange: wood, dirt, leather.
        }
        if (hue < 15 || hue >= 345) {
            return Name.RED;
        }
        return hue < 40 ? Name.ORANGE : hue < 70 ? Name.YELLOW : hue < 165 ? Name.GREEN : hue < 200 ? Name.CYAN
            : hue < 255 ? Name.BLUE : hue < 290 ? Name.PURPLE : Name.PINK;
    }
}
