package com.sputnikboi.slopmatica.placement;

/**
 * Layer view, for every placement at once: show everything, a single layer, or everything at or
 * below / at or above a layer (world Y). Applied through {@link Placement.Transform#shownStateAt},
 * so the hologram, outlines, block info and Easy Place all follow it.
 */
public final class Layers {
    public static final Layers INSTANCE = new Layers();

    public enum Mode {
        ALL, SINGLE, BELOW, ABOVE;

        Mode next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    private Mode mode = Mode.ALL;
    private int layer;

    private Layers() {
    }

    public Mode mode() {
        return mode;
    }

    public int layer() {
        return layer;
    }

    public int minY() {
        return switch (mode) {
            case ALL, BELOW -> Integer.MIN_VALUE;
            case SINGLE, ABOVE -> layer;
        };
    }

    public int maxY() {
        return switch (mode) {
            case ALL, ABOVE -> Integer.MAX_VALUE;
            case SINGLE, BELOW -> layer;
        };
    }

    /**
     * Where a layer view should start for someone standing at {@code playerY}: that height, pulled
     * into the selected build's height range so the first thing shown isn't an empty layer.
     */
    public static int startHeight(int playerY) {
        return PlacementManager.INSTANCE.selected()
            .map(p -> Math.clamp(playerY, p.transform().worldBounds().minY(), p.transform().worldBounds().maxY()))
            .orElse(playerY);
    }

    /**
     * "Here", for the layer buttons and keys: the height you're looking from (the free camera's in
     * the build view, your own otherwise), pulled into the selected build like {@link #startHeight}.
     */
    public static int here(net.minecraft.client.Minecraft mc) {
        com.sputnikboi.slopmatica.view.PlacementView view = com.sputnikboi.slopmatica.view.PlacementView.INSTANCE;
        int y = view.freecam() ? net.minecraft.util.Mth.floor(view.eye().y) : mc.player != null ? mc.player.getBlockY() : 0;
        return startHeight(y);
    }

    /** Next mode; {@code here} is the layer to start from when leaving "all". */
    public void cycleMode(int here) {
        if (mode == Mode.ALL) {
            layer = here;
        }
        set(mode.next(), layer);
    }

    public void setMode(Mode mode, int here) {
        if (this.mode == Mode.ALL && mode != Mode.ALL) {
            layer = here;
        }
        set(mode, layer);
    }

    public void move(int by) {
        if (mode != Mode.ALL) {
            set(mode, layer + by);
        }
    }

    public void setLayer(int y) {
        set(mode, y);
    }

    /** The layer to this height; from "all layers", that one layer alone (else nothing would change). */
    public void layerHere(int y) {
        set(mode == Mode.ALL ? Mode.SINGLE : mode, y);
    }

    private String world = "";

    /** Joined a world: another one than last time starts with all layers shown. */
    public void onJoin(String world) {
        if (!world.equals(this.world)) {
            this.world = world;
            mode = Mode.ALL;
        }
    }

    private void set(Mode mode, int layer) {
        this.mode = mode;
        this.layer = layer;
        PlacementManager.INSTANCE.placements().forEach(Placement::refresh);
        PlacementManager.INSTANCE.changed();
    }
}
