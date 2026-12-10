package dev.lumen.i18n;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lumen.LumenClient;
import net.minecraft.client.Minecraft;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Перевод интерфейса: русский — исходный язык (он же ключ словаря), есть украинский и английский.
 * Переводим при отрисовке (SdfFont/Ui зовут {@link #tr}), поэтому в коде и конфигах всё по-русски,
 * а сохранённые настройки не ломаются от смены языка.
 *
 * <p>Словарь {@code assets/lumen/lang/ui.json}: {@code {"Русская строка": {"uk": "…", "en": "…"}}}.
 * Ключ с {@code {0}}, {@code {1}} — шаблон: «сверено {0} мин» ловит «сверено 3 мин», куски на месте
 * {@code {n}} переводятся тоже. Строка из частей через « · » переводится по частям.
 */
public final class Lang {
	private Lang() {
	}

	public enum Code {
		RU, UK, EN
	}

	/** Как в настройке «Язык» в ClickGUI. */
	public static final String AUTO = "Авто";
	public static final String[] CHOICES = {AUTO, "Русский", "Українська", "English"};

	private static final Pattern CYRILLIC = Pattern.compile("[А-Яа-яЁёІіЇїЄєҐґ]");
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d)}");
	private static final String SEP = " · ";

	private record Template(Pattern pattern, int[] order, String uk, String en, int literal) {
	}

	private static Map<String, String[]> exact = Map.of();
	/** Готовые переводы (украинские и английские): их повторно не переводим — текст уже переведён. */
	private static Set<String> outputs = Set.of();
	private static List<Template> templates = List.of();
	private static Code active = Code.RU;
	private static String choice = AUTO;
	private static final Map<String, String> CACHE = new LinkedHashMap<>(512, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, String> e) {
			return size() > 4096;
		}
	};

	/** Тест: копить строки без перевода. */
	private static boolean recording;
	private static final Set<String> MISSES = Collections.synchronizedSet(new TreeSet<>());

	public static Code active() {
		return active;
	}

	/** Выбор из настройки «Язык»; «Авто» — как язык Minecraft. Зовётся каждый тик (дёшево). */
	public static void update(String setting) {
		choice = setting;
		Code next = resolve(setting, Minecraft.getInstance().options.languageCode);
		if (next != active) {
			active = next;
			synchronized (CACHE) {
				CACHE.clear();
			}
		}
	}

	/** uk_ua → украинский; ru_ru, be_by, kk_kz → русский; остальное — английский. */
	public static Code resolve(String setting, String mcLanguage) {
		switch (setting) {
			case "Русский":
				return Code.RU;
			case "Українська":
				return Code.UK;
			case "English":
				return Code.EN;
			default:
				String l = mcLanguage == null ? "" : mcLanguage.toLowerCase(Locale.ROOT);
				if (l.startsWith("uk")) return Code.UK;
				if (l.startsWith("ru") || l.startsWith("be") || l.startsWith("kk")) return Code.RU;
				return Code.EN;
		}
	}

	/** Перевод строки интерфейса на активный язык; нет перевода — как есть. */
	public static String tr(String s) {
		if (s == null || s.isEmpty()) return s;
		if (active == Code.RU && !recording) return s;
		if (!CYRILLIC.matcher(s).find() || outputs.contains(s)) return s;
		synchronized (CACHE) {
			String hit = CACHE.get(s);
			if (hit != null) return hit;
		}
		String out = translate(s, active == Code.RU ? Code.EN : active, 0, recording ? MISSES : null);
		if (active == Code.RU) out = s; // только копили промахи
		synchronized (CACHE) {
			CACHE.put(s, out);
		}
		return out;
	}

	private static String translate(String s, Code to, int depth, Set<String> miss) {
		if (!CYRILLIC.matcher(s).find()) return s;
		String[] e = exact.get(s);
		if (e != null) return pick(e[0], e[1], to, s);
		String trimmed = s.strip();
		if (trimmed.length() != s.length() && !trimmed.isEmpty()) {
			int lead = s.indexOf(trimmed.charAt(0));
			return s.substring(0, lead) + translate(trimmed, to, depth, miss) + s.substring(lead + trimmed.length());
		}
		if (depth < 4 && s.contains(SEP)) {
			String[] parts = s.split(Pattern.quote(SEP), -1);
			StringBuilder b = new StringBuilder();
			for (int i = 0; i < parts.length; i++) {
				if (i > 0) b.append(SEP);
				b.append(translate(parts[i], to, depth + 1, miss));
			}
			return b.toString();
		}
		if (depth < 4) {
			for (Template t : templates) {
				Matcher m = t.pattern().matcher(s);
				if (!m.matches()) continue;
				String value = to == Code.UK ? t.uk() : t.en();
				if (value == null) break;
				value = plurals(value, t.order(), m);
				for (int i = 0; i < t.order().length; i++) {
					String part = m.group(i + 1);
					String tp = CYRILLIC.matcher(part).find() ? translate(part, to, depth + 1, miss) : part;
					value = value.replace("{" + t.order()[i] + "}", tp);
				}
				return value;
			}
		}
		if (miss != null) miss.add(s);
		return s;
	}

	/** «{0|конфіг|конфіги|конфігів}» — форма по числу из {0}: две формы — английское правило, три — славянское. */
	private static final Pattern PLURAL = Pattern.compile("\\{(\\d)\\|([^}]*)}");

	private static String plurals(String value, int[] order, Matcher m) {
		if (value.indexOf('|') < 0) return value;
		Matcher p = PLURAL.matcher(value);
		StringBuilder b = new StringBuilder();
		while (p.find()) {
			int idx = Integer.parseInt(p.group(1));
			long n = 0;
			for (int i = 0; i < order.length; i++) {
				if (order[i] != idx) continue;
				try {
					n = Long.parseLong(m.group(i + 1).replaceAll("[^0-9]", ""));
				} catch (NumberFormatException ignored) {
					// не число — берём «много»
				}
			}
			String[] forms = p.group(2).split("\\|", -1);
			String form;
			if (forms.length == 2) {
				form = n == 1 ? forms[0] : forms[1];
			} else {
				long d = n % 10, h = n % 100;
				form = d == 1 && h != 11 ? forms[0] : d >= 2 && d <= 4 && (h < 12 || h > 14) ? forms[1] : forms[forms.length - 1];
			}
			p.appendReplacement(b, Matcher.quoteReplacement(form));
		}
		p.appendTail(b);
		return b.toString();
	}

	private static String pick(String uk, String en, Code to, String fallback) {
		String v = to == Code.UK ? uk : en;
		return v != null ? v : fallback;
	}

	// ------------------------------------------------------------------ словарь

	/** Читает словарь из ресурсов мода. */
	public static void load() {
		try (InputStream in = Lang.class.getResourceAsStream("/assets/lumen/lang/ui.json")) {
			if (in == null) {
				LumenClient.LOGGER.warn("[Lang] нет assets/lumen/lang/ui.json — интерфейс только по-русски");
				return;
			}
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			Map<String, String[]> ex = new HashMap<>();
			Set<String> outs = new java.util.HashSet<>();
			List<Template> tpl = new ArrayList<>();
			for (Map.Entry<String, JsonElement> e : root.entrySet()) {
				if (!e.getValue().isJsonObject()) continue;
				JsonObject o = e.getValue().getAsJsonObject();
				String uk = o.has("uk") ? o.get("uk").getAsString() : null;
				String en = o.has("en") ? o.get("en").getAsString() : null;
				String key = e.getKey();
				if (PLACEHOLDER.matcher(key).find()) {
					tpl.add(template(key, uk, en));
				} else {
					ex.put(key, new String[]{uk, en});
					// украинский перевод, совпавший с русским ключом другой строки, — не «готовый»
					if (uk != null && !uk.equals(key)) outs.add(uk);
					if (en != null) outs.add(en);
				}
			}
			// длиннее неизменная часть — точнее шаблон: «до старта {0}» раньше «{0} м»
			tpl.sort(Comparator.comparingInt(Template::literal).reversed());
			for (String k : ex.keySet()) outs.remove(k);
			exact = ex;
			outputs = outs;
			templates = tpl;
			synchronized (CACHE) {
				CACHE.clear();
			}
			LumenClient.LOGGER.info("[Lang] словарь: {} строк, {} шаблонов", ex.size(), tpl.size());
		} catch (Exception ex) {
			LumenClient.LOGGER.error("[Lang] словарь не прочитался", ex);
		}
	}

	private static Template template(String key, String uk, String en) {
		StringBuilder re = new StringBuilder("^");
		List<Integer> order = new ArrayList<>();
		Matcher m = PLACEHOLDER.matcher(key);
		int last = 0, literal = 0;
		while (m.find()) {
			String lit = key.substring(last, m.start());
			re.append(Pattern.quote(lit));
			literal += lit.length();
			re.append("(.+?)");
			order.add(Integer.parseInt(m.group(1)));
			last = m.end();
		}
		String tail = key.substring(last);
		re.append(Pattern.quote(tail)).append('$');
		literal += tail.length();
		return new Template(Pattern.compile(re.toString(), Pattern.DOTALL), order.stream().mapToInt(Integer::intValue).toArray(), uk, en, literal);
	}

	// ------------------------------------------------------------------ тест: какие строки без перевода

	public static void startRecording() {
		recording = true;
		MISSES.clear();
		synchronized (CACHE) {
			CACHE.clear();
		}
	}

	public static List<String> misses() {
		synchronized (MISSES) {
			return new ArrayList<>(MISSES);
		}
	}

	/** Перевод на заданный язык мимо настройки (тест). */
	public static String to(Code code, String s) {
		if (code == Code.RU || s == null || !CYRILLIC.matcher(s).find()) return s;
		return translate(s, code, 0, null);
	}

	/** Есть перевод строки на этот язык (целиком, шаблоном или по частям через « · »). */
	public static boolean has(Code code, String s) {
		if (code == Code.RU || s == null || !CYRILLIC.matcher(s).find()) return true;
		Set<String> local = new java.util.HashSet<>();
		translate(s, code, 0, local);
		return local.isEmpty();
	}

	public static String choice() {
		return choice;
	}
}
