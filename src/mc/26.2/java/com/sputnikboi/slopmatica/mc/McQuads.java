package com.sputnikboi.slopmatica.mc;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.Function;
import net.minecraft.client.renderer.block.FluidRenderer;
import com.mojang.blaze3d.vertex.QuadInstance;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.geometry.BakedQuad;

/** Writing block and fluid quads into a vertex buffer (DefaultVertexFormat.BLOCK). One copy per Minecraft version. */
public final class McQuads {
    private McQuads() {
    }

    public static void putBlockQuad(VertexConsumer out, float x, float y, float z, BakedQuad quad, QuadInstance instance) {
        out.putBlockBakedQuad(x, y, z, quad, instance);
    }

    /** A fluid renderer output writing each layer's quads into the buffer the function picks. */
    public static FluidRenderer.Output fluidOutput(Function<ChunkSectionLayer, VertexConsumer> target) {
        return target::apply;
    }
}
