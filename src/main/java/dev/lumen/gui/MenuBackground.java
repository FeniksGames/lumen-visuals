package dev.lumen.gui;

import dev.lumen.render.ui.Ui;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Фон главного меню и экрана аккаунтов: тёмная база, медленно плывущие пятна цветов темы,
 * поднимающиеся огоньки и лёгкий параллакс за мышкой. Один экземпляр на оба экрана —
 * при переходе между ними фон не дёргается.
 */
final class MenuBackground {
	static final MenuBackground INSTANCE = new MenuBackground();

	private static final int PARTICLES = 90;
	private static final long START = System.nanoTime();

	/** Сглаженное положение мыши (−0.5…0.5) для параллакса. */
	private float px, py;
	private long lastFrame;

	private MenuBackground() {
	}

	void render(GuiGraphics g, int w, int h, int mouseX, int mouseY) {
		long now = System.nanoTime();
		float t = (now - START) / 1e9f;
		float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;
		float k = 1 - (float) Math.exp(-dt * 3);
		px += ((float) mouseX / Math.max(1, w) - 0.5f - px) * k;
		py += ((float) mouseY / Math.max(1, h) - 0.5f - py) * k;

		Ui.gradientV(g, 0, 0, w, h, 0, 0xFF07080D, 0xFF0B0D14);

		int c1 = Theme.first(), c2 = Theme.second(), mid = ColorUtil.lerp(c1, c2, 0.5f);
		float m = Math.min(w, h);
		// пятна: большие и мягкие, у каждого своя траектория и «глубина» для параллакса
		blob(g, w * (0.70f + 0.07f * (float) Math.sin(t * 0.11)) - px * 26, h * (0.28f + 0.09f * (float) Math.cos(t * 0.09)) - py * 20,
				m * 0.62f, ColorUtil.withAlpha(c1, 0x40));
		blob(g, w * (0.40f + 0.08f * (float) Math.cos(t * 0.07 + 1)) - px * 14, h * (0.92f + 0.05f * (float) Math.sin(t * 0.13)) - py * 12,
				m * 0.55f, ColorUtil.withAlpha(c2, 0x30));
		blob(g, w * (1.00f + 0.04f * (float) Math.sin(t * 0.17 + 2)) - px * 34, h * (0.85f + 0.06f * (float) Math.cos(t * 0.1 + 3)) - py * 26,
				m * 0.45f, ColorUtil.withAlpha(mid, 0x2C));
		blob(g, w * (0.08f + 0.05f * (float) Math.sin(t * 0.08 + 4)) - px * 10, h * (0.10f + 0.05f * (float) Math.cos(t * 0.12)) - py * 8,
				m * 0.40f, ColorUtil.withAlpha(c2, 0x1C));

		// огоньки: поднимаются вверх, покачиваются и мерцают; дальние — мельче и медленнее
		for (int i = 0; i < PARTICLES; i++) {
			float r1 = hash(i * 3 + 1), r2 = hash(i * 3 + 2), r3 = hash(i * 3 + 3);
			float depth = 0.3f + 0.7f * r3;
			float speed = 0.006f + 0.018f * depth;
			float y = 1.08f - frac(r2 + t * speed) * 1.16f;
			float x = r1 + 0.012f * (float) Math.sin(t * (0.4f + r2) + i);
			float sx = x * w - px * 40 * depth, sy = y * h - py * 30 * depth;
			float tw = 0.5f + 0.5f * (float) Math.sin(t * (0.8f + 1.7f * r1) + i * 1.3f);
			int alpha = Math.round((0x30 + 0x90 * tw) * depth);
			float size = 0.5f + 1.3f * depth;
			int color = Theme.gradient(r1 * 2 + t * 0.05, Math.min(255, alpha));
			if (depth > 0.75f) Ui.shadow(g, sx - size, sy - size, size * 2, size * 2, size, size * 3, ColorUtil.withAlpha(color, alpha / 3));
			Ui.circle(g, sx, sy, size, color);
		}

		// виньетка: края темнее, слева гуще — там панель
		Ui.gradientV(g, 0, 0, w, h * 0.25f, 0, 0x80000000, 0x00000000);
		Ui.gradientV(g, 0, h * 0.7f, w, h * 0.3f + 1, 0, 0x00000000, 0x90000000);
		Ui.gradientH(g, 0, 0, w * 0.45f, h, 0, 0x90000000, 0x00000000);
	}

	/** Мягкое круглое пятно: «тень» с максимальным размытием, растянутая до нужного радиуса. */
	private static void blob(GuiGraphics g, float cx, float cy, float radius, int color) {
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		float k = radius / 127f;
		g.pose().scale(k, k);
		Ui.shadow(g, -64, -64, 128, 128, 64, 63, color);
		g.pose().popMatrix();
	}

	private static float hash(int n) {
		int x = n * 0x27D4EB2D;
		x ^= x >>> 15;
		x *= 0x2C1B3C6D;
		x ^= x >>> 12;
		x *= 0x297A2D39;
		x ^= x >>> 15;
		return (x & 0xFFFFFF) / (float) 0x1000000;
	}

	private static float frac(float v) {
		return v - (float) Math.floor(v);
	}
}
