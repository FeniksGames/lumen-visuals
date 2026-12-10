package dev.lumen.module.world;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.setting.ColorSetting;
import dev.lumen.setting.ModeSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.util.Theme;
import org.joml.Vector4f;

/** Свой туман: цвет (тема или свой) и дальность. Только на воздухе — вода и лава ванильные. */
public class FogModule extends Module {
	public final ModeSetting colorMode = add(new ModeSetting("Цвет", "Тема", "Тема", "Свой").describe("Красить туман в цвет темы или в свой."));
	public final ColorSetting color = add(new ColorSetting("Свой цвет", 0xFF7E8CFF).describe("Цвет тумана для режима «Свой»."));
	public final SliderSetting strength = add(new SliderSetting("Сила цвета", 0.6, 0.0, 1.0, 0.05).describe("Насколько сильно окрасить туман. 0 — ванильный цвет."));
	public final SliderSetting start = add(new SliderSetting("Начало", 8, 0, 256, 2).describe("С какого расстояния (в блоках) начинается туман."));
	public final SliderSetting end = add(new SliderSetting("Конец", 96, 16, 512, 4).describe("Дальше этого расстояния всё тонет в тумане."));

	public FogModule() {
		super("Fog", "Свой цвет и дальность тумана", Category.WORLD);
		about("Цвет и дальность тумана: можно окрасить горизонт в цвет темы и приблизить или отодвинуть туман.");
	}

	/** Цвет тумана поверх ванильного (rgb 0..1). */
	public Vector4f tint(Vector4f vanilla) {
		int c = colorMode.is("Свой") ? color.getArgb() : Theme.gradient(0);
		float k = strength.getFloat();
		float r = ((c >> 16) & 0xFF) / 255f, g = ((c >> 8) & 0xFF) / 255f, b = (c & 0xFF) / 255f;
		return new Vector4f(
				vanilla.x + (r - vanilla.x) * k,
				vanilla.y + (g - vanilla.y) * k,
				vanilla.z + (b - vanilla.z) * k,
				vanilla.w);
	}

	public float fogStart() {
		return Math.min(start.getFloat(), end.getFloat() - 4);
	}

	public float fogEnd() {
		return end.getFloat();
	}
}
