package dev.lumen.render.ui;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.joml.Matrix3x2fc;
import org.joml.Vector2f;
import org.jspecify.annotations.Nullable;

/**
 * Экранные границы элемента. GuiRenderState раскладывает элементы по слоям по
 * пересечению границ: если границы занижены, текст может уйти ПОД плашку.
 * Поэтому считаем с запасом: все четыре угла через матрицу, floor/ceil.
 */
final class UiBounds {
	private UiBounds() {
	}

	static @Nullable ScreenRectangle of(Matrix3x2fc pose, float x0, float y0, float x1, float y1, @Nullable ScreenRectangle scissor) {
		Vector2f v = new Vector2f();
		float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
		float[][] corners = {{x0, y0}, {x1, y0}, {x0, y1}, {x1, y1}};
		for (float[] c : corners) {
			pose.transformPosition(c[0], c[1], v);
			minX = Math.min(minX, v.x);
			minY = Math.min(minY, v.y);
			maxX = Math.max(maxX, v.x);
			maxY = Math.max(maxY, v.y);
		}
		int ix = (int) Math.floor(minX), iy = (int) Math.floor(minY);
		ScreenRectangle r = new ScreenRectangle(ix, iy, Math.max(1, (int) Math.ceil(maxX) - ix), Math.max(1, (int) Math.ceil(maxY) - iy));
		return scissor != null ? scissor.intersection(r) : r;
	}
}
