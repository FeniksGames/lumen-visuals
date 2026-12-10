package dev.lumen.module;

import dev.lumen.config.ConfigManager;
import dev.lumen.hud.Notifications;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ModuleManager {
	private static final List<Module> MODULES = new ArrayList<>();
	/** get() зовут из миксинов каждый кадр — поиск по классу должен быть O(1). */
	private static final Map<Class<?>, Module> BY_CLASS = new HashMap<>();

	private ModuleManager() {
	}

	public static void register(Module module) {
		MODULES.add(module);
		BY_CLASS.put(module.getClass(), module);
	}

	public static List<Module> all() {
		return Collections.unmodifiableList(MODULES);
	}

	public static List<Module> byCategory(Category category) {
		return MODULES.stream().filter(m -> m.getCategory() == category).toList();
	}

	@SuppressWarnings("unchecked")
	public static <M extends Module> M get(Class<M> type) {
		Module m = BY_CLASS.get(type);
		if (m == null) throw new IllegalStateException("Модуль не зарегистрирован: " + type.getSimpleName());
		return (M) m;
	}

	public static Module byName(String name) {
		for (Module m : MODULES) {
			if (m.getName().equalsIgnoreCase(name)) return m;
		}
		return null;
	}

	/** Хук из Module.setEnabled — уведомление + автосохранение. */
	static void onToggled(Module module) {
		Notifications.push(module.getName(), module.isEnabled() ? "включён" : "выключен", module.isEnabled());
		ConfigManager.saveLater();
	}

	public static void onKey(int key) {
		for (Module m : MODULES) {
			if (m.getKey() == key && m.isToggleable()) m.toggle();
		}
		for (Module m : MODULES) {
			if (m.isEnabled()) m.onKeyPress(key);
		}
	}
}
