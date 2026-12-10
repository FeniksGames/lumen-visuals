package dev.lumen.module.world;

import dev.lumen.LumenClient;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.module.ModuleManager;
import dev.lumen.setting.SliderSetting;

/**
 * Светло везде: ночью, в пещерах, под водой. Не трогает эффекты и гамму в настройках — лайтмапа
 * считается так, будто у игрока ночное зрение заданной силы (LightTextureMixin). Небо и туман прежние.
 */
public class FullBrightModule extends Module {
	public final SliderSetting strength = add(new SliderSetting("Сила", 1.0, 0.1, 1.0, 0.05)
			.describe("Насколько осветлить тёмные места. 1 — всё видно, как днём."));

	public FullBrightModule() {
		super("FullBright", "Светло даже ночью и в пещерах", Category.WORLD);
		about("Делает темноту светлой: видно в пещерах, ночью и в незере без факелов и зелья ночного зрения. "
				+ "Небо и туман не меняются.");
	}

	/** Сила осветления сейчас; 0 — модуль выключен (или мод ещё не загрузился). */
	public static float level() {
		if (!LumenClient.isInitialized()) return 0;
		FullBrightModule m = ModuleManager.get(FullBrightModule.class);
		return m.isEnabled() ? m.strength.getFloat() : 0;
	}
}
