package dev.lumen.module;

public enum Category {
	COMBAT("Бой"),
	WORLD("Мир"),
	HUD("HUD"),
	VIEW("Вид"),
	/** Настройки меню и полезное в игре (метки, бинды, ивенты, мышь в инвентаре). */
	CLIENT("Клиент");

	private final String title;

	Category(String title) {
		this.title = title;
	}

	public String getTitle() {
		return title;
	}
}
