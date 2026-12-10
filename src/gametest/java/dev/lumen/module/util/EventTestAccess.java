package dev.lumen.module.util;

/** Доступ теста к package-private частям таймера ивентов (тот же пакет, тот же загрузчик). */
public final class EventTestAccess {
	private EventTestAccess() {
	}

	/** Вместо команды сервера — безвредная, по счёту которой видно, что запрос ушёл. */
	public static void setQueryCommand(String command) {
		EventTimerModule.queryOverride = command;
	}

	/** Без сети: данные сайта HolyWorld тест подаёт сам. */
	public static void setApiOffline(boolean offline) {
		EventTimerModule.apiOffline = offline;
	}

	/** Окно ответа на свою команду закрылось — дальше сообщения «непрошеные». */
	public static void expireReplyWindow(EventTimerModule m) {
		m.replyUntil = 0;
	}

	/** Отложить плановый запрос надолго — чтобы проверить, что переспрашивает именно смена мира. */
	public static void postponeQuery(EventTimerModule m) {
		m.nextQueryAt = System.currentTimeMillis() + 600_000;
	}

	/** Ответ сайта для Прайма (расписание + идущие), как пришёл бы из сети. */
	public static void applyPrime(EventTimerModule m, String timetable, String current) {
		m.applyPrime(HolyWorldApi.timetable(timetable), HolyWorldApi.running(current), System.currentTimeMillis());
	}

	/** Сервер ответил «неизвестная команда» — модуль молчит до смены мира. */
	public static boolean commandMissing(EventTimerModule m) {
		return m.cmdMissing;
	}

	/** Когда модуль последний раз спросил сервер (мс). */
	public static long lastQuery(EventTimerModule m) {
		return m.lastQuery;
	}

	/** Разрешить спросить прямо сейчас (без паузы 15 с) — чтобы проверить, что модуль всё равно молчит. */
	public static void allowQueryNow(EventTimerModule m) {
		m.lastQuery = 0;
		m.nextQueryAt = System.currentTimeMillis();
	}

	public static String emptyStatus(EventTimerModule m) {
		return m.emptyStatus(System.currentTimeMillis());
	}

	/** Адрес сервера вместо настоящего (в одиночке его нет); null — настоящий. */
	public static void setAddress(String address) {
		EventTimerModule.addressOverride = address;
	}

	/** Последняя всплывашка модуля. */
	public static String lastAlert(EventTimerModule m) {
		return m.lastAlert;
	}

	/** Что пишет плашка-стрелка: «имя|дистанция|время пути». */
	public static String arrowText(EventTimerModule m) {
		return m.arrowText();
	}

	/** Поворот стрелки к точке, рад. */
	public static float bearing(double x, double z, float yaw, int px, int pz) {
		return EventTimerModule.bearing(new net.minecraft.world.phys.Vec3(x, 64, z), yaw, new int[]{px, 64, pz});
	}

	/** Последняя метка смерти: «имя@x,y,z», пусто — не было; «!» в конце — метки уже нет в списке. */
	public static String deathMark(DeathMarkModule m) {
		var w = m.last;
		if (w == null) return "";
		boolean listed = dev.lumen.module.ModuleManager.get(WaypointsModule.class).points.list().contains(w);
		return w.name + "@" + w.x + "," + w.y + "," + w.z + (listed ? "" : "!");
	}

	/** Метки смерти «старые» — «дошёл» убирает их сразу. */
	public static void expireDeathGrace(DeathMarkModule m) {
		m.placedAt.clear();
	}
}
