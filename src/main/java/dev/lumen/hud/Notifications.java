package dev.lumen.hud;

import dev.lumen.module.ModuleManager;
import dev.lumen.module.hud.NotificationsModule;
import dev.lumen.render.ui.Anim;
import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/** Всплывашки справа снизу: «HitRings — включён» и т.п. */
public final class Notifications {
	private static final List<Entry> ENTRIES = new ArrayList<>();
	private static final long SLIDE_MS = 320;
	private static final float H = 26;
	private static final float GAP = 4;
	private static final float MARGIN = 6;
	private static long lastFrame = System.nanoTime();

	private Notifications() {
	}

	private static final class Entry {
		final String title, text;
		final boolean positive;
		final long start, duration;
		/** Текущий сдвиг вверх от нижнего края — плавно догоняет место в стопке. */
		float offset = -1;

		Entry(String title, String text, boolean positive, long start, long duration) {
			this.title = title;
			this.text = text;
			this.positive = positive;
			this.start = start;
			this.duration = duration;
		}
	}

	public static void push(String title, String text, boolean positive) {
		NotificationsModule module;
		try {
			module = ModuleManager.get(NotificationsModule.class);
		} catch (IllegalStateException e) {
			return; // ещё не всё зарегистрировано (загрузка конфига)
		}
		if (!module.isEnabled()) return;
		long duration = (long) (module.duration.get() * 1000);
		// тот же модуль дёрнули ещё раз — заменяем старую карточку, а не плодим стопку
		ENTRIES.removeIf(e -> e.title.equals(title));
		ENTRIES.add(new Entry(title, text, positive, System.currentTimeMillis(), duration));
		while (ENTRIES.size() > 6) ENTRIES.remove(0);
	}

	/**
	 * Нижняя граница стопки: над элементами HUD, что стоят в правом нижнем углу
	 * (клавиши, броня), чтобы всплывашки их не закрывали.
	 */
	private static float baseline(int sw, int sh) {
		float base = sh - MARGIN;
		for (HudElement el : HudManager.all()) {
			if (!el.isActive() || !el.hasPosition()) continue;
			boolean rightColumn = el.getX() + el.getWidth() > sw - 150;
			boolean bottomZone = el.getY() + el.getHeight() > sh * 0.6f;
			if (rightColumn && bottomZone) base = Math.min(base, el.getY() - GAP);
		}
		// если угол занят чем-то высоким — не задираем стопку под потолок
		return base < sh * 0.4f ? sh - MARGIN : base;
	}

	public static void render(GuiGraphics g) {
		long nowNs = System.nanoTime();
		float dt = Math.min(0.1f, (nowNs - lastFrame) / 1e9f);
		lastFrame = nowNs;
		if (ENTRIES.isEmpty()) return;

		long now = System.currentTimeMillis();
		ENTRIES.removeIf(e -> now - e.start > e.duration + SLIDE_MS);
		int sw = g.guiWidth(), sh = g.guiHeight();

		float base = baseline(sw, sh);
		float stack = 0; // сколько места уже заняли карточки ниже
		for (int i = ENTRIES.size() - 1; i >= 0; i--) {
			Entry e = ENTRIES.get(i);
			long age = now - e.start;
			float in = Anim.easeOutCubic(Math.min(1f, age / (float) SLIDE_MS));
			float out = age > e.duration ? Anim.easeOutCubic(Math.min(1f, (age - e.duration) / (float) SLIDE_MS)) : 0f;
			float k = in * (1f - out);

			if (e.offset < 0) e.offset = stack;
			e.offset = Anim.approach(e.offset, stack, dt, 14f);
			stack += (H + GAP) * (1f - out);

			float titleW = SdfFont.BOLD.width(e.title, 7.5f);
			float textW = SdfFont.MEDIUM.width(e.text, 6.5f);
			float w = Math.max(118, 30 + Math.max(titleW, textW) + 12);
			float x = sw - MARGIN - w + (1f - k) * (w + MARGIN + 8);
			float y = base - H - e.offset;
			int accent = e.positive ? Theme.first() : Theme.NEGATIVE;
			int accent2 = e.positive ? Theme.second() : 0xFFFF8E6B;

			Ui.setAlpha(k);
			HudStyle.card(g, x, y, w, H);
			// кружок с иконкой состояния
			float cx = x + 14, cy = y + H / 2;
			Ui.circle(g, cx, cy, 8, ColorUtil.withAlpha(accent, 0x2A));
			Ui.icon(g, e.positive ? Icons.CHECK : Icons.TIMES, cx, cy, 7, accent);

			Ui.text(g, SdfFont.BOLD, e.title, x + 28, y + 5, 7.5f, Theme.TEXT);
			Ui.text(g, SdfFont.MEDIUM, e.text, x + 28, y + 14, 6.5f, e.positive ? Theme.TEXT_2 : ColorUtil.lerp(Theme.TEXT_2, Theme.NEGATIVE, 0.6f));

			// оставшееся время — тонкая градиентная полоска по низу карточки
			float left = 1f - Math.min(1f, age / (float) e.duration);
			float bw = (w - 12) * left;
			if (bw > 1) Ui.gradientH(g, x + 6, y + H - 2.5f, bw, 1.5f, 0.75f, accent, accent2);
			Ui.setAlpha(1f);
		}
	}
}
