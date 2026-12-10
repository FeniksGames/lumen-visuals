package dev.lumen.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** Цвет в формате 0xAARRGGBB. В меню редактируется через HSB. */
public class ColorSetting extends Setting<Integer> {
	public ColorSetting(String name, int argb) {
		super(name, argb);
	}

	public int getArgb() {
		return value;
	}

	public float[] getHsb() {
		int r = (value >> 16) & 0xFF, g = (value >> 8) & 0xFF, b = value & 0xFF;
		return java.awt.Color.RGBtoHSB(r, g, b, null);
	}

	public void setHsb(float h, float s, float b) {
		int rgb = java.awt.Color.HSBtoRGB(h, s, b) & 0xFFFFFF;
		set((value & 0xFF000000) | rgb);
	}

	public int getAlpha() {
		return (value >>> 24) & 0xFF;
	}

	public void setAlpha(int alpha) {
		value = (Math.max(0, Math.min(255, alpha)) << 24) | (value & 0xFFFFFF);
	}

	@Override
	public JsonElement toJson() {
		return new JsonPrimitive(String.format("#%08X", value));
	}

	@Override
	public void fromJson(JsonElement json) {
		if (!json.isJsonPrimitive()) return;
		String s = json.getAsString();
		if (s.startsWith("#")) s = s.substring(1);
		try {
			value = (int) Long.parseLong(s, 16);
		} catch (NumberFormatException ignored) {
		}
	}
}
