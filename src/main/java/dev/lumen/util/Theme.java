package dev.lumen.util;

import dev.lumen.module.ModuleManager;
import dev.lumen.module.client.ClickGuiModule;

/**
 * Общая палитра: два акцентных цвета из настроек ClickGUI и бегущий градиент между ними.
 * Все эффекты, HUD и меню берут цвета отсюда, поэтому меняются вместе.
 */
public final class Theme {
	// Поверхности: почти чёрный с холодным оттенком, слои светлее на пару тонов
	public static final int WINDOW = 0xF20B0C11;
	public static final int SURFACE = 0xFF13141B;
	public static final int SURFACE_HOVER = 0xFF181A22;
	public static final int SURFACE_RAISED = 0xFF1C1E27;
	public static final int TRACK = 0xFF262833;
	public static final int BORDER = 0x14FFFFFF;
	public static final int DIVIDER = 0x0DFFFFFF;

	// Текст
	public static final int TEXT = 0xFFF2F3F7;
	public static final int TEXT_2 = 0xFFC2C5D0;
	public static final int TEXT_DIM = 0xFF7C8090;

	// HUD поверх мира — полупрозрачный, чтобы не перекрывать обзор
	public static final int HUD_BG = 0xC80C0D12;
	public static final int HUD_BORDER = 0x12FFFFFF;

	public static final int NEGATIVE = 0xFFFF5C6C;
	public static final int WARNING = 0xFFFFC145;

	/** Старые имена, ими пользуются мировые эффекты. */
	public static final int BACKGROUND = HUD_BG;
	public static final int PANEL = SURFACE;

	private Theme() {
	}

	private static ClickGuiModule gui() {
		return ModuleManager.get(ClickGuiModule.class);
	}

	public static int first() {
		return gui().color1.getArgb();
	}

	public static int second() {
		return gui().color2.getArgb();
	}

	public static int first(int alpha) {
		return ColorUtil.withAlpha(first(), alpha);
	}

	public static int second(int alpha) {
		return ColorUtil.withAlpha(second(), alpha);
	}

	/**
	 * Цвет градиента со сдвигом. offset — «позиция» элемента (например, индекс строки * 0.1),
	 * за счёт него соседние элементы получают соседние цвета и градиент «бежит».
	 */
	public static int gradient(double offset) {
		double speed = gui().gradientSpeed.get();
		double t = (System.currentTimeMillis() / 1000.0) * speed * 0.5 + offset;
		// треугольная волна 0..1..0 — без резкого скачка между цветами
		double phase = t - Math.floor(t);
		float k = (float) (phase < 0.5 ? phase * 2 : (1 - phase) * 2);
		return ColorUtil.lerp(first(), second(), k);
	}

	public static int gradient(double offset, int alpha) {
		return ColorUtil.withAlpha(gradient(offset), alpha);
	}
}
