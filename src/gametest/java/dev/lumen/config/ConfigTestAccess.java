package dev.lumen.config;

import com.google.gson.JsonObject;

/** Доступ теста к package-private частям конфигов-профилей. */
public final class ConfigTestAccess {
	private ConfigTestAccess() {
	}

	/** Как будто перезашли на тот же сервер — привязанный конфиг должен загрузиться снова. */
	public static void forgetServer() {
		ConfigProfiles.forgetServer();
	}

	/** Строка обмена → JSON (null — не конфиг). */
	public static String decode(String text) {
		JsonObject o = ConfigProfiles.decode(text);
		return o == null ? null : o.toString();
	}
}
