package dev.lumen.module.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Открытый API HolyWorld ({@code https://api.holyworld.me}) — расписание Прайма. Без авторизации, только GET,
 * в запросе нет ничего об игроке. Разбор — чистые функции (их гоняет тест), сеть — асинхронно.
 *
 * <pre>
 * /v2/prime/events/timetable  {"bosses":"2026-12-09T13:00:00Z", "ancient_city":"…", …}
 * /v2/prime/events/current    [{"plugin":"bosses","state":"RUNNING","server":"2",…}]
 * </pre>
 */
public final class HolyWorldApi {
	private HolyWorldApi() {
	}

	static final String BASE = "https://api.holyworld.me";
	private static HttpClient http;

	/** Плановый ивент Прайма: имя и время старта, мс. */
	public record Planned(String name, long at) {
	}

	/** GET; тело ответа или исключение. Колбэки идут в чужом потоке — в клиент их отдаёт вызывающий. */
	static CompletableFuture<String> get(String path) {
		if (http == null) {
			http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NORMAL).build();
		}
		HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + path)).timeout(Duration.ofSeconds(8))
				.header("Accept", "application/json").GET().build();
		return http.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
			if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode() + " " + path);
			return r.body();
		});
	}

	private static final Map<String, String> PRIME = Map.of(
			"bosses", "Боссы",
			"golden_bob", "Золотой БоБ",
			"pandora_box", "Ящик Пандоры",
			"ancient_city", "Древний город",
			"test_chamber", "Испытательное сумасшествие");

	/** Имя ивента Прайма по id из API; незнакомый id — как есть, с заглавной. */
	public static String primeName(String id) {
		String known = PRIME.get(id.toLowerCase(Locale.ROOT));
		if (known != null) return known;
		String t = id.replace('_', ' ').trim();
		return t.isEmpty() ? "Ивент" : Character.toUpperCase(t.charAt(0)) + t.substring(1);
	}

	/** Расписание Прайма по времени старта. Битые записи пропускаем. */
	public static List<Planned> timetable(String json) {
		List<Planned> out = new ArrayList<>();
		JsonElement root = JsonParser.parseString(json);
		if (!root.isJsonObject()) return out;
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject().entrySet()) {
			if (!e.getValue().isJsonPrimitive()) continue;
			try {
				out.add(new Planned(primeName(e.getKey()), Instant.parse(e.getValue().getAsString()).toEpochMilli()));
			} catch (DateTimeParseException ignored) {
				// не время — пропускаем
			}
		}
		out.sort(Comparator.comparingLong(Planned::at));
		return out;
	}

	/** Идущие ивенты Прайма без повторов: на всех Праймах одно расписание. */
	public static List<String> running(String json) {
		LinkedHashSet<String> out = new LinkedHashSet<>();
		JsonElement root = JsonParser.parseString(json);
		if (!root.isJsonArray()) return new ArrayList<>(out);
		for (JsonElement el : root.getAsJsonArray()) {
			if (!el.isJsonObject()) continue;
			JsonObject o = el.getAsJsonObject();
			if (!"RUNNING".equalsIgnoreCase(str(o, "state"))) continue;
			String plugin = str(o, "plugin");
			if (plugin != null) out.add(primeName(plugin));
		}
		return new ArrayList<>(out);
	}

	private static String str(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
	}
}
