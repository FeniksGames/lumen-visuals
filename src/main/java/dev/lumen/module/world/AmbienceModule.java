package dev.lumen.module.world;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.SliderSetting;

/**
 * Время суток и погода только у тебя на экране (сервер ничего не знает).
 * Реализация — в {@link dev.lumen.mixin.LevelMixin}.
 */
public class AmbienceModule extends Module {
	public final BoolSetting changeTime = add(new BoolSetting("Своё время", true).describe("Заменить время суток на своё."));
	/** 0 — рассвет, 6000 — полдень, 13000 — закат, 18000 — полночь. */
	public final SliderSetting time = add(new SliderSetting("Время (тики)", 18000, 0, 23999, 250)
			.visibleWhen(changeTime::isOn).describe("Какое время ставить: 0 — утро, 6000 — полдень, 13000 — закат, 18000 — полночь."));
	public final BoolSetting noRain = add(new BoolSetting("Без дождя", true).describe("Не показывать дождь и снег."));

	public AmbienceModule() {
		super("Ambience", "Своё время суток и отключение дождя", Category.WORLD);
		about("Своё время суток и без дождя — только у тебя на экране, на сервере ничего не меняется.");
	}

	public boolean overridesTime() {
		return isEnabled() && changeTime.isOn();
	}

	public boolean removesRain() {
		return isEnabled() && noRain.isOn();
	}
}
