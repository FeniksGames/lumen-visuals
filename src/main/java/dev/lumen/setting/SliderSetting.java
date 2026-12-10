package dev.lumen.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class SliderSetting extends Setting<Double> {
	private final double min;
	private final double max;
	private final double step;

	public SliderSetting(String name, double defaultValue, double min, double max, double step) {
		super(name, defaultValue);
		this.min = min;
		this.max = max;
		this.step = step;
	}

	public double getMin() {
		return min;
	}

	public double getMax() {
		return max;
	}

	public double getStep() {
		return step;
	}

	public float getFloat() {
		return value.floatValue();
	}

	public int getInt() {
		return (int) Math.round(value);
	}

	@Override
	public void set(Double v) {
		assign(v, true);
	}

	private void assign(double v, boolean notify) {
		double clamped = Math.max(min, Math.min(max, v));
		if (step > 0) {
			clamped = Math.round((clamped - min) / step) * step + min;
			clamped = Math.max(min, Math.min(max, clamped));
		}
		// убираем хвосты вида 0.30000000000000004
		double rounded = Math.round(clamped * 1000.0) / 1000.0;
		boolean changed = this.value == null || this.value != rounded;
		this.value = rounded;
		if (changed && notify) fireChange();
	}

	/** Значение 0..1 для отрисовки ползунка. */
	public double getPercent() {
		return (value - min) / (max - min);
	}

	public void setPercent(double percent) {
		set(min + (max - min) * Math.max(0, Math.min(1, percent)));
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) {
			assign(json.getAsDouble(), false); // загрузка конфига — без слушателей
		}
	}
}
