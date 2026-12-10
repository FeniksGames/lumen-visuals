package dev.lumen.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lumen.LumenClient;
import dev.lumen.hud.Notifications;
import dev.lumen.module.util.WaypointsModule;
import net.minecraft.util.Util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Конфиги-профили: снимки настроек под именем в {@code config/lumen/configs/<имя>.json}.
 * Сохранить / загрузить / удалить, обмен одной строкой через буфер, привязка к серверу —
 * при заходе на него конфиг подгружается сам. Ник и метки в профиль не входят.
 */
public final class ConfigProfiles {
	private ConfigProfiles() {
	}

	/** Начало строки для обмена — по нему узнаём свой формат при вставке. */
	static final String PREFIX = "LUMEN-CFG:";
	private static final int MAX_NAME = 32;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Профиль в списке: имя, когда сохранён (мс), к каким серверам привязан. */
	public record Profile(String name, long modified, List<String> servers) {
	}

	/** Последний загруженный/сохранённый профиль (только для подписи «активный»). */
	private static String active = "";
	/** Адрес сервера → профиль, который грузить при заходе. */
	private static final Map<String, String> bindings = new LinkedHashMap<>();
	private static String lastServer = "";

	public static Path dir() {
		return dev.lumen.platform.Platform.configDir().resolve("lumen").resolve("configs");
	}

	private static Path file(String name) {
		return dir().resolve(name + ".json");
	}

	public static String active() {
		return active;
	}

	/** Имя для файла: без запрещённых в путях символов, не длиннее 32; пустое — null. */
	public static String cleanName(String raw) {
		if (raw == null) return null;
		String t = raw.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").replaceAll("\\s+", " ").trim();
		while (t.startsWith(".")) t = t.substring(1).trim(); // «..», скрытые файлы
		if (t.length() > MAX_NAME) t = t.substring(0, MAX_NAME).trim();
		return t.isEmpty() ? null : t;
	}

	public static boolean exists(String name) {
		return name != null && Files.isRegularFile(file(name));
	}

	/** Свободное имя: «Конфиг 1», «Конфиг 2»… или base, base (2)… */
	public static String freeName(String base) {
		String b = cleanName(base);
		if (b == null) {
			String word = dev.lumen.i18n.Lang.tr("Конфиг");
			for (int i = 1; ; i++) if (!exists(word + " " + i)) return word + " " + i;
		}
		if (!exists(b)) return b;
		for (int i = 2; ; i++) {
			String n = cleanName(b.substring(0, Math.min(b.length(), MAX_NAME - 5)) + " (" + i + ")");
			if (!exists(n)) return n;
		}
	}

	public static List<Profile> list() {
		List<Profile> out = new ArrayList<>();
		if (!Files.isDirectory(dir())) return out;
		try (Stream<Path> files = Files.list(dir())) {
			files.filter(p -> p.getFileName().toString().endsWith(".json") && Files.isRegularFile(p)).forEach(p -> {
				String fn = p.getFileName().toString();
				String name = fn.substring(0, fn.length() - 5);
				long mod;
				try {
					mod = Files.getLastModifiedTime(p).toMillis();
				} catch (IOException e) {
					mod = 0;
				}
				List<String> servers = new ArrayList<>();
				for (Map.Entry<String, String> b : bindings.entrySet()) if (b.getValue().equals(name)) servers.add(b.getKey());
				out.add(new Profile(name, mod, servers));
			});
		} catch (IOException e) {
			LumenClient.LOGGER.error("Не прочитать папку конфигов", e);
		}
		out.sort(Comparator.comparing(p -> p.name().toLowerCase()));
		return out;
	}

	// ------------------------------------------------------------------ сохранить / загрузить / удалить

	/** Текущие настройки → профиль name (перезапишет такой же). */
	public static boolean save(String name) {
		String n = cleanName(name);
		if (n == null) return false;
		try {
			write(n, ConfigManager.snapshot(false));
		} catch (IOException e) {
			LumenClient.LOGGER.error("Не сохранить конфиг {}", n, e);
			return false;
		}
		active = n;
		ConfigManager.saveLater();
		return true;
	}

	private static void write(String name, JsonObject root) throws IOException {
		Path target = file(name);
		Files.createDirectories(target.getParent());
		Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
		Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
		Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	private static JsonObject read(String name) throws IOException {
		JsonElement e = JsonParser.parseString(Files.readString(file(name), StandardCharsets.UTF_8));
		if (!e.isJsonObject() || !e.getAsJsonObject().has("modules")) throw new IOException("не конфиг Lumen");
		return e.getAsJsonObject();
	}

	/** Профиль → в игру. false — файла нет или он битый (текущие настройки не тронуты). */
	public static boolean load(String name) {
		JsonObject root;
		try {
			root = read(name);
		} catch (Exception e) {
			LumenClient.LOGGER.error("Не загрузить конфиг {}", name, e);
			return false;
		}
		ConfigManager.applyProfile(root);
		active = name;
		ConfigManager.saveLater();
		return true;
	}

	public static boolean delete(String name) {
		try {
			Files.deleteIfExists(file(name));
		} catch (IOException e) {
			LumenClient.LOGGER.error("Не удалить конфиг {}", name, e);
			return false;
		}
		if (name.equals(active)) active = "";
		bindings.values().removeIf(name::equals);
		ConfigManager.saveLater();
		return true;
	}

	// ------------------------------------------------------------------ обмен строкой

	/** Профиль одной строкой для буфера: «LUMEN-CFG:» + base64(deflate(json)). null — не прочитался. */
	public static String export(String name) {
		try {
			return encode(read(name));
		} catch (Exception e) {
			LumenClient.LOGGER.error("Не выгрузить конфиг {}", name, e);
			return null;
		}
	}

	static String encode(JsonObject root) {
		byte[] raw = root.toString().getBytes(StandardCharsets.UTF_8);
		Deflater d = new Deflater(Deflater.BEST_COMPRESSION);
		d.setInput(raw);
		d.finish();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[4096];
		while (!d.finished()) out.write(buf, 0, d.deflate(buf));
		d.end();
		return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
	}

	/** Строка из буфера → JSON конфига; принимает и голый JSON. null — это не конфиг. */
	static JsonObject decode(String text) {
		if (text == null) return null;
		String t = text.trim();
		try {
			String json;
			int at = t.indexOf(PREFIX);
			if (at >= 0) {
				String b64 = t.substring(at + PREFIX.length()).replaceAll("\\s+", "");
				byte[] packed = Base64.getUrlDecoder().decode(b64);
				Inflater inf = new Inflater();
				inf.setInput(packed);
				ByteArrayOutputStream out = new ByteArrayOutputStream();
				byte[] buf = new byte[4096];
				while (!inf.finished()) {
					int n = inf.inflate(buf);
					if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
					out.write(buf, 0, n);
					if (out.size() > 4_000_000) break; // не конфиг — бомба
				}
				inf.end();
				json = out.toString(StandardCharsets.UTF_8);
			} else if (t.startsWith("{")) {
				json = t;
			} else {
				return null;
			}
			JsonElement e = JsonParser.parseString(json);
			if (!e.isJsonObject() || !e.getAsJsonObject().has("modules")) return null;
			JsonObject root = e.getAsJsonObject();
			root.remove("nick"); // чужой ник и метки не берём, даже если их положили руками
			root.remove("profiles");
			return root;
		} catch (IllegalArgumentException | DataFormatException | com.google.gson.JsonParseException e) {
			return null;
		}
	}

	/** Вставить конфиг из строки как новый профиль. Имя — свободное от base. null — строка не конфиг. */
	public static String importText(String text, String base) {
		JsonObject root = decode(text);
		if (root == null) return null;
		String name = freeName(base == null || base.isBlank() ? "Импорт" : base);
		try {
			write(name, root);
		} catch (IOException e) {
			LumenClient.LOGGER.error("Не сохранить импортированный конфиг", e);
			return null;
		}
		return name;
	}

	// ------------------------------------------------------------------ привязка к серверу

	/** Адрес текущего сервера (или «sp:мир»); пусто — не в игре. */
	public static String currentServer() {
		return WaypointsModule.serverKey();
	}

	/** Привязать профиль к текущему серверу или отвязать, если уже привязан. true — теперь привязан. */
	public static boolean toggleBinding(String name) {
		String key = currentServer();
		if (key.isEmpty()) return false;
		boolean bound = name.equals(bindings.get(key));
		if (bound) bindings.remove(key);
		else bindings.put(key, name);
		ConfigManager.saveLater();
		return !bound;
	}

	public static boolean isBoundHere(String name) {
		String key = currentServer();
		return !key.isEmpty() && name.equals(bindings.get(key));
	}

	/** «funtime.sh», «мир «Тест»» — для подписи. */
	public static String serverLabel(String key) {
		return key.startsWith("sp:") ? "мир «" + key.substring(3) + "»" : key;
	}

	/** Каждый тик: зашли на сервер с привязанным конфигом — грузим его (при каждом заходе). */
	public static void tick(boolean inGame) {
		String key = inGame ? currentServer() : "";
		if (key.equals(lastServer)) return;
		lastServer = key;
		String name = bindings.get(key);
		if (name == null || name.equals(active) || !exists(name)) return;
		if (load(name)) Notifications.push("Конфиги", "«" + name + "» — для " + serverLabel(key), true);
	}

	/** Тест: «перезайти» на тот же сервер. */
	static void forgetServer() {
		lastServer = "";
	}

	public static void openFolder() {
		try {
			Files.createDirectories(dir());
		} catch (IOException e) {
			LumenClient.LOGGER.error("Не создать папку конфигов", e);
		}
		Util.getPlatform().openPath(dir());
	}

	// ------------------------------------------------------------------ в основном конфиге

	static JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("active", active);
		JsonObject b = new JsonObject();
		for (Map.Entry<String, String> e : bindings.entrySet()) b.addProperty(e.getKey(), e.getValue());
		o.add("servers", b);
		return o;
	}

	static void fromJson(JsonObject o) {
		bindings.clear();
		active = "";
		if (o == null) return;
		if (o.has("active") && o.get("active").isJsonPrimitive()) active = o.get("active").getAsString();
		JsonObject b = ConfigManager.obj(o, "servers");
		if (b != null) {
			for (Map.Entry<String, JsonElement> e : b.entrySet()) {
				if (e.getValue().isJsonPrimitive()) bindings.put(e.getKey(), e.getValue().getAsString());
			}
		}
	}
}
