package dev.lumen.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.lumen.LumenClient;
import dev.lumen.config.ConfigManager;
import dev.lumen.mixin.MinecraftAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.core.UUIDUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/**
 * Ник для серверов без лицензии: подменяем Minecraft.user на офлайн-пользователя
 * (имя + офлайн-UUID). Логин отправляет серверу именно его. На лицензионных
 * серверах с другим ником не пустит — для них есть «аккаунт лаунчера».
 *
 * <p>Сохранённые ники — список {@link Account} (экран «Аккаунты»): имя и когда с ним заходил в мир.
 */
public final class NickManager {
	private static final Pattern VALID = Pattern.compile("[A-Za-z0-9_]{3,16}");
	/** Больше ников не держим — список и так длинный. */
	public static final int MAX_ACCOUNTS = 100;
	/** Настоящий пользователь лаунчера — чтобы вернуть его. */
	private static User original;
	/** Сохранённый ник ("" — свой аккаунт). */
	private static String saved = "";
	private static boolean pending;

	/** Сохранённый ник: имя и когда последний раз заходил с ним в мир (0 — ещё не заходил). */
	public static final class Account {
		public final String name;
		public long lastUsed;

		public Account(String name, long lastUsed) {
			this.name = name;
			this.lastUsed = lastUsed;
		}
	}

	private static final List<Account> ACCOUNTS = new ArrayList<>();
	/** Когда заходил с аккаунтом лаунчера. */
	private static long originalLastUsed;

	private NickManager() {
	}

	public static boolean valid(String name) {
		return name != null && VALID.matcher(name).matches();
	}

	public static String current() {
		return Minecraft.getInstance().getUser().getName();
	}

	/** Аккаунт лаунчера (до подмены). */
	public static User original() {
		return original != null ? original : Minecraft.getInstance().getUser();
	}

	public static String accountName() {
		return original().getName();
	}

	public static boolean isChanged() {
		return original != null && Minecraft.getInstance().getUser() != original;
	}

	public static String saved() {
		return saved;
	}

	/** Офлайн-UUID ника — как его посчитает сервер без лицензии (и скин по умолчанию от него). */
	public static UUID offlineId(String name) {
		return UUIDUtil.createOfflinePlayerUUID(name);
	}

	/** Из конфига; применится при первом тике/открытии главного меню. */
	public static void load(String name) {
		saved = name == null ? "" : name;
		pending = true;
		if (valid(saved)) remember(saved); // ник из старого конфига — в список аккаунтов
	}

	public static void applySaved() {
		if (!pending) return;
		pending = false;
		if (valid(saved)) set(saved, false);
	}

	public static void apply(String name) {
		set(name, true);
	}

	public static void reset() {
		set(null, true);
	}

	private static void set(String name, boolean save) {
		Minecraft mc = Minecraft.getInstance();
		if (original == null) original = mc.getUser();
		MinecraftAccessor acc = (MinecraftAccessor) mc;
		if (name == null || name.equals(original.getName())) {
			acc.lumen$setUser(original);
			saved = "";
		} else {
			acc.lumen$setUser(new User(name, offlineId(name), original.getAccessToken(),
					original.getXuid(), original.getClientId()));
			saved = name;
		}
		LumenClient.LOGGER.info("Ник: {}", mc.getUser().getName());
		if (save) ConfigManager.saveLater();
	}

	// ------------------------------------------------------------------ список аккаунтов

	/** Сохранённые ники: последние использованные сверху. */
	public static List<Account> accounts() {
		List<Account> out = new ArrayList<>(ACCOUNTS);
		out.sort((a, b) -> Long.compare(b.lastUsed, a.lastUsed));
		return Collections.unmodifiableList(out);
	}

	public static Account find(String name) {
		for (Account a : ACCOUNTS) if (a.name.equalsIgnoreCase(name)) return a;
		return null;
	}

	/** Добавить ник в список (если такого ещё нет). false — ник кривой или список полон. */
	public static boolean remember(String name) {
		if (!valid(name)) return false;
		if (find(name) != null) return true;
		if (ACCOUNTS.size() >= MAX_ACCOUNTS) return false;
		ACCOUNTS.add(new Account(name, 0));
		ConfigManager.saveLater();
		return true;
	}

	/** Убрать ник из списка; если с ним сейчас играем — вернуть аккаунт лаунчера. */
	public static void forget(String name) {
		boolean removed = ACCOUNTS.removeIf(a -> a.name.equals(name));
		if (removed && name.equals(saved)) reset();
		if (removed) ConfigManager.saveLater();
	}

	/** Зашёл в мир/на сервер — запоминаем, когда играл с текущим ником. */
	public static void touch() {
		long now = System.currentTimeMillis();
		if (!isChanged()) {
			originalLastUsed = now;
		} else {
			Account a = find(current());
			if (a == null) {
				remember(current());
				a = find(current());
			}
			if (a != null) a.lastUsed = now;
		}
		ConfigManager.saveLater();
	}

	public static long originalLastUsed() {
		return originalLastUsed;
	}

	public static JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("launcherLast", originalLastUsed);
		JsonArray list = new JsonArray();
		for (Account a : ACCOUNTS) {
			JsonObject e = new JsonObject();
			e.addProperty("name", a.name);
			e.addProperty("last", a.lastUsed);
			list.add(e);
		}
		o.add("list", list);
		return o;
	}

	public static void fromJson(JsonObject o) {
		if (o == null) return;
		ACCOUNTS.clear();
		if (o.has("launcherLast")) originalLastUsed = o.get("launcherLast").getAsLong();
		if (o.has("list") && o.get("list").isJsonArray()) {
			for (JsonElement el : o.getAsJsonArray("list")) {
				if (!el.isJsonObject()) continue;
				JsonObject e = el.getAsJsonObject();
				String name = e.has("name") ? e.get("name").getAsString() : "";
				if (!valid(name) || find(name) != null || ACCOUNTS.size() >= MAX_ACCOUNTS) continue;
				ACCOUNTS.add(new Account(name, e.has("last") ? e.get("last").getAsLong() : 0));
			}
		}
		if (valid(saved)) remember(saved);
	}

	// ------------------------------------------------------------------ случайный ник

	private static final String[] FIRST = {"Shadow", "Frost", "Silent", "Night", "Dark", "Swift", "Lucky", "Crazy", "Neon",
			"Toxic", "Ghost", "Iron", "Wild", "Lone", "Storm", "Blaze", "Cyber", "Mystic", "Rapid", "Savage", "Hidden", "Frozen",
			"Golden", "Crimson", "Lazy", "Brave", "Sly", "Grim", "Nova", "Pixel"};
	private static final String[] SECOND = {"Fox", "Wolf", "Hawk", "Raven", "Tiger", "Viper", "Blade", "Hunter", "Rider",
			"Knight", "Cat", "Bear", "Owl", "Shark", "Dragon", "Panda", "Lynx", "Cobra", "Ninja", "Pirate", "Golem", "Wizard",
			"Falcon", "Spark", "Arrow", "Reaper", "Bandit", "Comet", "Rogue", "Phoenix"};

	/** Ник вида Shadow_Fox42 / FrostWolf / NeonRaven_7: латиница, 3–16 символов. */
	public static String randomNick() {
		ThreadLocalRandom r = ThreadLocalRandom.current();
		for (int attempt = 0; attempt < 50; attempt++) {
			String a = FIRST[r.nextInt(FIRST.length)], b = SECOND[r.nextInt(SECOND.length)];
			String sep = r.nextInt(3) == 0 ? "_" : "";
			String num = switch (r.nextInt(4)) {
				case 0 -> "";
				case 1 -> String.valueOf(r.nextInt(10));
				default -> String.valueOf(10 + r.nextInt(90));
			};
			String nick = a + sep + b + num;
			if (r.nextInt(5) == 0) nick = nick.toLowerCase(Locale.ROOT);
			if (valid(nick) && find(nick) == null) return nick;
		}
		return "Player" + (1000 + r.nextInt(9000));
	}
}
