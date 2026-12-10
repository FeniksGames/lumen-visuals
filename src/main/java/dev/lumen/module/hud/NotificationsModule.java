package dev.lumen.module.hud;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.setting.SliderSetting;

public class NotificationsModule extends Module {
	public final SliderSetting duration = add(new SliderSetting("Длительность, с", 2.0, 0.5, 6.0, 0.5).describe("Сколько секунд висит всплывашка."));

	public NotificationsModule() {
		super("Notifications", "Всплывашки при включении и выключении модулей", Category.HUD);
		about("Всплывающие карточки в правом нижнем углу, когда модуль включается или выключается.");
		setEnabledSilently(true);
	}

	@Override
	public boolean isShownInModuleList() {
		return false;
	}
}
