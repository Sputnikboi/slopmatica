package com.sputnikboi.slopmatica.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

/**
 * The mod's own render pipelines, and the few GPU calls that are spelled differently in each Minecraft version.
 * Each version has its own copy of this file (26.3's here, the others in src/mc/&lt;version&gt;/java).
 */
final class SlopmaticaPipelines {
    /**
     * Vanilla lines with a world-space width and a per-pixel distance fade. Vanilla lines are a
     * fixed number of pixels wide, so they look ever thicker next to blocks that shrink with
     * distance; these thin out with their block instead. Up close every block gets an outline; at
     * range thousands of lines would still merge into a solid sheet and hide the ghosts, hence the
     * fade. Its range is a per-draw uniform (see fading_lines.fsh) so the options screen can
     * change it live.
     */
    static final RenderPipeline FADING_LINES = RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
        .withLocation(id("pipeline/fading_lines"))
        .withVertexShader(id("core/fading_lines"))
        .withFragmentShader(id("core/fading_lines"))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        // Pulled a little towards the camera (as vanilla's block outline is), so outlines lying on
        // real blocks' edges don't flicker against them.
        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true, 1.0F, 1.0F))
        .build();

    static final RenderPipeline TRANSLUCENT_BLOCK = RenderPipelines.TRANSLUCENT_BLOCK;
    static final RenderPipeline CUTOUT_BLOCK = RenderPipelines.CUTOUT_BLOCK;

    private SlopmaticaPipelines() {
    }

    static void use(RenderPass pass, RenderPipeline pipeline) {
        pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
    }

    static GpuTextureView blockAtlas(Minecraft mc) {
        return mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView();
    }

    /** A pass drawing into these targets, keeping what's in them. */
    static RenderPass openPass(Supplier<String> label, GpuTextureView color, GpuTextureView depth) {
        return RenderSystem.getDevice().createCommandEncoder().createRenderPass(label, color, Optional.empty(), depth, OptionalDouble.empty());
    }

    /** Copies the texture into the buffer, then runs {@code then} once the copy has finished on the GPU. */
    static void copyToBuffer(GpuTexture texture, GpuBuffer buffer, Runnable then) {
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(texture, buffer, 0L, then, 0);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("slopmatica", path);
    }
}
