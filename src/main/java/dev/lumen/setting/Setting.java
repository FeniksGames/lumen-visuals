package dev.lumen.setting;

import com.google.gson.JsonElement;

import java.util.function.BooleanSupplier;

/** Базовая настройка модуля. */
public abstract class Setting<T> {
	private final String name;
	protected T value;
	private final T defaultValue;
	private BooleanSupplier visibility = () -> true;
	private Runnable onChange;
	/** Подсказка в меню при наведении. */
	private String description;

	protected Setting(String name, T defaultValue) {
		this.name = name;
		this.value = defaultValue;
		this.defaultValue = defaultValue;
	}

	public String getName() {
		return name;
	}

	public T get() {
		return value;
	}

	public void set(T value) {
		boolean changed = !java.util.Objects.equals(this.value, value);
		this.value = value;
		if (changed && onChange != null) onChange.run();
	}

	/** Вызывается при изменении из меню (не при загрузке конфига). */
	@SuppressWarnings("unchecked")
	public <S extends Setting<T>> S onChange(Runnable listener) {
		this.onChange = listener;
		return (S) this;
	}

	protected void fireChange() {
		if (onChange != null) onChange.run();
	}

	public void reset() {
		this.value = defaultValue;
	}

	/** Показывать настройку в меню только при условии (например, для конкретного режима). */
	@SuppressWarnings("unchecked")
	public <S extends Setting<T>> S visibleWhen(BooleanSupplier condition) {
		this.visibility = condition;
		return (S) this;
	}

	/** Текст подсказки при наведении в меню. */
	@SuppressWarnings("unchecked")
	public <S extends Setting<T>> S describe(String text) {
		this.description = text;
		return (S) this;
	}

	public String getDescription() {
		return description;
	}

	public boolean isVisible() {
		return visibility.getAsBoolean();
	}

	public abstract JsonElement toJson();

	public abstract void fromJson(JsonElement json);
}
