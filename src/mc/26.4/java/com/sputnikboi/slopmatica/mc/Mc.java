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

/**
 * Small things that are spelled differently in each Minecraft version. Every version has its own copy of this
 * class (src/mc/&lt;version&gt;/java) with the same methods.
 */
public final class Mc {
    /** The Minecraft version this copy of the mod was built for, e.g. for asking the update server. */
    public static final String VERSION = "26.4";

    private Mc() {
    }

    public static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /** The colour the game tints things dyed this colour (ARGB). */
    public static int dyeColor(DyeColor dye) {
        return net.minecraft.util.CommonColors.TEXTURE_TINT_COLORS.pick(dye);
    }

    public static SimpleSoundInstance uiSound(Holder<SoundEvent> sound, float pitch) {
        return SimpleSoundInstance.forUI(sound, pitch, 0.25F);
    }

    public static void setVisible(AbstractWidget widget, boolean visible) {
        widget.setVisible(visible);
    }

    public static Item bucket(FluidState fluid) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(fluid.getType().getBucket());
    }

    public static KeyEvent keyEvent(int key, int scancode, int modifiers) {
        return new KeyEvent(key, scancode, modifiers, false);
    }

    /** Swings the arm as vanilla does after a right click whose result the client predicted. */
    public static void swingAfterUse(LocalPlayer player, InteractionHand hand, ItemStack used, InteractionResult result) {
        if (result instanceof InteractionResult.Success success && success.swingSource() == InteractionResult.SwingSource.PREDICTED) {
            player.swing(hand, used.getInteractAnimation(), false);
        }
    }

    /** Whether using the item on a block can turn it into another (axes, shovels, hoes...). */
    public static boolean isBlockTool(ItemStack stack) {
        return stack.has(net.minecraft.core.component.DataComponents.BLOCK_TRANSFORMER);
    }

    /** What using the tool on the top face of the block at pos makes of it, or null if nothing. */
    public static @Nullable BlockState toolResult(ItemStack stack, Level level, BlockPos pos) {
        var transformer = stack.get(net.minecraft.core.component.DataComponents.BLOCK_TRANSFORMER);
        if (transformer == null) {
            return null;
        }
        // As the tool does it: the first transformation that applies wins.
        for (var data : transformer.value().transforms()) {
            if (data.disallowedFaces().contains(net.minecraft.core.Direction.UP)) {
                continue;
            }
            BlockState state = data.blockStateProvider().value().getOptionalState(level, level.getRandom(), pos);
            if (state != null) {
                return state;
            }
        }
        return null;
    }
}
