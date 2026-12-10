package dev.lumen.render.ui;

import dev.lumen.util.ColorUtil;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.joml.Matrix3x2f;

/**
 * Рисование интерфейса: сглаженные скругления, тени, градиенты, SDF-текст и иконки.
 * Координаты — float в GUI-пикселях, текущая матрица GuiGraphics и scissor учитываются.
 */
public final class Ui {
	private Ui() {
	}

	/** Общая прозрачность всего, что рисуется через Ui (анимация появления окна). */
	private static float globalAlpha = 1f;

	public static void setAlpha(float alpha) {
		globalAlpha = Math.max(0f, Math.min(1f, alpha));
	}

	public static float alpha() {
		return globalAlpha;
	}

	private static int fa(int color) {
		return globalAlpha >= 1f ? color : ColorUtil.fade(color, globalAlpha);
	}

	/** Цвет текста по позиции t = 0..1 вдоль строки. */
	@FunctionalInterface
	public interface Paint {
		int at(float t);

		static Paint solid(int color) {
			return t -> color;
		}

		static Paint gradient(int from, int to) {
			return t -> ColorUtil.lerp(from, to, t);
		}
	}

	// ------------------------------------------------------------------ фигуры

	public static void rect(GuiGraphics g, float x, float y, float w, float h, float r, int color) {
		shape(g, x, y, w, h, r, r, r, r, 0, 0, color, color, color, color);
	}

	/** Свой радиус для каждого угла: левый верхний, правый верхний, правый нижний, левый нижний. */
	public static void rect(GuiGraphics g, float x, float y, float w, float h, float rTL, float rTR, float rBR, float rBL, int color) {
		shape(g, x, y, w, h, rTL, rTR, rBR, rBL, 0, 0, color, color, color, color);
	}

	public static void gradientH(GuiGraphics g, float x, float y, float w, float h, float r, int left, int right) {
		shape(g, x, y, w, h, r, r, r, r, 0, 0, left, right, right, left);
	}

	public static void gradientV(GuiGraphics g, float x, float y, float w, float h, float r, int top, int bottom) {
		shape(g, x, y, w, h, r, r, r, r, 0, 0, top, top, bottom, bottom);
	}

	/** Обводка внутрь фигуры заданной толщины. */
	public static void outline(GuiGraphics g, float x, float y, float w, float h, float r, float thickness, int color) {
		shape(g, x, y, w, h, r, r, r, r, 0, Math.max(0.0625f, thickness), color, color, color, color);
	}

	public static void outlineGradientH(GuiGraphics g, float x, float y, float w, float h, float r, float thickness, int left, int right) {
		shape(g, x, y, w, h, r, r, r, r, 0, Math.max(0.0625f, thickness), left, right, right, left);
	}

	/** Мягкая тень/свечение вокруг фигуры. blur — радиус размытия. */
	public static void shadow(GuiGraphics g, float x, float y, float w, float h, float r, float blur, int color) {
		shape(g, x, y, w, h, r, r, r, r, Math.max(0.25f, blur), 0, color, color, color, color);
	}

	/** Полный контроль: радиус и цвет каждого угла (ЛВ, ПВ, ПН, ЛН). */
	public static void rect4(GuiGraphics g, float x, float y, float w, float h,
							 float rTL, float rTR, float rBR, float rBL, int cTL, int cTR, int cBR, int cBL) {
		shape(g, x, y, w, h, rTL, rTR, rBR, rBL, 0, 0, cTL, cTR, cBR, cBL);
	}

	public static void circle(GuiGraphics g, float cx, float cy, float radius, int color) {
		shape(g, cx - radius, cy - radius, radius * 2, radius * 2, radius, radius, radius, radius, 0, 0, color, color, color, color);
	}

	private static void shape(GuiGraphics g, float x, float y, float w, float h,
							  float rTL, float rTR, float rBR, float rBL, float feather, float outline,
							  int cTL, int cTR, int cBR, int cBL) {
		if (w <= 0 || h <= 0) return;
		cTL = fa(cTL);
		cTR = fa(cTR);
		cBR = fa(cBR);
		cBL = fa(cBL);
		if (((cTL | cTR | cBR | cBL) >>> 24) == 0) return; // полностью прозрачно
		ScreenRectangle scissor = g.scissorStack.peek();
		RoundRectState state = RoundRectState.create(new Matrix3x2f(g.pose()), x, y, w, h,
				rTL, rTR, rBR, rBL, feather, outline, cTL, cTR, cBR, cBL, scissor);
		if (state.bounds() == null) return; // целиком за пределами scissor
		g.guiRenderState.submitGuiElement(state);
	}

	// ------------------------------------------------------------------ текст

	/** Текст в строке высотой size, начиная с (x, y). Возвращает ширину. */
	public static float text(GuiGraphics g, SdfFont font, String s, float x, float y, float size, int color) {
		return text(g, font, s, x, y, size, Paint.solid(color), 0, 0);
	}

	public static float text(GuiGraphics g, SdfFont font, String s, float x, float y, float size, Paint paint) {
		return text(g, font, s, x, y, size, paint, 0, 0);
	}

	public static float textCentered(GuiGraphics g, SdfFont font, String s, float cx, float y, float size, int color) {
		float w = font.width(s, size);
		return text(g, font, s, cx - w / 2f, y, size, Paint.solid(color), 0, 0);
	}

	public static float textRight(GuiGraphics g, SdfFont font, String s, float right, float y, float size, int color) {
		float w = font.width(s, size);
		return text(g, font, s, right - w, y, size, Paint.solid(color), 0, 0);
	}

	/** Текст с мягкой тенью — для HUD поверх мира. */
	public static float textShadow(GuiGraphics g, SdfFont font, String s, float x, float y, float size, Paint paint) {
		int a = ColorUtil.alpha(paint.at(0));
		float off = Math.max(0.5f, size * 0.06f);
		text(g, font, s, x + off * 0.5f, y + off, size, Paint.solid(ColorUtil.withAlpha(0x000000, a * 150 / 255)), 220, 60);
		return text(g, font, s, x, y, size, paint, 0, 0);
	}

	/**
	 * @param softness размытие края в 1/1000 единиц поля (0 — чёткий текст)
	 * @param weight   сдвиг порога в 1/1000: плюс — жирнее
	 */
	public static float text(GuiGraphics g, SdfFont font, String s, float x, float y, float size, Paint paint, int softness, int weight) {
		if (s.isEmpty()) return 0;
		return draw(g, font, dev.lumen.i18n.Lang.tr(s), x, y, size, paint, softness, weight);
	}

	/** Текст как есть, без перевода: то, что ввёл игрок (поле ввода, имена меток и конфигов). */
	public static float textRaw(GuiGraphics g, SdfFont font, String s, float x, float y, float size, int color) {
		if (s.isEmpty()) return 0;
		return draw(g, font, s, x, y, size, Paint.solid(color), 0, 0);
	}

	public static float textCenteredRaw(GuiGraphics g, SdfFont font, String s, float cx, float y, float size, int color) {
		return textRaw(g, font, s, cx - font.rawWidth(s, size) / 2f, y, size, color);
	}

	private static float draw(GuiGraphics g, SdfFont font, String s, float x, float y, float size, Paint paint, int softness, int weight) {
		float total = font.rawWidth(s, size);
		if (globalAlpha < 1f) {
			Paint base = paint;
			paint = t -> fa(base.at(t));
		}
		if (((paint.at(0) | paint.at(1)) >>> 24) == 0) return total;

		float scale = size / font.atlasSize();
		float base = font.baseline(y, size);
		int n = s.codePointCount(0, s.length());
		float[] xy = new float[n * 8];
		float[] uv = new float[n * 8];
		int[] colors = new int[n * 4];
		int v = 0;
		float pen = x;
		float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
		int prev = -1;
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			i += Character.charCount(cp);
			if (prev >= 0) pen += font.kern(prev, cp) * scale;
			prev = cp;
			SdfFont.Glyph gl = font.glyph(cp);
			if (gl.visible()) {
				float x0 = pen + gl.xo() * scale, y0 = base + gl.yo() * scale;
				float x1 = x0 + gl.w() * scale, y1 = y0 + gl.h() * scale;
				int c0 = paint.at(total > 0 ? (x0 - x) / total : 0);
				int c1 = paint.at(total > 0 ? (x1 - x) / total : 0);
				v = putQuad(xy, uv, colors, v, x0, y0, x1, y1, gl.u0(), gl.v0(), gl.u1(), gl.v1(), c0, c1);
				minX = Math.min(minX, x0);
				minY = Math.min(minY, y0);
				maxX = Math.max(maxX, x1);
				maxY = Math.max(maxY, y1);
			}
			pen += gl.advance() * scale;
		}
		if (v > 0) submitText(g, font, xy, uv, colors, v, softness, weight, minX, minY, maxX, maxY);
		return total;
	}

	/** Иконка из атласа icons по центру (cx, cy). size — кегль иконки. */
	public static void icon(GuiGraphics g, int codepoint, float cx, float cy, float size, int color) {
		color = fa(color);
		if ((color >>> 24) == 0) return;
		SdfFont font = SdfFont.ICONS;
		SdfFont.Glyph gl = font.glyph(codepoint);
		if (gl == null || !gl.visible()) return;
		float scale = size / font.atlasSize();
		float w = gl.w() * scale, h = gl.h() * scale;
		float x0 = cx - w / 2f, y0 = cy - h / 2f;
		float[] xy = new float[8];
		float[] uv = new float[8];
		int[] colors = new int[4];
		putQuad(xy, uv, colors, 0, x0, y0, x0 + w, y0 + h, gl.u0(), gl.v0(), gl.u1(), gl.v1(), color, color);
		submitText(g, font, xy, uv, colors, 4, 0, 0, x0, y0, x0 + w, y0 + h);
	}

	private static int putQuad(float[] xy, float[] uv, int[] colors, int v,
							   float x0, float y0, float x1, float y1,
							   float u0, float v0, float u1, float v1, int cLeft, int cRight) {
		// порядок вершин как у ванильных квадов GUI
		float[][] pts = {{x0, y0, u0, v0}, {x0, y1, u0, v1}, {x1, y1, u1, v1}, {x1, y0, u1, v0}};
		int[] cs = {cLeft, cLeft, cRight, cRight};
		for (int k = 0; k < 4; k++) {
			xy[v * 2] = pts[k][0];
			xy[v * 2 + 1] = pts[k][1];
			uv[v * 2] = pts[k][2];
			uv[v * 2 + 1] = pts[k][3];
			colors[v] = cs[k];
			v++;
		}
		return v;
	}

	private static void submitText(GuiGraphics g, SdfFont font, float[] xy, float[] uv, int[] colors, int count,
								   int softness, int weight, float minX, float minY, float maxX, float maxY) {
		Matrix3x2f pose = new Matrix3x2f(g.pose());
		ScreenRectangle scissor = g.scissorStack.peek();
		ScreenRectangle bounds = UiBounds.of(pose, minX, minY, maxX, maxY, scissor);
		if (bounds == null) return;
		g.guiRenderState.submitGuiElement(new TextState(pose, xy, uv, colors, count, softness, weight,
				font.textureSetup(), scissor, bounds));
	}

	// ------------------------------------------------------------------ прочее

	/** Обрезка по прямоугольнику с дробными координатами (расширяется до целых). */
	public static void pushClip(GuiGraphics g, float x, float y, float w, float h) {
		g.enableScissor((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h));
	}

	public static void popClip(GuiGraphics g) {
		g.disableScissor();
	}

	public static boolean hovered(double mx, double my, double x, double y, double w, double h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}
}
