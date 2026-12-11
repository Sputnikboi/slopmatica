package com.sputnikboi.slopmatica.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Lines drawn over everything, blocks included, and blended: for outlines that should show through
 * walls (the selection, the break list). Drawn faint, with a stronger depth-tested pass on top, so
 * the parts you can see directly stand out from the hidden ones.
 *
 * <p>26.4's copy (src/main has 26.3's). Blended world geometry goes through the order-independent
 * transparency passes when improved transparency is on, one pipeline per stage; the stages' own depth
 * test is replaced with this type's so hidden lines still show.
 */
public final class SeeThroughLines {
    /** Through blocks. */
    public static final RenderType HIDDEN = RenderType.create("slopmatica_lines_see_through",
        RenderSetup.builder(new Lines("lines_see_through", new DepthStencilState(CompareOp.ALWAYS_PASS, false))::pipeline)
            .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup());

    /**
     * Where nothing is in front: blended, depth-tested, and pulled a little towards the camera (as
     * vanilla's block outline is) so lines lying on block faces don't flicker against them.
     */
    public static final RenderType VISIBLE = RenderType.create("slopmatica_lines_translucent_depth_bias",
        RenderSetup.builder(new Lines("lines_translucent_depth_bias", new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 1.0F, 1.0F))::pipeline)
            .setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup());

    /** Solid lines (out playing), with the same pull towards the camera. */
    public static final RenderType SOLID = RenderTypes.LINES_DEPTH_BIAS;

    /** How strong each pass is drawn, as a share of the colour's own alpha. */
    public static final float HIDDEN_ALPHA = 0.35F, VISIBLE_ALPHA = 0.8F;

    private SeeThroughLines() {
    }

    /** Loads the class (kept for 26.3, where pipelines are registered before the game compiles them). */
    public static void init() {
    }

    public static int fade(int color, float by) {
        return Math.round((color >>> 24) * by) << 24 | (color & 0xFFFFFF);
    }

    /** Vanilla's line shaders, blended, with one depth test for every stage; pipelines made once and kept. */
    private static final class Lines {
        private final String name;
        private final DepthStencilState depth;
        private final RenderPipeline plain;
        private final Map<OitStage, RenderPipeline> oit = new EnumMap<>(OitStage.class);

        Lines(String name, DepthStencilState depth) {
            this.name = name;
            this.depth = depth;
            this.plain = builder().withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)).withDepthStencilState(depth)
                .withLocation(Identifier.fromNamespaceAndPath("slopmatica", "pipeline/" + name)).build();
        }

        RenderPipeline pipeline(@Nullable OitStage stage) {
            if (stage == null) {
                return plain;
            }
            return oit.computeIfAbsent(stage, s -> builder()
                .withSnippet(switch (s) {
                    case DEPTH_BOUNDS -> RenderPipelines.OIT_DEPTH_BOUNDS_SNIPPET;
                    case TRANSMITTANCE -> RenderPipelines.OIT_TRANSMITTANCE_SNIPPET;
                    case ACCUMULATE -> RenderPipelines.OIT_ACCUMULATE_SNIPPET;
                })
                .withDepthStencilState(depth)
                .withLocation(Identifier.fromNamespaceAndPath("slopmatica", "pipeline/oit_" + s.name().toLowerCase(Locale.ROOT) + "_" + name))
                .build());
        }

        private static RenderPipeline.Builder builder() {
            return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                .withVertexShader("core/rendertype_lines")
                .withFragmentShader("core/rendertype_lines")
                .withCull(false)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_NORMAL_LINE_WIDTH)
                .withPrimitiveTopology(PrimitiveTopology.LINES);
        }
    }
}
