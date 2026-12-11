package com.sputnikboi.slopmatica.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.BlockRenderPipelineVariant;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

/**
 * The mod's own render pipelines, and the few GPU calls that are spelled differently in each Minecraft version.
 * This is 26.4's copy (src/main has 26.3's). 26.4 builds pipelines on demand from parameters, and a compiled
 * pipeline belongs to a render-pass subpass.
 */
final class SlopmaticaPipelines {
    /** See 26.3's copy: vanilla lines with a world-space width and a per-pixel distance fade. */
    static final RenderPipeline FADING_LINES = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
        .withVertexShader(id("core/fading_lines"))
        .withFragmentShader(id("core/fading_lines"))
        .withCull(false)
        .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
        .withPrimitiveTopology(PrimitiveTopology.LINES)
        .withLocation(id("pipeline/fading_lines"))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true, 1.0F, 1.0F))
        .build();

    static final RenderPipeline TRANSLUCENT_BLOCK = RenderPipelines.block(new RenderPipelines.BlockParameters(BlockRenderPipelineVariant.TRANSLUCENT, null));
    static final RenderPipeline CUTOUT_BLOCK = RenderPipelines.block(new RenderPipelines.BlockParameters(BlockRenderPipelineVariant.CUTOUT, null));

    private SlopmaticaPipelines() {
    }

    static void use(RenderPass pass, RenderPipeline pipeline) {
        pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
    }

    static GpuTextureView blockAtlas(Minecraft mc) {
        return mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).textureView();
    }

    /** A pass drawing into these targets, keeping what's in them. */
    static RenderPass openPass(Supplier<String> label, GpuTextureView color, GpuTextureView depth) {
        return RenderSystem.getDevice().createCommandEncoder()
            .createRenderPass(label, RenderPassLayouts.COLOR_DEPTH, color, Optional.empty(), depth, OptionalDouble.empty());
    }

    /** Copies the texture into the buffer, then runs {@code then} once the copy has finished on the GPU. */
    static void copyToBuffer(GpuTexture texture, GpuBuffer buffer, Runnable then) {
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(texture, buffer, 0L, 0);
        RenderSystem.queueFencedTask(then);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("slopmatica", path);
    }
}
