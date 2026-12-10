package dev.lumen.render.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.Reader;
import java.util.Map;

/**
 * Шрифт из SDF-атласа (генерируется tools/gen_font_atlas.py).
 * Все размеры — в GUI-пикселях; size — кегль (em).
 */
public final class SdfFont {
	public static final SdfFont MEDIUM = new SdfFont("inter_medium");
	public static final SdfFont BOLD = new SdfFont("inter_bold");
	public static final SdfFont ICONS = new SdfFont("icons");

	record Glyph(float u0, float v0, float u1, float v1, float w, float h, float xo, float yo, float advance) {
		boolean visible() {
			return w > 0 && h > 0;
		}
	}

	private final Identifier texture;
	private final Identifier meta;
	private final Int2ObjectOpenHashMap<Glyph> glyphs = new Int2ObjectOpenHashMap<>();
	private final Long2FloatOpenHashMap kerning = new Long2FloatOpenHashMap();
	private boolean loaded;
	/** Кегль атласа в пикселях: метрики глифов даны в этих единицах. */
	private float atlasSize = 40;
	private float capHeight = 29;
	private Glyph fallback;

	private SdfFont(String name) {
		this.texture = Identifier.fromNamespaceAndPath("lumen", "textures/sdf/" + name + ".png");
		this.meta = Identifier.fromNamespaceAndPath("lumen", "sdf/" + name + ".json");
	}

	private void ensureLoaded() {
		if (loaded) return;
		loaded = true;
		try {
			Resource res = Minecraft.getInstance().getResourceManager().getResource(meta).orElseThrow();
			JsonObject json;
			try (Reader r = res.openAsReader()) {
				json = JsonParser.parseReader(r).getAsJsonObject();
			}
			atlasSize = json.get("size").getAsFloat();
			capHeight = json.get("capHeight").getAsFloat();
			float aw = json.get("width").getAsFloat(), ah = json.get("height").getAsFloat();
			for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("glyphs").entrySet()) {
				JsonArray a = e.getValue().getAsJsonArray();
				float x = a.get(0).getAsFloat(), y = a.get(1).getAsFloat();
				float w = a.get(2).getAsFloat(), h = a.get(3).getAsFloat();
				glyphs.put(Integer.parseInt(e.getKey()), new Glyph(
						x / aw, y / ah, (x + w) / aw, (y + h) / ah,
						w, h, a.get(4).getAsFloat(), a.get(5).getAsFloat(), a.get(6).getAsFloat()));
			}
			for (JsonElement k : json.getAsJsonArray("kerning")) {
				JsonArray a = k.getAsJsonArray();
				kerning.put(pair(a.get(0).getAsInt(), a.get(1).getAsInt()), a.get(2).getAsFloat());
			}
		} catch (Exception e) {
			throw new IllegalStateException("Не удалось загрузить SDF-шрифт " + meta, e);
		}
		fallback = glyphs.getOrDefault('?', glyphs.isEmpty() ? null : glyphs.values().iterator().next());
	}

	private static long pair(int a, int b) {
		return ((long) a << 32) | (b & 0xFFFFFFFFL);
	}

	Glyph glyph(int codepoint) {
		ensureLoaded();
		Glyph g = glyphs.get(codepoint);
		return g != null ? g : fallback;
	}

	float kern(int a, int b) {
		return kerning.isEmpty() ? 0 : kerning.get(pair(a, b));
	}

	float atlasSize() {
		ensureLoaded();
		return atlasSize;
	}

	/**
	 * Базовая линия для текста, вписанного в строку высотой size начиная с y:
	 * заглавные буквы встают ровно по центру строки.
	 */
	public float baseline(float y, float size) {
		ensureLoaded();
		return y + size * (0.5f + capHeight / atlasSize / 2f);
	}

	/** Ширина строки интерфейса (переводится на язык меню, как и при отрисовке). */
	public float width(String text, float size) {
		return rawWidth(dev.lumen.i18n.Lang.tr(text), size);
	}

	/** Ширина уже готового (переведённого) текста. */
	public float rawWidth(String text, float size) {
		ensureLoaded();
		float scale = size / atlasSize;
		float w = 0;
		int prev = -1;
		for (int i = 0; i < text.length(); ) {
			int cp = text.codePointAt(i);
			i += Character.charCount(cp);
			if (prev >= 0) w += kern(prev, cp) * scale;
			w += glyph(cp).advance() * scale;
			prev = cp;
		}
		return w;
	}

	/** Перенос по словам в строки не шире maxWidth (слово длиннее строки остаётся целым). */
	public java.util.List<String> wrap(String text, float size, float maxWidth) {
		text = dev.lumen.i18n.Lang.tr(text); // переносим уже переведённый текст
		java.util.List<String> out = new java.util.ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (word.isEmpty()) continue;
			String tryLine = line.isEmpty() ? word : line + " " + word;
			if (!line.isEmpty() && rawWidth(tryLine, size) > maxWidth) {
				out.add(line.toString());
				line = new StringBuilder(word);
			} else {
				line = new StringBuilder(tryLine);
			}
		}
		if (!line.isEmpty()) out.add(line.toString());
		return out;
	}

	/** Обрезает текст до ширины, добавляя «…». */
	public String ellipsize(String text, float size, float maxWidth) {
		return ellipsizeRaw(dev.lumen.i18n.Lang.tr(text), size, maxWidth);
	}

	/** Как {@link #ellipsize}, но без перевода — для текста игрока. */
	public String ellipsizeRaw(String text, float size, float maxWidth) {
		if (rawWidth(text, size) <= maxWidth) return text;
		float dots = rawWidth("…", size);
		int end = text.length();
		while (end > 0 && rawWidth(text.substring(0, end), size) + dots > maxWidth) end--;
		return text.substring(0, end).stripTrailing() + "…";
	}

	TextureSetup textureSetup() {
		AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(texture);
		return TextureSetup.singleTexture(tex.getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
	}
}
