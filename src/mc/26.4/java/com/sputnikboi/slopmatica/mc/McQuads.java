package com.sputnikboi.slopmatica.mc;

import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.function.Function;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.ARGB;
import org.joml.Vector3fc;

/**
 * Writing block and fluid quads into a vertex buffer (DefaultVertexFormat.BLOCK). One copy per Minecraft version.
 * 26.4 dropped VertexConsumer.putBlockBakedQuad (chunks got their own compact format) and hands fluids out as
 * quads, so this does what 26.3's built-ins did: colour = tint scaled by the face's shading.
 */
public final class McQuads {
    private McQuads() {
    }

    public static void putBlockQuad(VertexConsumer out, float x, float y, float z, BakedQuad quad, QuadInstance instance) {
        Vector3fc normal = quad.direction().getUnitVec3f();
        int lightEmission = quad.materialInfo().lightEmission();
        int tint = instance.getColor();
        for (int vertex = 0; vertex < 4; vertex++) {
            Vector3fc pos = quad.position(vertex);
            long uv = quad.packedUV(vertex);
            out.addVertex(pos.x() + x, pos.y() + y, pos.z() + z, ARGB.scaleRGB(tint, instance.getBrightness(vertex)),
                UVPair.unpackU(uv), UVPair.unpackV(uv), instance.overlayCoords(), instance.getLightCoordsWithEmission(vertex, lightEmission),
                normal.x(), normal.y(), normal.z());
        }
    }

    /** A fluid renderer output writing each layer's quads into the buffer the function picks. */
    public static FluidRenderer.Output fluidOutput(Function<ChunkSectionLayer, VertexConsumer> target) {
        return (layer, x, y, z, quad, tint, brightness, lightCoords) -> {
            VertexConsumer out = target.apply(layer);
            Vector3fc normal = quad.direction().getUnitVec3f();
            int color = ARGB.scaleRGB(tint, brightness);
            for (int vertex = 0; vertex < 4; vertex++) {
                Vector3fc pos = quad.position(vertex);
                long uv = quad.packedUV(vertex);
                out.addVertex(pos.x() + x, pos.y() + y, pos.z() + z, color, UVPair.unpackU(uv), UVPair.unpackV(uv),
                    OverlayTexture.NO_OVERLAY, lightCoords, normal.x(), normal.y(), normal.z());
            }
        };
    }
}
