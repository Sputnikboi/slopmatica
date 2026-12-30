package com.sputnikboi.slopmatica.placement;

import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.SideChainPart;
import net.minecraft.world.level.block.state.properties.StairsShape;

/**
 * Mirrors block states. Vanilla's own {@code BlockState.mirror} turns blocks the right way but leaves "left" and "right"
 * as they were on double chests, connected shelves and (depending on the direction) corner stairs, which
 * tears chests in two and bends corners the wrong way. In a mirror, left is always right.
 */
public final class Mirrors {
    private Mirrors() {
    }

    public static BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) {
            return state;
        }
        if (state.hasProperty(BlockStateProperties.STAIRS_SHAPE) && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, mirror.mirror(state.getValue(BlockStateProperties.HORIZONTAL_FACING)))
                .setValue(BlockStateProperties.STAIRS_SHAPE, switch (state.getValue(BlockStateProperties.STAIRS_SHAPE)) {
                    case STRAIGHT -> StairsShape.STRAIGHT;
                    case INNER_LEFT -> StairsShape.INNER_RIGHT;
                    case INNER_RIGHT -> StairsShape.INNER_LEFT;
                    case OUTER_LEFT -> StairsShape.OUTER_RIGHT;
                    case OUTER_RIGHT -> StairsShape.OUTER_LEFT;
                });
        }
        BlockState out = state.mirror(mirror);
        if (out.hasProperty(BlockStateProperties.CHEST_TYPE)) {
            ChestType type = state.getValue(BlockStateProperties.CHEST_TYPE);
            out = out.setValue(BlockStateProperties.CHEST_TYPE, type == ChestType.LEFT ? ChestType.RIGHT : type == ChestType.RIGHT ? ChestType.LEFT : type);
        }
        if (out.hasProperty(BlockStateProperties.SIDE_CHAIN_PART)) {
            SideChainPart part = state.getValue(BlockStateProperties.SIDE_CHAIN_PART);
            out = out.setValue(BlockStateProperties.SIDE_CHAIN_PART, part == SideChainPart.LEFT ? SideChainPart.RIGHT : part == SideChainPart.RIGHT ? SideChainPart.LEFT : part);
        }
        return out;
    }
}
