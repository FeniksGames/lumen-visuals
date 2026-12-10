package dev.lumen.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.lumen.LumenClient;
import dev.lumen.hud.HudElement;
import dev.lumen.hud.HudManager;
import dev.lumen.module.Module;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.client.ClickGuiModule;
import dev.lumen.setting.Setting;
import dev.lumen.setting.WaypointsSetting;
import dev.lumen.util.NickManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Конфиг в config/lumen-visuals.json. Сохраняем не на каждый клик,
 * а с задержкой в пару секунд после последнего изменения.
 */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int SAVE_DELAY_TICKS = 40;
	private static int saveCountdown = -1;

	private ConfigManager() {
	}

	private static Path file() {
		return dev.lumen.platform.Platform.configDir().resolve("lumen-visuals.json");
	}

	public static void saveLater() {
		saveCountdown = SAVE_DELAY_TICKS;
	}

	/** Зовётся каждый клиентский тик (в том числе в меню). */
	public static void tick() {
		if (saveCountdown < 0) return;
		if (--saveCountdown == 0) {
			save();
			saveCountdown = -1;
		}
	}

	/**
	 * Снимок настроек: модули и HUD. personal — ещё ник и метки (Waypoints): в конфиги-профили
	 * и в обмен с другом их не кладём — это координаты твоих баз и твой аккаунт.
	 */
	public static JsonObject snapshot(boolean personal) {
		JsonObject root = new JsonObject();
		JsonObject modules = new JsonObject();
		for (Module m : ModuleManager.all()) {
			JsonObject o = new JsonObject();
			o.addProperty("enabled", m.isEnabled());
			o.addProperty("key", m.getKey());
			JsonObject settings = new JsonObject();
			for (Setting<?> s : m.getSettings()) {
				if (!personal && s instanceof WaypointsSetting) continue;
				settings.add(s.getName(), s.toJson());
			}
			o.add("settings", settings);
			modules.add(m.getName(), o);
		}
		root.add("modules", modules);

		JsonObject hud = new JsonObject();
		for (HudElement e : HudManager.all()) {
			if (!e.isCustom()) continue; // не двигали — пусть и дальше стоит по умолчанию
			JsonObject o = new JsonObject();
			o.addProperty("x", e.getX());
			o.addProperty("y", e.getY());
			// размер экрана, к которому относится позиция: при другом окне/масштабе
			// элемент сдвинется вместе со своим краем экрана
			if (e.getRefWidth() > 0) {
				o.addProperty("sw", e.getRefWidth());
				o.addProperty("sh", e.getRefHeight());
			}
			hud.add(e.getId(), o);
		}
		root.add("hud", hud);
		if (personal) {
			root.addProperty("nick", NickManager.saved());
			root.add("accounts", NickManager.toJson()); // сохранённые ники — личное, в профили не идут
		}
		return root;
	}

	public static void save() {
		JsonObject root = snapshot(true);
		root.add("profiles", ConfigProfiles.toJson());

		Path target = file();
		Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
		try {
			Files.createDirectories(target.getParent());
			Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			LumenClient.LOGGER.error("Не удалось сохранить конфиг", e);
		}
	}

	public static void load() {
		Path f = file();
		if (!Files.exists(f)) return;
		JsonObject root;
		try {
			root = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (Exception e) {
			LumenClient.LOGGER.error("Конфиг битый, использую настройки по умолчанию", e);
			return;
		}

		JsonObject modules = obj(root, "modules");
		if (modules != null) migrateSwingAnimation(modules);
		if (modules != null) {
			for (Module m : ModuleManager.all()) {
				JsonObject o = obj(modules, m.getName());
				if (o == null) continue;
				JsonObject settings = obj(o, "settings");
				if (settings != null) {
					for (Setting<?> s : m.getSettings()) {
						JsonElement v = settings.get(s.getName());
						if (v != null) s.fromJson(v);
					}
				}
				if (o.has("key")) m.setKey(o.get("key").getAsInt());
				if (o.has("enabled") && m.isToggleable()) m.setEnabledSilently(o.get("enabled").getAsBoolean());
			}
		}

		if (root.has("nick") && root.get("nick").isJsonPrimitive()) NickManager.load(root.get("nick").getAsString());
		if (root.has("accounts")) NickManager.fromJson(obj(root, "accounts"));

		applyHud(obj(root, "hud"));
		ConfigProfiles.fromJson(obj(root, "profiles"));
	}

	private static void applyHud(JsonObject hud) {
		if (hud == null) return;
		for (HudElement e : HudManager.all()) {
			JsonObject o = obj(hud, e.getId());
			// без sw/sh — конфиг старого HUD: позиции подбирались под старые размеры
			// элементов и с новыми карточками налезают друг на друга. Такие сбрасываем.
			if (o == null || !o.has("x") || !o.has("y") || !o.has("sw") || !o.has("sh")) continue;
			e.setPosition(o.get("x").getAsFloat(), o.get("y").getAsFloat());
			e.setReference(o.get("sw").getAsInt(), o.get("sh").getAsInt());
		}
	}

	/**
	 * Конфиг-профиль в работающую игру: всё к умолчаниям, затем значения профиля — так профиль
	 * воспроизводится точно, а не поверх текущих правок. Модули включаются и выключаются как
	 * при клике (их onEnable/onDisable отрабатывают), но без всплывашек. Ник и метки не трогаем.
	 */
	public static void applyProfile(JsonObject root) {
		JsonObject modules = obj(root, "modules");
		if (modules != null) migrateSwingAnimation(modules);
		for (Module m : ModuleManager.all()) {
			JsonObject o = modules == null ? null : obj(modules, m.getName());
			JsonObject settings = o == null ? null : obj(o, "settings");
			for (Setting<?> s : m.getSettings()) {
				if (s instanceof WaypointsSetting) continue;
				s.reset();
				JsonElement v = settings == null ? null : settings.get(s.getName());
				if (v != null) s.fromJson(v);
			}
			if (o == null) continue;
			if (o.has("key")) m.setKey(o.get("key").getAsInt());
			if (o.has("enabled") && m.isToggleable()) m.setEnabledSilently(o.get("enabled").getAsBoolean());
		}
		ModuleManager.get(ClickGuiModule.class).syncPreset();
		for (HudElement e : HudManager.all()) e.resetPosition();
		applyHud(obj(root, "hud"));
		saveLater();
	}

	/**
	 * SwingAnimation был отдельным модулем, теперь его настройки — часть ViewModel.
	 * Переносим один раз: выбранная анимация, скорость, «не опускать». Был включён —
	 * включаем ViewModel (без смещений он руку не двигает).
	 */
	private static void migrateSwingAnimation(JsonObject modules) {
		JsonObject swing = obj(modules, "SwingAnimation");
		if (swing == null) return;
		modules.remove("SwingAnimation");
		JsonObject vm = obj(modules, "ViewModel");
		if (vm == null) {
			vm = new JsonObject();
			modules.add("ViewModel", vm);
		}
		JsonObject vs = obj(vm, "settings");
		if (vs == null) {
			vs = new JsonObject();
			vm.add("settings", vs);
		}
		if (vs.has("Анимация удара")) return;
		JsonObject ss = obj(swing, "settings");
		boolean on = swing.has("enabled") && swing.get("enabled").getAsBoolean();
		if (on && ss != null) {
			if (ss.has("Анимация")) vs.add("Анимация удара", ss.get("Анимация"));
			if (ss.has("Скорость замаха")) vs.add("Скорость замаха", ss.get("Скорость замаха"));
			if (ss.has("Не опускать после удара")) vs.add("Не опускать после удара", ss.get("Не опускать после удара"));
			vm.addProperty("enabled", true);
		} else {
			vs.addProperty("Анимация удара", "Ванилла");
			vs.addProperty("Не опускать после удара", false);
		}
		LumenClient.LOGGER.info("SwingAnimation перенесён в ViewModel");
	}

	static JsonObject obj(JsonObject parent, String key) {
		JsonElement e = parent.get(key);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
	}
}
