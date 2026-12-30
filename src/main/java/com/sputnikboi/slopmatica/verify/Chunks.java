package com.sputnikboi.slopmatica.verify;

import net.minecraft.world.level.Level;

/** Whether the client really has a chunk. {@code ClientLevel.hasChunk} always says yes, and a chunk that isn't there reads as air. */
public final class Chunks {
    private Chunks() {
    }

    public static boolean loaded(Level level, int chunkX, int chunkZ) {
        return level.getChunkSource().hasChunk(chunkX, chunkZ);
    }
}
