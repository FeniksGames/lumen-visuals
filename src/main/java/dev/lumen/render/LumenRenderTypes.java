package dev.lumen.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

import java.util.EnumMap;
import java.util.Map;

/**
 * Свои рендер-типы. Свечение — аддитивное смешивание (SRC_ALPHA, ONE), как у молнии:
 * цвета складываются и «светятся», особенно в темноте. Глубину не пишем, но тест
 * глубины остаётся — эффекты НЕ видны сквозь блоки.
 */
public final class LumenRenderTypes {
	private LumenRenderTypes() {
	}

	private static final RenderPipeline GLOW_COLOR_PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
			.withLocation(Identifier.fromNamespaceAndPath("lumen", "pipeline/glow_color"))
			.withVertexShader("core/position_color")
			.withFragmentShader("core/position_color")
			.withBlend(BlendFunction.LIGHTNING)
			.withDepthWrite(false)
			.withCull(false)
			.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
			.build();

	private static final RenderPipeline GLOW_TEX_PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
			.withLocation(Identifier.fromNamespaceAndPath("lumen", "pipeline/glow_tex"))
			.withVertexShader("core/position_tex_color")
			.withFragmentShader("core/position_tex_color")
			.withSampler("Sampler0")
			.withBlend(BlendFunction.LIGHTNING)
			.withDepthWrite(false)
			.withCull(false)
			.withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
			.build();

	/** Обычная полупрозрачность (не светится) — для China Hat и заливок. */
	private static final RenderPipeline TRANSLUCENT_PIPELINE = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
			.withLocation(Identifier.fromNamespaceAndPath("lumen", "pipeline/translucent_color"))
			.withVertexShader("core/position_color")
			.withFragmentShader("core/position_color")
			.withBlend(BlendFunction.TRANSLUCENT)
			.withDepthWrite(false)
			.withCull(false)
			.withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
			.build();

	public static final RenderType GLOW = RenderType.create("lumen_glow",
			RenderSetup.builder(GLOW_COLOR_PIPELINE).sortOnUpload().createRenderSetup());

	public static final RenderType TRANSLUCENT = RenderType.create("lumen_translucent",
			RenderSetup.builder(TRANSLUCENT_PIPELINE).sortOnUpload().createRenderSetup());

	private static final Map<EffectTexture, RenderType> GLOW_TEX = new EnumMap<>(EffectTexture.class);

	public static RenderType glowTexture(EffectTexture texture) {
		return GLOW_TEX.computeIfAbsent(texture, t -> RenderType.create("lumen_glow_" + t.name().toLowerCase(),
				RenderSetup.builder(GLOW_TEX_PIPELINE).withTexture("Sampler0", t.id()).sortOnUpload().createRenderSetup()));
	}

	/** На всякий случай — ванильные отладочные квады (если свои пайплайны вдруг не соберутся). */
	public static RenderType fallback() {
		return RenderTypes.debugQuads();
	}
}
