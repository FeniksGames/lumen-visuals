package dev.lumen.module.util;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.setting.BoolSetting;

/**
 * Удобства инвентаря как в Mouse Tweaks: Shift + протяжка ЛКМ перекидывает все слоты
 * под курсором, колесо перекладывает по одному предмету. Работает обычными кликами.
 * Логика — в AbstractContainerScreenMixin.
 */
public class MouseTweaksModule extends Module {
	public final BoolSetting shiftDrag = add(new BoolSetting("Shift + протяжка ЛКМ", true).describe("Зажми Shift и ЛКМ и веди по слотам — каждый перекинется в другой инвентарь, как от Shift-клика."));
	public final BoolSetting wheel = add(new BoolSetting("Колесо мыши", true).describe("Колесо над предметом: вниз — отдать один в другой инвентарь, вверх — забрать один."));
	public final BoolSetting invertWheel = add(new BoolSetting("Инверсия колеса", false).describe("Поменять направления колеса местами."));

	public MouseTweaksModule() {
		super("MouseTweaks", "Shift-протяжка и колесо в инвентаре", Category.CLIENT);
		about("Удобства в инвентаре: Shift + протяжка ЛКМ перекидывает все слоты под курсором, колесо перекладывает по одному предмету.");
		setEnabledSilently(true);
	}
}
