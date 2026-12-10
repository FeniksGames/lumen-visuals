package dev.lumen.render.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/**
 * Строка SDF-текста одним элементом. Квады глифов считаются сразу при отправке:
 * xy — позиции углов, uv — координаты в атласе, colors — цвет каждой вершины
 * (для градиента по ширине строки).
 */
record TextState(
		Matrix3x2fc pose,
		float[] xy,
		float[] uv,
		int[] colors,
		int vertexCount,
		int softness,
		int weight,
		TextureSetup textureSetup,
		@Nullable ScreenRectangle scissorArea,
		@Nullable ScreenRectangle bounds
) implements GuiElementRenderState {

	@Override
	public void buildVertices(VertexConsumer vc) {
		for (int i = 0; i < vertexCount; i++) {
			vc.addVertexWith2DPose(pose, xy[i * 2], xy[i * 2 + 1])
					.setColor(colors[i])
					.setUv(uv[i * 2], uv[i * 2 + 1])
					.setUv1(softness, weight);
		}
	}

	@Override
	public RenderPipeline pipeline() {
		return UiPipelines.SDF_TEXT;
	}
}
