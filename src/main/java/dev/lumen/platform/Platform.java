package dev.lumen.platform;

import java.nio.file.Path;

/**
 * То немногое, что зависит от загрузчика (Fabric, Quilt, NeoForge, Forge): имя загрузчика,
 * папка конфигов и версия мода. Заполняет точка входа загрузчика до {@code LumenClient.init()}.
 */
public final class Platform {
	private static String loader = "?";
	private static String version = "?";
	private static Path configDir = Path.of("config");

	private Platform() {
	}

	public static void init(String loaderName, Path config, String modVersion) {
		loader = loaderName;
		configDir = config;
		version = modVersion;
	}

	/** «Fabric», «Quilt», «NeoForge», «Forge». */
	public static String loader() {
		return loader;
	}

	public static Path configDir() {
		return configDir;
	}

	/** Версия мода, например «1.0B». */
	public static String version() {
		return version;
	}
}
