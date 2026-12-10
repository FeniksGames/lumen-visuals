package dev.lumen.gui;

import dev.lumen.render.ui.Anim;
import dev.lumen.render.ui.Ui;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Общее для отрисовки меню: зоны кликов (собираются заново каждый кадр),
 * анимации по ключу, наведение с учётом обрезки. Координаты — в системе окна.
 */
final class GuiKit {
	@FunctionalInterface
	interface Click {
		void on(int button, float x, float y);
	}

	@FunctionalInterface
	interface Drag {
		void on(float x, float y);
	}

	record Hit(float x, float y, float w, float h, float[] clip, Click click, Drag drag) {
		boolean contains(float mx, float my) {
			return mx >= x && mx < x + w && my >= y && my < y + h
					&& mx >= clip[0] && mx < clip[2] && my >= clip[1] && my < clip[3];
		}
	}

	/** Зона подсказки: при наведении меню покажет title + body. */
	record Tip(float x, float y, float w, float h, float[] clip, String title, String body) {
		boolean contains(float mx, float my) {
			return mx >= x && mx < x + w && my >= y && my < y + h
					&& mx >= clip[0] && mx < clip[2] && my >= clip[1] && my < clip[3];
		}
	}

	/** Ключ анимации: вид + объект (модуль, настройка…). */
	record Key(String kind, Object target) {
	}

	private static final float[] NO_CLIP = {-1e9f, -1e9f, 1e9f, 1e9f};

	final List<Hit> hits = new ArrayList<>();
	final List<Tip> tips = new ArrayList<>();
	/** Поля ввода текущего кадра по порядку — для Tab. */
	final List<TextInput> fields = new ArrayList<>();
	private final Map<Object, Anim> anims = new HashMap<>();
	private final Deque<float[]> clips = new ArrayDeque<>();
	/** Мышь в координатах окна. */
	float mx, my;
	/** false — окно анимируется/скрыто, наведение не подсвечиваем. */
	boolean interactive = true;

	void beginFrame(float mx, float my, boolean interactive) {
		this.mx = mx;
		this.my = my;
		this.interactive = interactive;
		hits.clear();
		tips.clear();
		fields.clear();
		clips.clear();
	}

	float anim(Object key, float target, float speed) {
		return anims.computeIfAbsent(key, k -> new Anim(target)).update(target, speed);
	}

	/** Текущее значение без обновления (для предварительного расчёта высот). */
	float peek(Object key, float fallback) {
		Anim a = anims.get(key);
		return a != null ? a.get() : fallback;
	}

	private float[] clip() {
		return clips.isEmpty() ? NO_CLIP : clips.peek();
	}

	void pushClip(GuiGraphics g, float x, float y, float w, float h) {
		float[] c = clip();
		clips.push(new float[]{Math.max(c[0], x), Math.max(c[1], y), Math.min(c[2], x + w), Math.min(c[3], y + h)});
		Ui.pushClip(g, x, y, w, h);
	}

	void popClip(GuiGraphics g) {
		clips.pop();
		Ui.popClip(g);
	}

	boolean hover(float x, float y, float w, float h) {
		if (!interactive) return false;
		float[] c = clip();
		return mx >= x && mx < x + w && my >= y && my < y + h
				&& mx >= c[0] && mx < c[2] && my >= c[1] && my < c[3];
	}

	void hit(float x, float y, float w, float h, Click click) {
		hits.add(new Hit(x, y, w, h, clip(), click, null));
	}

	void hit(float x, float y, float w, float h, Click click, Drag drag) {
		hits.add(new Hit(x, y, w, h, clip(), click, drag));
	}

	void tip(float x, float y, float w, float h, String title, String body) {
		if (body != null && !body.isBlank()) tips.add(new Tip(x, y, w, h, clip(), title, body));
	}

	/** Подсказка под курсором (последняя добавленная — самая «верхняя»). */
	Tip hoveredTip() {
		if (!interactive) return null;
		for (int i = tips.size() - 1; i >= 0; i--) {
			if (tips.get(i).contains(mx, my)) return tips.get(i);
		}
		return null;
	}

	/** Верхняя (добавленная последней) зона под курсором. */
	Hit find(float x, float y) {
		for (int i = hits.size() - 1; i >= 0; i--) {
			if (hits.get(i).contains(x, y)) return hits.get(i);
		}
		return null;
	}
}
