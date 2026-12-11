package com.sputnikboi.slopmatica.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * Lines drawn over everything, blocks included, and blended: for outlines that should show through
 * walls (the selection, the break list). Drawn faint, with a stronger depth-tested pass on top, so
 * the parts you can see directly stand out from the hidden ones. (26.2: no order-independent transparency yet.)
 */
public final class SeeThroughLines {
    public static final RenderPipeline PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
        .withLocation(Identifier.fromNamespaceAndPath("slopmatica", "pipeline/lines_see_through"))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .build());

    /** Through blocks. */
    public static final RenderType HIDDEN = RenderType.create("slopmatica_lines_see_through",
        RenderSetup.builder(PIPELINE).setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup());

    /**
     * Where nothing is in front: blended, depth-tested, and pulled a little towards the camera (as
     * vanilla's block outline is) so lines lying on block faces don't flicker against them.
     */
    public static final RenderPipeline VISIBLE_PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.LINES_SNIPPET)
        .withLocation(Identifier.fromNamespaceAndPath("slopmatica", "pipeline/lines_translucent_depth_bias"))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 1.0F, 1.0F))
        .build());

    public static final RenderType VISIBLE = RenderType.create("slopmatica_lines_translucent_depth_bias",
        RenderSetup.builder(VISIBLE_PIPELINE)
            .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup());

    /** Solid lines (out playing), with the same pull towards the camera. */
    public static final RenderType SOLID = RenderType.create("slopmatica_lines_depth_bias", RenderSetup.builder(RenderPipelines.LINES_DEPTH_BIAS)
        .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET).createRenderSetup());

    /** How strong each pass is drawn, as a share of the colour's own alpha. */
    public static final float HIDDEN_ALPHA = 0.35F, VISIBLE_ALPHA = 0.8F;

    private SeeThroughLines() {
    }

    /** Loads the class, registering the pipeline with the others before the game compiles them. */
    public static void init() {
    }

    public static int fade(int color, float by) {
        return Math.round((color >>> 24) * by) << 24 | (color & 0xFFFFFF);
    }
}
