package com.sputnikboi.slopmatica.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import java.util.Map;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.WeatheringCopper;

/**
 * Small things that are spelled differently in each Minecraft version. Every version has its own copy of this
 * class (src/mc/&lt;version&gt;/java) with the same methods.
 */
public final class Mc {
    /** The Minecraft version this copy of the mod was built for, e.g. for asking the update server. */
    public static final String VERSION = "26.2";

    private Mc() {
    }

    public static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /** The colour the game tints things dyed this colour (ARGB). */
    public static int dyeColor(DyeColor dye) {
        return dye.getTextureDiffuseColor();
    }

    public static SimpleSoundInstance uiSound(Holder<SoundEvent> sound, float pitch) {
        return SimpleSoundInstance.forUI(sound, pitch);
    }

    public static void setVisible(AbstractWidget widget, boolean visible) {
        widget.visible = visible;
    }

    public static Item bucket(FluidState fluid) {
        return fluid.getType().getBucket();
    }

    public static KeyEvent keyEvent(int key, int scancode, int modifiers) {
        return new KeyEvent(key, scancode, modifiers);
    }

    /** Swings the arm as vanilla does after a right click whose result the client predicted. */
    public static void swingAfterUse(LocalPlayer player, InteractionHand hand, ItemStack used, InteractionResult result) {
        if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.CLIENT) {
            player.swing(hand);
        }
    }

    /** Whether using the item on a block can turn it into another (axes, shovels, hoes...). */
    public static boolean isBlockTool(ItemStack stack) {
        return stack.getItem() instanceof AxeItem || stack.getItem() instanceof ShovelItem || stack.getItem() instanceof HoeItem;
    }

    /** What using the tool on the top face of the block at pos makes of it, or null if nothing (26.2's tools are code, not data). */
    public static @Nullable BlockState toolResult(ItemStack stack, Level level, BlockPos pos) {
        BlockState have = level.getBlockState(pos);
        boolean airAbove = level.getBlockState(pos.above()).isAir();
        if (stack.getItem() instanceof AxeItem) {
            Block stripped = Tables.strippables().get(have.getBlock());
            if (stripped != null) {
                return stripped.defaultBlockState().setValue(RotatedPillarBlock.AXIS, have.getValue(RotatedPillarBlock.AXIS));
            }
            var scraped = WeatheringCopper.getPrevious(have);
            if (scraped.isPresent()) {
                return scraped.get();
            }
            Block unwaxed = HoneycombItem.WAX_OFF_BY_BLOCK.get().get(have.getBlock());
            return unwaxed == null ? null : unwaxed.withPropertiesOf(have);
        }
        if (stack.getItem() instanceof ShovelItem) {
            BlockState flat = Tables.flattenables().get(have.getBlock());
            return flat != null && airAbove ? flat : null;
        }
        if (stack.getItem() instanceof HoeItem) {
            if (have.is(Blocks.ROOTED_DIRT)) {
                return Blocks.DIRT.defaultBlockState();
            }
            if (!airAbove) {
                return null;
            }
            if (have.is(Blocks.GRASS_BLOCK) || have.is(Blocks.DIRT_PATH) || have.is(Blocks.DIRT)) {
                return Blocks.FARMLAND.defaultBlockState();
            }
            return have.is(Blocks.COARSE_DIRT) ? Blocks.DIRT.defaultBlockState() : null;
        }
        return null;
    }

    /** Reads the tools' protected lookup tables; never instantiated. */
    private abstract static class Tables extends AxeItem {
        private Tables() {
            super(null, 0, 0, null);
        }

        static Map<Block, Block> strippables() {
            return STRIPPABLES;
        }

        static Map<Block, BlockState> flattenables() {
            return Shovel.flattenables();
        }

        private abstract static class Shovel extends ShovelItem {
            private Shovel() {
                super(null, 0, 0, null);
            }

            static Map<Block, BlockState> flattenables() {
                return FLATTENABLES;
            }
        }
    }

    /** Dev harness only: MouseHandler.onScroll, private in 26.2. */
    public static void devScroll(net.minecraft.client.MouseHandler handler, long window, double x, double y) {
        invoke(handler, "onScroll", new Class<?>[] {long.class, double.class, double.class}, window, x, y);
    }

    /** Dev harness only: KeyboardHandler.keyPress, private in 26.2. */
    public static void devKeyPress(net.minecraft.client.KeyboardHandler handler, long window, int action, net.minecraft.client.input.KeyEvent event) {
        invoke(handler, "keyPress", new Class<?>[] {long.class, int.class, net.minecraft.client.input.KeyEvent.class}, window, action, event);
    }

    private static void invoke(Object target, String name, Class<?>[] types, Object... args) {
        try {
            var method = target.getClass().getDeclaredMethod(name, types);
            method.setAccessible(true);
            method.invoke(target, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(name, e);
        }
    }
}
