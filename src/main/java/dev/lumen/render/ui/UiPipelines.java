package dev.lumen.render.ui;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Пайплайны интерфейса. Настройки как у ванильного GUI (без теста глубины, обычная
 * полупрозрачность), но со своими шейдерами: SDF-скругления и SDF-текст.
 *
 * <p>GuiRenderer держит отдельный вершинный буфер на каждый формат, поэтому свои
 * форматы ему не мешают. Целые UV1/UV2 приходят в шейдер как ivec2 — туда упакованы
 * радиусы углов, размытие и толщина обводки.
 */
public final class UiPipelines {
	private UiPipelines() {
	}

	/** Позиция, цвет, координата от центра (UV0), радиусы углов (UV1), размытие+обводка (UV2). */
	public static final VertexFormat ROUND_RECT_FORMAT = VertexFormat.builder()
			.add("Position", VertexFormatElement.POSITION)
			.add("Color", VertexFormatElement.COLOR)
			.add("UV0", VertexFormatElement.UV0)
			.add("UV1", VertexFormatElement.UV1)
			.add("UV2", VertexFormatElement.UV2)
			.build();

	/** Позиция, цвет, UV в атласе, параметры края (UV1). */
	public static final VertexFormat SDF_TEXT_FORMAT = VertexFormat.builder()
			.add("Position", VertexFormatElement.POSITION)
			.add("Color", VertexFormatElement.COLOR)
			.add("UV0", VertexFormatElement.UV0)
			.add("UV1", VertexFormatElement.UV1)
			.build();

	public static final RenderPipeline ROUND_RECT = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
			.withLocation(id("pipeline/ui_round_rect"))
			.withVertexShader(id("core/round_rect"))
			.withFragmentShader(id("core/round_rect"))
			.withBlend(BlendFunction.TRANSLUCENT)
			.withVertexFormat(ROUND_RECT_FORMAT, VertexFormat.Mode.QUADS)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withCull(false)
			.build();

	public static final RenderPipeline SDF_TEXT = RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
			.withLocation(id("pipeline/ui_sdf_text"))
			.withVertexShader(id("core/sdf_text"))
			.withFragmentShader(id("core/sdf_text"))
			.withSampler("Sampler0")
			.withBlend(BlendFunction.TRANSLUCENT)
			.withVertexFormat(SDF_TEXT_FORMAT, VertexFormat.Mode.QUADS)
			.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
			.withCull(false)
			.build();

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath("lumen", path);
	}
}
