package dev.lumen.module.util;

/**
 * Под какой сервер работает таймер ивентов: FunTime (команда {@code /event delay} и объявления
 * в чате) или Прайм HolyWorld (открытый API). На остальных серверах таймер молчит.
 */
public enum EventServer {
	FUNTIME("FunTime", "FT", "event delay"),
	/** На Прайме /event открывает иконку на экране — его не трогаем, всё берём с API. */
	HW_PRIME("HolyWorld Прайм", "HW Прайм", null);

	/** Как в настройке «Сервер». */
	public final String label;
	/** Коротко — на плашке. */
	public final String tag;
	/** Команда без «/»; null — сервер в чат не спрашиваем. */
	public final String command;

	EventServer(String label, String tag, String command) {
		this.label = label;
		this.tag = tag;
		this.command = command;
	}

	/** Выбор из настройки; null — «Авто». */
	public static EventServer byLabel(String label) {
		for (EventServer s : values()) if (s.label.equals(label)) return s;
		return null;
	}

	/**
	 * Сервер по адресу. У HolyWorld один адрес на хаб, Лайт, Классик и Прайм — по адресу это только
	 * «может быть Прайм», подтверждает табло (см. {@code EventTimerModule.server()}).
	 */
	public static EventServer byAddress(String key) {
		if (key.contains("funtime")) return FUNTIME;
		if (key.contains("holyworld")) return HW_PRIME;
		return null;
	}
}
