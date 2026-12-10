package dev.lumen.module.util;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Разбор сообщений сервера об ивентах. Только чистые функции — их напрямую гоняет тест.
 *
 * <p>FunTime на {@code /event delay} отвечает пачкой отдельных сообщений:
 * <pre>
 * [Ивенты]
 * [1] Метеоритный дождь:                       ← или «[1] До следующего ивента: 7 мин 10 сек»
 * || Статус: » Заспавнится через 2 мин 42 сек
 * [2] Аир-дроп:
 * || Статус: » Лутание (27 сек)
 * || Координаты: [2343 108 -60]
 * </pre>
 * А призванный игроком ивент объявляет рамкой:
 * {@code ╔══« Аирдроп »══╗ / ║ Призван игроком X / ║ на координатах [x y z] / ╚══╝}.
 */
public final class EventText {
	private EventText() {
	}

	private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;

	/** Число + единица: «5 мин», «13 секунд», «1 ч.», «30s». Голое «м» — это метры, не минуты. */
	private static final Pattern UNIT = Pattern.compile(
			"(\\d{1,6})\\s*(час(?:а|ов)?|ч\\.?|мин(?:ут[аыу]?|\\.)?|м\\.|сек(?:унд[аыу]?|\\.)?|с\\.|h|min|sec|s)(?![\\p{L}])", FLAGS);
	/** «23:13», «1:02:03»; с «в » перед — время суток. */
	private static final Pattern CLOCK = Pattern.compile("(?<![\\d:])(\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?![\\d:])");
	private static final Pattern AT_CLOCK_PREFIX = Pattern.compile("(?:^|\\s)(?:в|at)\\s*$", FLAGS);
	/** Время словом: «появится через минуту». */
	private static final Pattern WORD_TIME = Pattern.compile("через\\s+(полчаса|час|полминуты|пару минут|минуту|несколько секунд|секунду)(?![\\p{L}])", FLAGS);

	/** «X: 100 Y: 64 Z: -200», «x100 y64 z-200» (х/у бывают кириллицей). */
	private static final Pattern XYZ_LABELED = Pattern.compile(
			"[xх]\\s*[:=]?\\s*(-?\\d{1,8})(?:[.,]\\d+)?[^\\d\\-]{1,8}?[yу]\\s*[:=]?\\s*(-?\\d{1,4})(?:[.,]\\d+)?[^\\d\\-]{1,8}?z\\s*[:=]?\\s*(-?\\d{1,8})", FLAGS);
	/** Три числа подряд: «[1200 70 -3400]», «1200, 70, -3400». */
	private static final Pattern XYZ_PLAIN = Pattern.compile(
			"(?<![\\d.\\-])(-?\\d{1,8})(?:\\.\\d+)?(?:\\s*[,;]\\s*|\\s+)(-?\\d{1,3})(?:\\.\\d+)?(?:\\s*[,;]\\s*|\\s+)(-?\\d{1,8})(?:\\.\\d+)?(?![\\d.])");

	/** «[2] Аир-дроп:» / «[1] До следующего ивента: 7 мин 10 сек». */
	private static final Pattern LIST_ENTRY = Pattern.compile("^\\[(\\d{1,3})]\\s*([^:\\[\\]]{2,48}?)\\s*:\\s*(.*)$");
	/** «|| Статус: » Лутание (27 сек)», «|| Координаты: [1 2 3]». */
	private static final Pattern LIST_FIELD = Pattern.compile("^\\|\\|\\s*([^:]{2,24}?)\\s*:\\s*»?\\s*(.*)$");
	/** Заголовок рамки призванного ивента «╔═══« Аирдроп »═══╗». */
	private static final Pattern BOX_TITLE = Pattern.compile("«\\s*([^»]{2,40}?)\\s*»");
	/** Заголовок рамки планового ивента «║ ||| [Вулкан] |||» (числа в скобках — это координаты, не имя). */
	private static final Pattern BOX_BRACKET = Pattern.compile("\\[\\s*(\\p{L}[^\\]\\d]{1,39}?)\\s*]", FLAGS);
	/** «Уровень лута: Элитный». */
	private static final Pattern LOOT = Pattern.compile("уровень лута\\s*:\\s*(\\p{L}+)", FLAGS);

	/** Чат с каналом: «ɢ | Nick титул: текст», «ʟ | «ранг» Nick: текст» — значок канала и «|». */
	private static final Pattern CHANNEL_PREFIX = Pattern.compile("^[^\\s|]{1,2}\\s*\\|\\s");
	/** «Nick » текст», «Nick: текст» — так выглядит чат игроков, ему не верим. */
	private static final Pattern PLAYER_PREFIX = Pattern.compile("([a-z0-9_]{3,16})\\s*(?:»|>>|>|:|→|->|⇨|\\|)");
	/** Слова, которые бывают в префиксах самого сервера («FunTime » …»). */
	private static final List<String> SERVER_WORDS = List.of("funtime", "ft", "server", "info", "event", "events", "system");

	/** Каноническое название по ключевому слову. Порядок важен: «загадочный маяк» раньше «маяка». */
	private static final Map<String, String> NAMES = new LinkedHashMap<>();

	static {
		NAMES.put("сундук смерти", "Сундук смерти");
		NAMES.put("загадочн", "Загадочный маяк");
		NAMES.put("мистическ", "Мистический сундук");
		NAMES.put("мистик", "Мистический сундук");
		NAMES.put("маяк", "Маяк-убийца");
		NAMES.put("вулкан", "Вулкан");
		NAMES.put("метеор", "Метеоритный дождь");
		NAMES.put("алтар", "Алтарь нежити");
		NAMES.put("рулетк", "Игровая рулетка");
		NAMES.put("аир-дроп", "Аир-дроп");
		NAMES.put("аирдроп", "Аир-дроп");
		NAMES.put("эирдроп", "Аир-дроп");
		NAMES.put("airdrop", "Аир-дроп");
		NAMES.put("air drop", "Аир-дроп");
		// HolyWorld Прайм (имена как в API; «Боссы» раньше «Босса»)
		NAMES.put("боссы", "Боссы");
		NAMES.put("босс", "Босс");
		NAMES.put("древний город", "Древний город");
		NAMES.put("золотой боб", "Золотой БоБ");
		NAMES.put("пандор", "Ящик Пандоры");
		NAMES.put("испытательн", "Испытательное сумасшествие");
	}

	private static final Pattern QUOTED = Pattern.compile("[«\"“„]([^»\"“”„]{2,32})[»\"”“]");

	/** Нижний регистр, ё → е, неразрывные пробелы → обычные. */
	public static String normalize(String s) {
		return s.toLowerCase(Locale.ROOT).replace('ё', 'е').replace('\u00A0', ' ').replace('\u202F', ' ').trim();
	}

	/**
	 * Строки сообщения. По «|» не режем: «[1] Вулкан: || Начнётся через 32 сек» —
	 * имя и время в одной строке, разрежешь — время потеряет хозяина.
	 */
	public static List<String> parts(String message) {
		List<String> out = new ArrayList<>();
		for (String line : message.split("\\R")) {
			String t = line.trim();
			if (!t.isEmpty()) out.add(t);
		}
		return out;
	}

	// ------------------------------------------------------------------ список /event delay

	/** «[Ивенты]» — начало ответа на /event delay. */
	public static boolean isListHeader(String low) {
		return low.equals("[ивенты]") || low.equals("[events]");
	}

	public record Entry(int index, String name, String rest) {
		/** «[1] До следующего ивента: …» — плановый ивент без названия. */
		public boolean isNextUnknown() {
			return normalize(name).startsWith("до следующ");
		}
	}

	/** Строка-запись списка или null. */
	public static Entry listEntry(String line) {
		Matcher m = LIST_ENTRY.matcher(line.trim());
		return m.matches() ? new Entry(Integer.parseInt(m.group(1)), m.group(2).trim(), m.group(3).trim()) : null;
	}

	/** Поле записи: ключ в нижнем регистре («статус», «координаты») и значение; или null. */
	public record Field(String key, String value) {
	}

	public static Field listField(String line) {
		Matcher m = LIST_FIELD.matcher(line.trim());
		return m.matches() ? new Field(normalize(m.group(1)), m.group(2).trim()) : null;
	}

	/**
	 * Название ивента из рамки-объявления или null, если это не рамка:
	 * «╔═« Аирдроп »═╗ ║ Призван игроком X …» или «╔═╦═╗ ║ ||| [Вулкан] ||| ║ Уровень лута: Элитный …».
	 */
	public static String boxTitle(String message) {
		String t = message.trim();
		if (t.isEmpty() || t.charAt(0) != '╔') return null; // рамку рисует сервер; чат игрока начинается с ника
		Matcher m = BOX_TITLE.matcher(t);
		if (m.find()) return m.group(1).trim();
		m = BOX_BRACKET.matcher(t);
		return m.find() ? m.group(1).trim() : null;
	}

	/** Уровень лута из рамки («элитный») или null. */
	public static String lootLevel(String message) {
		Matcher m = LOOT.matcher(message);
		return m.find() ? normalize(m.group(1)) : null;
	}

	/**
	 * Фаза ивента из статуса без времени: «Заспавнится через 2 мин» → «до спавна»,
	 * «Лутание (27 сек)» → «лутание», «Air Drop 27 сек» у аир-дропа → «до старта».
	 */
	public static String phase(String status, String eventName) {
		String low = normalize(status);
		if (low.contains("заспавн") || low.contains("появится") || low.contains("начнется")) return "до спавна";
		if (low.contains("лутан")) return "лутание";
		String bare = UNIT.matcher(low).replaceAll("").replaceAll("[()\\[\\]»:–-]", " ").replaceAll("\\s+", " ").trim();
		if (bare.isEmpty() || bare.equals("через")) return "до старта";
		String known = knownName(bare);
		if (known != null && known.equals(displayName(eventName))) return "до старта"; // «Air Drop 27 сек» у «Аир-дропа»
		return bare;
	}

	/** Каноническое имя («Аирдроп» → «Аир-дроп»), иначе как есть с заглавной. */
	public static String displayName(String raw) {
		String known = knownName(normalize(raw));
		if (known != null) return known;
		String t = raw.trim();
		return t.isEmpty() ? "Ивент" : Character.toUpperCase(t.charAt(0)) + t.substring(1);
	}

	// ------------------------------------------------------------------ время, имена, координаты

	/** Секунды до события, -1 — времени в строке нет. */
	public static long seconds(String low) {
		return seconds(low, ZonedDateTime.now(ZoneId.of("Europe/Moscow")));
	}

	/** То же, но «сейчас» задаётся снаружи (для теста «в 18:00»). */
	public static long seconds(String low, ZonedDateTime nowMsk) {
		Matcher m = UNIT.matcher(low);
		long total = 0;
		boolean any = false;
		while (m.find()) {
			long n = Long.parseLong(m.group(1));
			String u = m.group(2).toLowerCase(Locale.ROOT);
			if (u.startsWith("ч") || u.equals("h")) total += n * 3600;
			else if (u.startsWith("м") || u.equals("min")) total += n * 60;
			else total += n;
			any = true;
		}
		if (any) return total;

		Matcher w = WORD_TIME.matcher(low);
		if (w.find()) {
			return switch (w.group(1).toLowerCase(Locale.ROOT)) {
				case "полчаса" -> 1800;
				case "час" -> 3600;
				case "полминуты" -> 30;
				case "пару минут" -> 120;
				case "минуту" -> 60;
				case "несколько секунд" -> 5;
				default -> 1;
			};
		}

		Matcher c = CLOCK.matcher(low);
		if (!c.find()) return -1;
		int a = Integer.parseInt(c.group(1)), b = Integer.parseInt(c.group(2));
		if (b > 59) return -1;
		boolean timeOfDay = AT_CLOCK_PREFIX.matcher(low.substring(0, c.start())).find();
		if (timeOfDay) {
			if (a > 23) return -1;
			ZonedDateTime at = nowMsk.with(LocalTime.of(a, b));
			if (!at.isAfter(nowMsk)) at = at.plusDays(1);
			return java.time.Duration.between(nowMsk, at).getSeconds();
		}
		if (c.group(3) != null) {
			int s = Integer.parseInt(c.group(3));
			return s > 59 ? -1 : a * 3600L + b * 60L + s;
		}
		return a * 60L + b;
	}

	/** Строка про ивент: есть слово «ивент»/«мероприятие»/«event» или известное название. */
	public static boolean isEventLine(String low) {
		return low.contains("ивент") || low.contains("мероприят") || low.contains("event") || knownName(low) != null;
	}

	// ------------------------------------------------------------------ общий разбор

	/** Известное название ивента или null. */
	public static String knownName(String low) {
		for (Map.Entry<String, String> e : NAMES.entrySet()) {
			if (low.contains(e.getKey())) return e.getValue();
		}
		return null;
	}

	/** Название: известное, иначе в кавычках («ивент «Шахта»»), иначе null. */
	public static String name(String original) {
		String low = normalize(original);
		String known = knownName(low);
		if (known != null) return known;
		Matcher q = QUOTED.matcher(original);
		if (q.find()) {
			String n = q.group(1).trim();
			if (!n.isEmpty()) return Character.toUpperCase(n.charAt(0)) + n.substring(1);
		}
		return null;
	}

	/** Координаты {x, y, z} или null. Y проверяем на правдоподобие (−64…320). */
	public static int[] coords(String low) {
		Matcher m = XYZ_LABELED.matcher(low);
		if (m.find()) {
			int[] r = toInts(m);
			if (r != null) return r;
		}
		m = XYZ_PLAIN.matcher(low);
		while (m.find()) {
			int[] r = toInts(m);
			if (r != null) return r;
		}
		return null;
	}

	private static int[] toInts(Matcher m) {
		try {
			int x = Integer.parseInt(m.group(1)), y = Integer.parseInt(m.group(2)), z = Integer.parseInt(m.group(3));
			if (y < -64 || y > 320) return null;
			if (Math.abs(x) > 30_000_000 || Math.abs(z) > 30_000_000) return null;
			return new int[]{x, y, z};
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/**
	 * Похоже на сообщение игрока: до первого «ивентового» слова стоит «ник »»/«ник:».
	 * Сервер пишет от себя без ника, а фейки в чате на анархии — обычное дело.
	 */
	public static boolean looksLikePlayerChat(String low) {
		if (CHANNEL_PREFIX.matcher(low).find()) return true;
		int cut = firstKeyword(low);
		String prefix = cut < 0 ? low : low.substring(0, cut);
		Matcher m = PLAYER_PREFIX.matcher(prefix);
		while (m.find()) {
			if (!SERVER_WORDS.contains(m.group(1))) return true;
		}
		return false;
	}

	private static int firstKeyword(String low) {
		int best = -1;
		List<String> keys = new ArrayList<>(NAMES.keySet());
		keys.add("ивент");
		keys.add("event");
		keys.add("до следующ");
		keys.add("мероприят");
		for (String k : keys) {
			int i = low.indexOf(k);
			if (i >= 0 && (best < 0 || i < best)) best = i;
		}
		return best;
	}

	/**
	 * Сервер не знает команду: «Неизвестная или неполная команда… event delay<--[ЗДЕСЬ]» (ванилла, лобби),
	 * «Лобби ▶ Команды не существует». Значит, в этом мире спрашивать нечем.
	 */
	public static boolean isUnknownCommand(String low) {
		return low.contains("неизвестная или неполная команда") || low.contains("unknown or incomplete command")
				|| low.contains("неизвестная команда") || low.contains("unknown command") || low.contains("команды не существует");
	}

	/** Ответ сервера на нашу команду, который не разобрался, но тоже наш (ошибка, «нет ивентов»). */
	public static boolean isQueryNoise(String low) {
		return low.contains("ивент") || low.contains("мероприят") || low.contains("event") || low.contains("неизвестн") || low.contains("unknown")
				|| low.contains("недоступн") || low.contains("нельзя") || low.contains("команд");
	}

	/** 1393 → «23:13», 4000 → «1:06:40». */
	public static String format(long secondsLeft) {
		long s = Math.max(0, secondsLeft);
		long h = s / 3600, m = s % 3600 / 60, sec = s % 60;
		return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) : String.format(Locale.ROOT, "%d:%02d", m, sec);
	}
}
