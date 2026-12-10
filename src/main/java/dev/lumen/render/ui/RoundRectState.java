package dev.lumen.render.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/**
 * Скруглённый прямоугольник (или тень, или обводка) для GUI-рендера 1.21.11.
 * Цвета — по углам: так получаются градиенты в любом направлении.
 * Радиусы углов: левый верхний, правый верхний, правый нижний, левый нижний.
 */
record RoundRectState(
		Matrix3x2fc pose,
		float x, float y, float w, float h,
		float rTL, float rTR, float rBR, float rBL,
		float feather, float outline,
		int cTL, int cTR, int cBR, int cBL,
		@Nullable ScreenRectangle scissorArea,
		@Nullable ScreenRectangle bounds
) implements GuiElementRenderState {

	static RoundRectState create(Matrix3x2fc pose, float x, float y, float w, float h,
								 float rTL, float rTR, float rBR, float rBL, float feather, float outline,
								 int cTL, int cTR, int cBR, int cBL, @Nullable ScreenRectangle scissor) {
		float pad = feather + 1f;
		ScreenRectangle bounds = UiBounds.of(pose, x - pad, y - pad, x + w + pad, y + h + pad, scissor);
		return new RoundRectState(pose, x, y, w, h, rTL, rTR, rBR, rBL, feather, outline, cTL, cTR, cBR, cBL, scissor, bounds);
	}

	@Override
	public void buildVertices(VertexConsumer vc) {
		// квад шире фигуры: место под сглаживание (1px) и размытие тени
		float pad = feather + 1f;
		float hw = w / 2f + pad, hh = h / 2f + pad;
		float cx = x + w / 2f, cy = y + h / 2f;
		int uvA = q4(rTL) | (q4(rTR) << 8);
		int uvB = q4(rBR) | (q4(rBL) << 8);
		int uvC = q4(feather) | (q16(outline) << 8);
		vc.addVertexWith2DPose(pose, cx - hw, cy - hh).setColor(cTL).setUv(-hw, -hh).setUv1(uvA, uvB).setUv2(uvC, 0);
		vc.addVertexWith2DPose(pose, cx - hw, cy + hh).setColor(cBL).setUv(-hw, hh).setUv1(uvA, uvB).setUv2(uvC, 0);
		vc.addVertexWith2DPose(pose, cx + hw, cy + hh).setColor(cBR).setUv(hw, hh).setUv1(uvA, uvB).setUv2(uvC, 0);
		vc.addVertexWith2DPose(pose, cx + hw, cy - hh).setColor(cTR).setUv(hw, -hh).setUv1(uvA, uvB).setUv2(uvC, 0);
	}

	/** Значение 0..63.75 с шагом 0.25 в один байт. */
	private static int q4(float v) {
		return Math.max(0, Math.min(255, Math.round(v * 4f)));
	}

	/** Значение 0..15.9 с шагом 1/16 в один байт. */
	private static int q16(float v) {
		return Math.max(0, Math.min(255, Math.round(v * 16f)));
	}

	@Override
	public RenderPipeline pipeline() {
		return UiPipelines.ROUND_RECT;
	}

	@Override
	public TextureSetup textureSetup() {
		return TextureSetup.noTexture();
	}
}
