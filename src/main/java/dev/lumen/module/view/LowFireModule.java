package dev.lumen.module.view;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.SliderSetting;

/** Огонь на экране ниже или вообще без него. Реализация — ScreenEffectRendererMixin. */
public class LowFireModule extends Module {
	public final SliderSetting offset = add(new SliderSetting("Опустить на", 0.3, 0.0, 0.6, 0.02).describe("Насколько опустить огонь на экране."));
	public final BoolSetting hide = add(new BoolSetting("Скрыть полностью", false).describe("Совсем не рисовать огонь на экране."));

	public LowFireModule() {
		super("LowFire", "Огонь на экране не закрывает обзор", Category.VIEW);
		about("Опускает огонь на экране, когда горишь, — не закрывает обзор. Можно убрать совсем.");
	}
}
