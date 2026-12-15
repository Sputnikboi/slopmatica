package com.sputnikboi.slopmatica.verify;

import com.sputnikboi.slopmatica.SlopmaticaActions;
import com.sputnikboi.slopmatica.SlopmaticaKeys;
import com.sputnikboi.slopmatica.config.SlopmaticaConfig;
import com.sputnikboi.slopmatica.placement.Layers;
import com.sputnikboi.slopmatica.placement.Placement;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Auto Next Layer: in a layer view, once the last missing block of the current layer is placed,
 * the view moves up to the next layer that still has blocks to place (finished and empty layers
 * are skipped; at the top of the build it stays). Only the moment a layer gets finished counts,
 * so picking a layer that is already done (to look at it) doesn't send you on. Blocks of the wrong
 * kind or facing don't hold it back: they are placed, just wrong, and still show when you go back
 * down. Only builds near you count: one shown elsewhere in the world (perhaps in chunks that
 * aren't loaded, which read as empty) mustn't hold your layer up.
 */
public final class AutoLayer {
    public static final AutoLayer INSTANCE = new AutoLayer();

    /** How often the layer is checked, in ticks. */
    private static final int EVERY = 5;
    /** How far (blocks, sideways) a build's box may be from you and still count. */
    private static final int NEAR = 32;

    private int ticks;
    /** The layer last checked, and whether it still had missing blocks then. */
    private int checkedLayer = Integer.MIN_VALUE;
    private Layers.Mode checkedMode;
    private boolean hadMissing;

    private AutoLayer() {
    }

    public void tick(Minecraft mc) {
        Layers layers = Layers.INSTANCE;
        if (!SlopmaticaConfig.get().autoLayer || layers.mode() == Layers.Mode.ALL || mc.level == null || mc.player == null || ++ticks < EVERY) {
            return;
        }
        ticks = 0;
        List<Placement.Transform> transforms = near(mc, SchematicRaycast.visibleTransforms(mc.level));
        int layer = layers.layer();
        int missing = missing(mc.level, transforms, layer, true);
        boolean finished = layer == checkedLayer && layers.mode() == checkedMode && hadMissing && missing == 0;
        checkedLayer = layer;
        checkedMode = layers.mode();
        hadMissing = missing > 0;
        if (!finished || transforms.isEmpty()) {
            return;
        }
        int top = transforms.stream().mapToInt(t -> t.worldBounds().maxY()).max().orElse(layer);
        for (int y = layer + 1; y <= top; y++) {
            if (missing(mc.level, transforms, y, false) > 0) {
                layers.setLayer(y);
                SlopmaticaActions.actionBar(Component.translatable("slopmatica.layers.auto", layer).append(" · ").append(SlopmaticaKeys.layersMessage())
                    .withColor(SlopmaticaActions.ACCENT));
                checkedLayer = Integer.MIN_VALUE;
                return;
            }
        }
        SlopmaticaActions.actionBar(Component.translatable("slopmatica.layers.auto_done", layer).withColor(SlopmaticaActions.ACCENT));
    }

    /** Dev harness: what the check counts at a height. */
    public static int devMissing(Minecraft mc, int y, boolean shown) {
        return mc.level == null || mc.player == null ? -1 : missing(mc.level, near(mc, SchematicRaycast.visibleTransforms(mc.level)), y, shown);
    }

    /** The builds near you (the build view's camera when it's detached). */
    private static List<Placement.Transform> near(Minecraft mc, List<Placement.Transform> transforms) {
        com.sputnikboi.slopmatica.view.PlacementView view = com.sputnikboi.slopmatica.view.PlacementView.INSTANCE;
        net.minecraft.world.phys.Vec3 at = view.freecam() ? view.eye() : mc.player.position();
        return transforms.stream().filter(t -> {
            BoundingBox b = t.worldBounds();
            double dx = Math.max(0, Math.max(b.minX() - at.x, at.x - (b.maxX() + 1)));
            double dz = Math.max(0, Math.max(b.minZ() - at.z, at.z - (b.maxZ() + 1)));
            return dx <= NEAR && dz <= NEAR;
        }).toList();
    }

    /**
     * Schematic blocks at this height not placed yet, over the given placements. {@code shown}: as the layer view
     * shows them; else as they'd show with that layer in view (materials hidden still don't count).
     */
    private static int missing(ClientLevel level, List<Placement.Transform> transforms, int y, boolean shown) {
        int missing = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Placement.Transform t : transforms) {
            BoundingBox box = t.worldBounds();
            if (y < box.minY() || y > box.maxY()) {
                continue;
            }
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                for (int x = box.minX(); x <= box.maxX(); x++) {
                    BlockState want = shown ? t.shownStateAt(x, y, z) : t.shownStateAtAnyLayer(x, y, z);
                    if (want != null && !want.isAir() && BlockMatcher.compare(want, level.getBlockState(pos.set(x, y, z))) == BlockStatus.MISSING) {
                        missing++;
                    }
                }
            }
        }
        return missing;
    }
}
