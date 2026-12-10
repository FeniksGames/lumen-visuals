package dev.lumen.module;

import dev.lumen.setting.Setting;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Базовый модуль. Модуль сам ничего не рисует, пока его не позовут:
 * тики и рендер мира раздаёт {@link ModuleManager}, HUD — {@link dev.lumen.hud.HudManager}.
 */
public abstract class Module implements dev.lumen.setting.Bindable {
	/**
	 * Minecraft. На Fabric он уже есть, когда грузятся модули; на NeoForge/Forge моды создаются раньше —
	 * тогда тут null до конца конструктора Minecraft, где его выставляет MinecraftMixin ({@link #bindMinecraft}).
	 */
	protected static Minecraft mc = Minecraft.getInstance();

	public static void bindMinecraft(Minecraft instance) {
		mc = instance;
	}

	private final String name;
	private final String description;
	/** Подробное описание для подсказки в меню; null — берём краткое. */
	private String about;
	private final Category category;
	private final List<Setting<?>> settings = new ArrayList<>();
	private boolean enabled;
	/** GLFW-код клавиши для быстрого включения, -1 — без бинда. */
	private int key = -1;

	protected Module(String name, String description, Category category) {
		this.name = name;
		this.description = description;
		this.category = category;
	}

	protected <S extends Setting<?>> S add(S setting) {
		settings.add(setting);
		return setting;
	}

	public void toggle() {
		setEnabled(!enabled);
	}

	public void setEnabled(boolean enabled) {
		if (this.enabled == enabled) return;
		this.enabled = enabled;
		if (enabled) onEnable();
		else onDisable();
		ModuleManager.onToggled(this);
	}

	/** Включить без уведомлений (загрузка конфига). */
	public void setEnabledSilently(boolean enabled) {
		if (this.enabled == enabled) return;
		this.enabled = enabled;
		if (enabled) onEnable();
		else onDisable();
	}

	public boolean isEnabled() {
		return enabled;
	}

	protected void onEnable() {
	}

	protected void onDisable() {
	}

	/** Конец клиентского тика (20 раз в секунду), только когда есть мир и игрок. */
	public void onTick() {
	}

	/** Нажатие клавиши в игре (без открытого экрана). Только для включённых модулей. */
	public void onKeyPress(int key) {
	}

	/** Рендер в мире. Вызывается только для включённых модулей. */
	public void onWorldRender(dev.lumen.render.WorldRenderer3D r) {
	}

	@Override
	public String getName() {
		return name;
	}

	public String getDescription() {
		return description;
	}

	/** Что делает модуль — подробно, для подсказки при наведении в меню. */
	protected final void about(String text) {
		this.about = text;
	}

	public String getAbout() {
		return about != null ? about : description;
	}

	public Category getCategory() {
		return category;
	}

	public List<Setting<?>> getSettings() {
		return Collections.unmodifiableList(settings);
	}

	@Override
	public int getKey() {
		return key;
	}

	@Override
	public void setKey(int key) {
		this.key = key;
	}

	/** Можно ли выключить модуль (ClickGUI выключать бессмысленно). */
	public boolean isToggleable() {
		return true;
	}

	/** Показывать ли в списке модулей на экране. */
	public boolean isShownInModuleList() {
		return true;
	}
}
