package dev.lumen.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.List;

public class ModeSetting extends Setting<String> {
	private final List<String> modes;

	public ModeSetting(String name, String defaultValue, String... modes) {
		super(name, defaultValue);
		this.modes = List.of(modes);
		if (!this.modes.contains(defaultValue)) {
			throw new IllegalArgumentException("Режим по умолчанию '" + defaultValue + "' не входит в список для " + name);
		}
	}

	public List<String> getModes() {
		return modes;
	}

	public boolean is(String mode) {
		return value.equals(mode);
	}

	public void cycle(boolean forward) {
		int i = modes.indexOf(value);
		int n = modes.size();
		set(modes.get(((forward ? i + 1 : i - 1) % n + n) % n));
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(value);
	}

	@Override
	public void fromJson(JsonElement json) {
		if (json.isJsonPrimitive() && modes.contains(json.getAsString())) {
			value = json.getAsString();
		}
	}
}
