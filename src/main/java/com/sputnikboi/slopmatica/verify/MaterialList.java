package com.sputnikboi.slopmatica.verify;

import com.sputnikboi.slopmatica.placement.Placement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

/**
 * The items a placement needs: how many of each in total, how many are still missing from the
 * world, and how many the player is carrying. Counted in items, not blocks: a double slab is two
 * slabs, three candles in one block are three candles, a door or bed counts once. Fluid sources
 * (including the water in waterlogged blocks) count as their bucket.
 */
public final class MaterialList {
    /** Blocks that hold several of their item, by the property that says how many. */
    private static final IntegerProperty[] STACKED = {
        BlockStateProperties.CANDLES, BlockStateProperties.PICKLES, BlockStateProperties.EGGS,
        BlockStateProperties.LAYERS, BlockStateProperties.FLOWER_AMOUNT, BlockStateProperties.SEGMENT_AMOUNT,
    };

    /** {@code icon}: the item as shown, e.g. a player head with its skin. */
    public record Entry(Item item, int total, int missing, int have, ItemStack icon) {
    }

    private final List<Entry> entries;
    private final int totalItems;
    private final int missingItems;
    /** Blocks in chunks the client hasn't loaded; their status is unknown, so they count as missing. */
    private final int unloaded;

    private MaterialList(List<Entry> entries, int totalItems, int missingItems, int unloaded) {
        this.entries = entries;
        this.totalItems = totalItems;
        this.missingItems = missingItems;
        this.unloaded = unloaded;
    }

    /** Client thread: reads the live world. */
    public static MaterialList count(Placement placement, ClientLevel level, Inventory inventory) {
        return Live.count(placement, level).list(inventory);
    }

    /**
     * A placement's counts from the world, kept up to date block by block ({@link #blockChanged})
     * rather than recounted: counting a big build takes a while. Render thread only.
     */
    public static final class Live {
        /** The transform counted; the placement moved if it has another one now. */
        public final Placement.Transform transform;
        /** Item -> {total, missing}. */
        private final Map<Item, int[]> counts = new LinkedHashMap<>();
        private final Map<Item, ItemStack> icons = new java.util.HashMap<>();
        private int unloaded;
        private boolean valid = true;
        private int version;

        private Live(Placement.Transform transform) {
            this.transform = transform;
        }

        public static Live count(Placement placement, ClientLevel level) {
            Placement.Transform t = placement.transform();
            Live live = new Live(t);
            BoundingBox box = t.worldBounds();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = box.minX(); x <= box.maxX(); x++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    boolean loaded = Chunks.loaded(level, SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
                    for (int y = box.minY(); y <= box.maxY(); y++) {
                        BlockState want = t.stateAt(x, y, z);
                        if (want == null || want.isAir()) {
                            continue;
                        }
                        Item bucket = bucketFor(want);
                        if (bucket != null) {
                            int[] c = live.counts.computeIfAbsent(bucket, k -> new int[2]);
                            c[0]++;
                            if (!loaded || fluidMissing(want, level.getBlockState(pos.set(x, y, z)))) {
                                c[1]++;
                            }
                        }
                        BlockState have = loaded ? level.getBlockState(pos.set(x, y, z)) : null;
                        Item plant = pottedFor(want);
                        if (plant != null) {
                            int[] c = live.counts.computeIfAbsent(plant, k -> new int[2]);
                            c[0]++;
                            c[1] += pottedMissing(want, have) ? 1 : 0;
                        }
                        Item item = itemFor(want);
                        int n = itemCount(want);
                        if (item == Items.AIR || n == 0) {
                            continue;
                        }
                        if (want.getBlock() instanceof net.minecraft.world.level.block.AbstractSkullBlock && !live.icons.containsKey(item)) {
                            // Heads look like their owner: take the skin from the first one's data.
                            live.icons.put(item, iconWithData(item, want, t.tileEntityAt(x, y, z), pos.set(x, y, z), level));
                        }
                        int[] c = live.counts.computeIfAbsent(item, k -> new int[2]);
                        c[0] += n;
                        c[1] += shortfall(want, have);
                        if (!loaded) {
                            live.unloaded++;
                        }
                    }
                }
            }
            return live;
        }

        /** False once a chunk in it loaded or unloaded: count again. */
        public boolean valid() {
            return valid;
        }

        /** Goes up with every change to the counts. */
        public int version() {
            return version;
        }

        /** A block in the world changed: adjust what it counts as missing. */
        public void blockChanged(BlockPos pos, BlockState old, BlockState now) {
            if (!valid || !transform.worldBounds().isInside(pos)) {
                return;
            }
            BlockState want = transform.stateAt(pos.getX(), pos.getY(), pos.getZ());
            if (want == null || want.isAir()) {
                return;
            }
            Item bucket = bucketFor(want);
            if (bucket != null) {
                int d = (fluidMissing(want, now) ? 1 : 0) - (fluidMissing(want, old) ? 1 : 0);
                if (d != 0) {
                    counts.computeIfAbsent(bucket, k -> new int[2])[1] += d;
                    version++;
                }
            }
            Item plant = pottedFor(want);
            if (plant != null) {
                int d = (pottedMissing(want, now) ? 1 : 0) - (pottedMissing(want, old) ? 1 : 0);
                if (d != 0) {
                    counts.computeIfAbsent(plant, k -> new int[2])[1] += d;
                    version++;
                }
            }
            Item item = itemFor(want);
            if (item == Items.AIR) {
                return;
            }
            int d = shortfall(want, now) - shortfall(want, old);
            if (d != 0) {
                counts.computeIfAbsent(item, k -> new int[2])[1] += d;
                version++;
            }
        }

        public void chunkChanged(int chunkX, int chunkZ) {
            BoundingBox b = transform.worldBounds();
            if (chunkX >= SectionPos.blockToSectionCoord(b.minX()) && chunkX <= SectionPos.blockToSectionCoord(b.maxX())
                && chunkZ >= SectionPos.blockToSectionCoord(b.minZ()) && chunkZ <= SectionPos.blockToSectionCoord(b.maxZ())) {
                valid = false;
            }
        }

        /** The list as it stands, with what the player carries. */
        public MaterialList list(Inventory inventory) {
            Map<Item, Integer> carried = new LinkedHashMap<>();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                if (!stack.isEmpty()) {
                    carried.merge(stack.getItem(), stack.getCount(), Integer::sum);
                }
            }
            List<Entry> entries = new ArrayList<>();
            int total = 0, missing = 0;
            for (Map.Entry<Item, int[]> e : counts.entrySet()) {
                int[] c = e.getValue();
                entries.add(new Entry(e.getKey(), c[0], c[1], carried.getOrDefault(e.getKey(), 0), icons.getOrDefault(e.getKey(), new ItemStack(e.getKey()))));
                total += c[0];
                missing += c[1];
            }
            entries.sort(Comparator.comparingInt(Entry::missing).reversed().thenComparing(Comparator.comparingInt(Entry::total).reversed()));
            return new MaterialList(List.copyOf(entries), total, missing, unloaded);
        }
    }

    /** The item with the components its block entity data gives it (a head's skin, a banner's pattern). */
    private static ItemStack iconWithData(Item item, BlockState state, net.minecraft.nbt.@org.jspecify.annotations.Nullable CompoundTag data,
                                         BlockPos pos, ClientLevel level) {
        ItemStack stack = new ItemStack(item);
        if (data == null) {
            return stack;
        }
        try {
            net.minecraft.nbt.CompoundTag tag = data.copy();
            tag.putInt("x", pos.getX());
            tag.putInt("y", pos.getY());
            tag.putInt("z", pos.getZ());
            var entity = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos.immutable(), state, tag, level.registryAccess());
            if (entity != null) {
                stack.applyComponents(entity.collectComponents());
            }
        } catch (RuntimeException e) {
            // Unreadable data: the plain item will do.
        }
        return stack;
    }

    /**
     * The bucket a block's fluid comes in: water and lava sources, and the water in waterlogged
     * blocks, kelp and the like. Null for flowing fluid, which runs out of the sources by itself.
     */
    public static @Nullable Item bucketFor(BlockState state) {
        FluidState fluid = state.getFluidState();
        if (!fluid.isSource()) {
            return null;
        }
        Item bucket = com.sputnikboi.slopmatica.mc.Mc.bucket(fluid);
        return bucket == Items.AIR ? null : bucket;
    }

    /** True when the world doesn't hold the source the schematic's block has (see {@link #bucketFor}). */
    public static boolean fluidMissing(BlockState want, BlockState have) {
        return !have.getFluidState().isSourceOfType(want.getFluidState().getType());
    }

    /** Blocks with no item of their own that grow or are placed from another one's. */
    private static final Map<Block, Item> GROWN_FROM = Map.of(
        Blocks.KELP_PLANT, Items.KELP, Blocks.TWISTING_VINES_PLANT, Items.TWISTING_VINES, Blocks.WEEPING_VINES_PLANT, Items.WEEPING_VINES,
        Blocks.CAVE_VINES_PLANT, Items.GLOW_BERRIES, Blocks.BAMBOO_SAPLING, Items.BAMBOO);

    /** The item that builds a block, air when none does. A potted plant's is the pot (see {@link #pottedFor}). */
    public static Item itemFor(BlockState state) {
        if (state.getBlock() instanceof FlowerPotBlock) {
            return Items.FLOWER_POT;
        }
        Item grown = GROWN_FROM.get(state.getBlock());
        return grown != null ? grown : state.getBlock().asItem();
    }

    /** The plant in a flower pot, which is an item of its own; null for anything else. */
    public static @Nullable Item pottedFor(BlockState state) {
        if (!(state.getBlock() instanceof FlowerPotBlock pot)) {
            return null;
        }
        Item plant = pot.getPotted().asItem();
        return plant == Items.AIR ? null : plant;
    }

    /** {@code have} null: not loaded, so missing. */
    public static boolean pottedMissing(BlockState want, @Nullable BlockState have) {
        return have == null || have.getBlock() != want.getBlock();
    }

    /** How many of its item a block still takes: all of it, or what is left to add to a slab, candles, snow layers... */
    public static int shortfall(BlockState want, @Nullable BlockState have) {
        int n = itemCount(want);
        if (n == 0 || have == null) {
            return n;
        }
        BlockStatus status = BlockMatcher.compare(want, have);
        boolean there = status == BlockStatus.MATCH || status == BlockStatus.VARIANT
            || want.getBlock() instanceof FlowerPotBlock && have.getBlock() instanceof FlowerPotBlock
            || want.getBlock() instanceof GrowingPlantBlock && have.getBlock() instanceof GrowingPlantBlock && itemFor(want) == itemFor(have);
        return there ? Math.max(0, n - Math.max(1, itemCount(have))) : n;
    }

    /** Whether any of the items is what this block is built from: its item, the plant in its pot or its water. */
    public static boolean usesAny(java.util.Set<Item> items, BlockState state) {
        if (items.contains(itemFor(state))) {
            return true;
        }
        Item plant = pottedFor(state), bucket = bucketFor(state);
        return plant != null && items.contains(plant) || bucket != null && items.contains(bucket);
    }

    /** 1234 -> "1,234 (19×64 + 18)", so you know how many stacks to grab; in stacks of 16 for signs and the like. */
    public static String amount(Item item, int n) {
        return amount(new ItemStack(item).getMaxStackSize(), n);
    }

    static String amount(int max, int n) {
        if (n < max || max == 1) {
            return String.format(java.util.Locale.ROOT, "%,d", n);
        }
        int rest = n % max;
        return String.format(java.util.Locale.ROOT, "%,d (%d×%d%s)", n, n / max, max, rest == 0 ? "" : " + " + rest);
    }

    public static int itemCount(BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return 0;
        }
        if (state.hasProperty(BlockStateProperties.BED_PART) && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
            return 0;
        }
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) {
            return 2;
        }
        for (IntegerProperty property : STACKED) {
            if (state.hasProperty(property)) {
                return state.getValue(property);
            }
        }
        return 1;
    }

    public List<Entry> entries() {
        return entries;
    }

    public int totalItems() {
        return totalItems;
    }

    public int missingItems() {
        return missingItems;
    }

    public int unloaded() {
        return unloaded;
    }
}
