package dev.lumen.gui;

import dev.lumen.config.ConfigManager;
import dev.lumen.module.Module;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.client.ClickGuiModule;
import dev.lumen.module.util.WaypointsModule;
import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.setting.Bindable;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.ColorSetting;
import dev.lumen.setting.CommandBindsSetting;
import dev.lumen.setting.ModeSetting;
import dev.lumen.setting.Setting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.setting.WaypointsSetting;
import dev.lumen.setting.WaypointsSetting.Waypoint;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Карточка модуля: заголовок (имя, описание, переключатель) и раскрывающиеся настройки.
 * Высоты считаются той же логикой, что и рисование, — раскладка в две колонки
 * знает высоту карточки до отрисовки.
 */
final class ModuleCard {
	static final float HEADER = 34;
	static final float RADIUS = 9;
	private static final float PAD = 10;
	private static final float ROW = 16;
	private static final float SLIDER = 24;
	private static final float PICKER_SV = 54;
	private static final float PICKER_HUE = 7;
	private static final float PICKER_H = PICKER_SV + 6 + PICKER_HUE + 6;
	private static final float CHIP_H = 13;
	private static final float CHIP_GAP = 4;
	private static final float LABEL = 7f;
	/** Поля ввода и кнопки в редакторах списков. */
	private static final float FIELD_H = 13;
	private static final float LIST_LABEL = 13;
	/** Метка: две строки полей + отступ с разделителем. */
	private static final float WP_H = FIELD_H * 2 + 3 + 8;
	/** Сетка тем: плитки-градиенты. */
	private static final float SWATCH_MIN = 15, SWATCH_GAP = 4;
	private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:\\.\\d+)?");

	private final GuiKit kit;
	private final ClickGuiScreen screen;

	ModuleCard(GuiKit kit, ClickGuiScreen screen) {
		this.kit = kit;
		this.screen = screen;
	}

	// ------------------------------------------------------------------ высоты

	float height(Module m, float width) {
		float expand = kit.peek(new GuiKit.Key("expand", m), 0);
		return HEADER + expand * settingsHeight(m, width);
	}

	float settingsHeight(Module m, float width) {
		float iw = width - PAD * 2;
		float h = 6;
		for (Setting<?> s : m.getSettings()) {
			if (s.isVisible()) h += rowHeight(s, iw);
		}
		if (m.isToggleable()) h += ROW; // бинд
		return h + 6;
	}

	private float rowHeight(Setting<?> s, float iw) {
		if (s instanceof SliderSetting) return SLIDER;
		if (s instanceof ModeSetting md && isPalette(md)) return 13 + paletteRows(md, iw) * (paletteCell(iw) + SWATCH_GAP) + 1;
		if (s instanceof ModeSetting md) return 13 + chipRows(md, iw) * (CHIP_H + CHIP_GAP) + 1;
		if (s instanceof ColorSetting cs) return ROW + kit.peek(new GuiKit.Key("picker", cs), 0) * PICKER_H;
		if (s instanceof CommandBindsSetting cb) return LIST_LABEL + cb.list().size() * (FIELD_H + 4) + FIELD_H + 4;
		if (s instanceof WaypointsSetting ws) return LIST_LABEL + WaypointsModule.forThisServer(ws).size() * WP_H + FIELD_H + 4;
		return ROW;
	}

	private static float chipWidth(String mode) {
		return SdfFont.MEDIUM.width(mode, 6.5f) + 12;
	}

	private static int chipRows(ModeSetting md, float iw) {
		float x = 0;
		int rows = 1;
		for (String mode : md.getModes()) {
			float cw = chipWidth(mode);
			if (x > 0 && x + cw > iw) {
				rows++;
				x = 0;
			}
			x += cw + CHIP_GAP;
		}
		return rows;
	}

	// ------------------------------------------------------------------ отрисовка

	void render(GuiGraphics g, Module m, float x, float y, float w) {
		boolean expanded = screen.isExpanded(m);
		float expand = kit.anim(new GuiKit.Key("expand", m), expanded ? 1 : 0, 14);
		float settingsH = settingsHeight(m, w);
		float h = HEADER + expand * settingsH;

		boolean hoverHeader = kit.hover(x, y, w, HEADER);
		float hov = kit.anim(new GuiKit.Key("hover", m), hoverHeader ? 1 : 0, 16);
		float on = kit.anim(new GuiKit.Key("on", m), m.isEnabled() || !m.isToggleable() && expanded ? 1 : 0, 12);
		boolean binding = screen.binding() == m;

		// фон: включённый модуль подсвечен цветом темы
		Ui.rect(g, x, y, w, h, RADIUS, ColorUtil.lerp(Theme.SURFACE, Theme.SURFACE_HOVER, hov));
		if (on > 0.01f) {
			Ui.gradientH(g, x, y, w, h, RADIUS, Theme.first(Math.round(0x24 * on)), Theme.second(Math.round(0x08 * on)));
		}
		Ui.outline(g, x, y, w, h, RADIUS, 1, ColorUtil.lerp(Theme.BORDER, Theme.first(0x50), on));

		// заголовок
		float right = x + w - PAD;
		float controlsW = (m.isToggleable() ? 22 : 0) + (m.getSettings().isEmpty() ? 0 : 14);
		float nameMax = w - PAD * 2 - controlsW - 4;
		String name = SdfFont.BOLD.ellipsize(m.getName(), 8.5f, nameMax);
		float nameW = Ui.textRaw(g, SdfFont.BOLD, name, x + PAD, y + 7.5f, 8.5f, ColorUtil.lerp(Theme.TEXT_2, Theme.TEXT, Math.max(on, hov * 0.6f)));
		// бинд — маленькая плашка рядом с именем
		if (m.getKey() >= 0 || binding) {
			String key = binding ? "…" : ClickGuiScreen.keyName(m.getKey());
			float kw = SdfFont.MEDIUM.width(key, 5.5f) + 7;
			if (nameW + kw + 6 <= nameMax) {
				float kx = x + PAD + nameW + 5;
				int kc = binding ? Theme.first(0x60) : 0x16FFFFFF;
				Ui.rect(g, kx, y + 8, kw, 9, 3, kc);
				Ui.textCentered(g, SdfFont.MEDIUM, key, kx + kw / 2, y + 9.5f, 5.5f, binding ? Theme.TEXT : Theme.TEXT_DIM);
			}
		}
		String desc = SdfFont.MEDIUM.ellipsize(m.getDescription(), 6f, w - PAD * 2 - controlsW - 2);
		Ui.textRaw(g, SdfFont.MEDIUM, desc, x + PAD, y + 20, 6f, Theme.TEXT_DIM);

		kit.tip(x, y, w, HEADER, m.getName(), m.getAbout());
		// клик по заголовку: ЛКМ — вкл/выкл, ПКМ — настройки, СКМ — бинд
		kit.hit(x, y, w, HEADER, (button, mx, my) -> {
			if (button == 0 && m.isToggleable()) m.toggle();
			else if (button == 1 || button == 0) screen.toggleExpanded(m);
			else if (button == 2 && m.isToggleable()) screen.startBinding(m);
		});

		float cx = right;
		if (m.isToggleable()) {
			float sw = 20, sh = 11;
			toggle(g, new GuiKit.Key("switch", m), cx - sw, y + (HEADER - sh) / 2, sw, sh, m.isEnabled());
			kit.hit(cx - sw - 3, y + 6, sw + 6, HEADER - 12, (b, mx, my) -> {
				if (b == 0) m.toggle();
			});
			cx -= sw + 8;
		}
		if (!m.getSettings().isEmpty()) {
			boolean hoverChev = kit.hover(cx - 12, y + 8, 14, HEADER - 16);
			float rot = kit.anim(new GuiKit.Key("chev", m), expanded ? 1 : 0, 14);
			int chevColor = ColorUtil.lerp(Theme.TEXT_DIM, Theme.TEXT, Math.max(rot, hoverChev ? 0.7f : 0));
			// стрелка «вниз» плавно переходит в «вверх»
			g.pose().pushMatrix();
			g.pose().translate(cx - 5, y + HEADER / 2);
			g.pose().rotate((float) Math.PI * rot);
			Ui.icon(g, Icons.CHEVRON_DOWN, 0, 0, 6.5f, chevColor);
			g.pose().popMatrix();
			kit.hit(cx - 12, y + 8, 14, HEADER - 16, (b, mx, my) -> screen.toggleExpanded(m));
		}

		// настройки
		if (expand > 0.01f) {
			kit.pushClip(g, x, y + HEADER, w, h - HEADER);
			Ui.rect(g, x + PAD, y + HEADER, w - PAD * 2, 1, 0, Theme.DIVIDER);
			float ry = y + HEADER + 6;
			float rx = x + PAD, iw = w - PAD * 2;
			for (Setting<?> s : m.getSettings()) {
				if (!s.isVisible()) continue;
				float rh = rowHeight(s, iw);
				// подсказка: у переключателей и ползунков — вся строка, у остальных — только строка с названием
				float tipH = s instanceof BoolSetting || s instanceof SliderSetting ? rh : s instanceof ColorSetting ? ROW : 13;
				kit.tip(rx - 4, ry, iw + 8, Math.min(rh, tipH), s.getName(), s.getDescription());
				if (s instanceof BoolSetting b) boolRow(g, b, rx, ry, iw);
				else if (s instanceof SliderSetting sl) sliderRow(g, sl, rx, ry, iw);
				else if (s instanceof ModeSetting md && isPalette(md)) paletteRow(g, md, rx, ry, iw);
				else if (s instanceof ModeSetting md) modeRow(g, md, rx, ry, iw);
				else if (s instanceof ColorSetting cs) colorRow(g, cs, rx, ry, iw, m);
				else if (s instanceof CommandBindsSetting cb) commandsEditor(g, cb, rx, ry, iw);
				else if (s instanceof WaypointsSetting ws) waypointsEditor(g, ws, rx, ry, iw);
				ry += rh;
			}
			if (m.isToggleable()) {
				kit.tip(rx - 4, ry, iw + 8, ROW, "Бинд", "Клавиша, которая включает и выключает модуль прямо в игре. ЛКМ — назначить, ПКМ — убрать.");
				bindRow(g, m, rx, ry, iw);
			}
			kit.popClip(g);
		}
	}

	// ------------------------------------------------------------------ строки настроек

	private void label(GuiGraphics g, String text, float x, float y, float maxW) {
		Ui.textRaw(g, SdfFont.MEDIUM, SdfFont.MEDIUM.ellipsize(text, LABEL, maxW), x, y, LABEL, Theme.TEXT_2);
	}

	private void boolRow(GuiGraphics g, BoolSetting b, float x, float y, float w) {
		boolean hover = kit.hover(x - 4, y, w + 8, ROW);
		if (hover) Ui.rect(g, x - 4, y + 1, w + 8, ROW - 2, 5, 0x08FFFFFF);
		label(g, b.getName(), x, y + 4.5f, w - 24);
		toggle(g, new GuiKit.Key("bool", b), x + w - 16, y + 3.5f, 16, 9, b.isOn());
		kit.hit(x - 4, y, w + 8, ROW, (button, mx, my) -> {
			if (button == 0) {
				b.toggle();
				ConfigManager.saveLater();
			}
		});
	}

	private void sliderRow(GuiGraphics g, SliderSetting sl, float x, float y, float w) {
		String value = formatNumber(sl.get(), sl.getStep());
		float vw = SdfFont.MEDIUM.width(value, LABEL);
		label(g, sl.getName(), x, y + 3, w - vw - 6);
		Ui.textRight(g, SdfFont.MEDIUM, value, x + w, y + 3, LABEL, Theme.first());

		float pct = kit.anim(new GuiKit.Key("slider", sl), (float) sl.getPercent(), 22);
		boolean hover = kit.hover(x - 3, y, w + 6, SLIDER);
		float ty = y + 16;
		Ui.rect(g, x, ty, w, 3, 1.5f, Theme.TRACK);
		if (pct > 0.001f) Ui.gradientH(g, x, ty, Math.max(3, w * pct), 3, 1.5f, Theme.first(), Theme.second());
		float kr = kit.anim(new GuiKit.Key("knob", sl), hover || screen.isDraggingTarget(sl) ? 4.2f : 3.5f, 18);
		float kx = x + w * pct;
		Ui.shadow(g, kx - kr, ty + 1.5f - kr, kr * 2, kr * 2, kr, 3, 0x70000000);
		Ui.circle(g, kx, ty + 1.5f, kr, 0xFFFFFFFF);

		kit.hit(x - 3, y, w + 6, SLIDER, (button, mx, my) -> {
			if (button == 0) setSlider(sl, mx, x, w);
		}, (mx, my) -> setSlider(sl, mx, x, w));
	}

	private void setSlider(SliderSetting sl, float mx, float x, float w) {
		screen.markDragging(sl);
		sl.setPercent((mx - x) / w);
		ConfigManager.saveLater();
	}

	private void modeRow(GuiGraphics g, ModeSetting md, float x, float y, float w) {
		label(g, md.getName(), x, y + 2, w);
		float cx = x, cy = y + 13;
		for (String mode : md.getModes()) {
			float cw = chipWidth(mode);
			if (cx > x && cx + cw > x + w) {
				cx = x;
				cy += CHIP_H + CHIP_GAP;
			}
			boolean selected = md.is(mode);
			boolean hover = kit.hover(cx, cy, cw, CHIP_H);
			float sel = kit.anim(new GuiKit.Key("chip:" + mode, md), selected ? 1 : 0, 14);
			int bg = ColorUtil.lerp(hover ? 0x14FFFFFF : 0x0AFFFFFF, Theme.first(0x30), sel);
			Ui.rect(g, cx, cy, cw, CHIP_H, CHIP_H / 2, bg);
			Ui.outline(g, cx, cy, cw, CHIP_H, CHIP_H / 2, 1, ColorUtil.lerp(0x10FFFFFF, Theme.first(0x90), sel));
			float tx = cx + 6;
			Ui.text(g, SdfFont.MEDIUM, mode, tx, cy + 3.25f, 6.5f, ColorUtil.lerp(Theme.TEXT_DIM, Theme.TEXT, Math.max(sel, hover ? 0.5f : 0)));
			kit.hit(cx, cy, cw, CHIP_H, (button, mx, my) -> {
				if (button == 0) {
					md.set(mode);
					ConfigManager.saveLater();
				}
			});
			cx += cw + CHIP_GAP;
		}
	}

	// ------------------------------------------------------------------ сетка тем

	/** «Тема» — 48 вариантов: вместо чипов сетка цветных плиток. */
	private static boolean isPalette(ModeSetting md) {
		return md.getName().equals("Тема");
	}

	private static int paletteCols(float iw) {
		return Math.max(1, (int) ((iw + SWATCH_GAP) / (SWATCH_MIN + SWATCH_GAP)));
	}

	/** Плитки растягиваются, чтобы ряд занимал всю ширину. */
	private static float paletteCell(float iw) {
		int cols = paletteCols(iw);
		return (iw - (cols - 1) * SWATCH_GAP) / cols;
	}

	private static int paletteRows(ModeSetting md, float iw) {
		int cols = paletteCols(iw);
		return (md.getModes().size() + cols - 1) / cols;
	}

	private void paletteRow(GuiGraphics g, ModeSetting md, float x, float y, float w) {
		int cols = paletteCols(w);
		float cell = paletteCell(w);
		String hovered = null;
		List<String> modes = md.getModes();
		for (int i = 0; i < modes.size(); i++) {
			String mode = modes.get(i);
			float cx = x + (i % cols) * (cell + SWATCH_GAP), cy = y + 13 + (i / cols) * (cell + SWATCH_GAP);
			boolean sel = md.is(mode);
			boolean hover = kit.hover(cx, cy, cell, cell);
			if (hover) hovered = mode;
			float hk = kit.anim(new GuiKit.Key("swatch:" + mode, md), hover ? 1 : 0, 18);
			float sk = kit.anim(new GuiKit.Key("swatchSel:" + mode, md), sel ? 1 : 0, 14);
			int[] pc = ClickGuiModule.presetColors(mode);
			int c1 = pc != null ? pc[0] : Theme.first(), c2 = pc != null ? pc[1] : Theme.second();
			float grow = hk * 1.2f;
			Ui.gradientH(g, cx - grow, cy - grow, cell + grow * 2, cell + grow * 2, 4.5f + grow, c1, c2);
			if (pc == null) Ui.icon(g, Icons.PENCIL, cx + cell / 2, cy + cell / 2, 6.5f, 0xE6FFFFFF); // «Своя»
			if (sk > 0.01f) {
				Ui.outline(g, cx - 2.2f, cy - 2.2f, cell + 4.4f, cell + 4.4f, 6.5f, 1.2f, ColorUtil.withAlpha(0xFFFFFFFF, Math.round(255 * sk)));
				if (pc != null) {
					Ui.circle(g, cx + cell / 2, cy + cell / 2, 4.6f * sk, 0x90000000);
					Ui.icon(g, Icons.CHECK, cx + cell / 2, cy + cell / 2, 5f * sk, 0xFFFFFFFF);
				}
			}
			kit.hit(cx, cy, cell, cell, (button, mx, my) -> {
				if (button == 0) {
					md.set(mode);
					ConfigManager.saveLater();
				}
			});
		}
		label(g, md.getName(), x, y + 2, w * 0.35f);
		// название: под курсором — что выберешь, иначе — текущая тема
		String shown = hovered != null ? hovered : md.get();
		Ui.textRight(g, SdfFont.MEDIUM, shown, x + w, y + 2.25f, 6.5f, hovered != null ? Theme.TEXT : Theme.first());
	}

	private void colorRow(GuiGraphics g, ColorSetting cs, float x, float y, float w, Module m) {
		boolean open = screen.isColorOpen(cs);
		float openK = kit.anim(new GuiKit.Key("picker", cs), open ? 1 : 0, 14);
		int argb = cs.getArgb() | 0xFF000000;
		String hex = String.format("#%06X", argb & 0xFFFFFF);
		label(g, cs.getName(), x, y + 4.5f, w - 60);
		Ui.textRight(g, SdfFont.MEDIUM, hex, x + w - 24, y + 5, 6f, Theme.TEXT_DIM);
		Ui.rect(g, x + w - 19, y + 3, 19, 10, 3.5f, argb);
		Ui.outline(g, x + w - 19, y + 3, 19, 10, 3.5f, 1, 0x30FFFFFF);
		kit.hit(x - 4, y, w + 8, ROW, (button, mx, my) -> {
			if (button == 0) screen.toggleColor(cs);
		});
		if (openK < 0.01f) return;

		float[] hsb = cs.getHsb();
		float sy = y + ROW + 2;
		int hue = 0xFF000000 | java.awt.Color.HSBtoRGB(hsb[0], 1f, 1f);
		// квадрат насыщенность/яркость: белый→тон по горизонтали, сверху вниз — в чёрный
		Ui.gradientH(g, x, sy, w, PICKER_SV, 5, 0xFFFFFFFF, hue);
		Ui.gradientV(g, x, sy, w, PICKER_SV, 5, 0x00000000, 0xFF000000);
		Ui.outline(g, x, sy, w, PICKER_SV, 5, 1, 0x20FFFFFF);
		float px = x + hsb[1] * w, py = sy + (1 - hsb[2]) * PICKER_SV;
		Ui.circle(g, px, py, 4, 0xFFFFFFFF);
		Ui.circle(g, px, py, 2.8f, argb);
		kit.hit(x, sy, w, PICKER_SV, (button, mx, my) -> {
			if (button == 0) setSv(cs, mx, my, x, sy, w);
		}, (mx, my) -> setSv(cs, mx, my, x, sy, w));

		// полоса тона: 6 отрезков спектра
		float hy = sy + PICKER_SV + 6;
		int segs = 6;
		for (int i = 0; i < segs; i++) {
			int c0 = 0xFF000000 | java.awt.Color.HSBtoRGB(i / (float) segs, 1f, 1f);
			int c1 = 0xFF000000 | java.awt.Color.HSBtoRGB((i + 1) / (float) segs, 1f, 1f);
			float sx0 = x + w * i / segs, sx1 = x + w * (i + 1) / segs;
			float r = PICKER_HUE / 2;
			// +0.5 перекрытие, чтобы между отрезками не было щелей
			Ui.rect4(g, sx0, hy, sx1 - sx0 + (i < segs - 1 ? 0.5f : 0), PICKER_HUE,
					i == 0 ? r : 0, i == segs - 1 ? r : 0, i == segs - 1 ? r : 0, i == 0 ? r : 0,
					c0, c1, c1, c0);
		}
		float hx = x + hsb[0] * w;
		Ui.rect(g, hx - 2, hy - 1.5f, 4, PICKER_HUE + 3, 2, 0xFFFFFFFF);
		kit.hit(x, hy - 2, w, PICKER_HUE + 4, (button, mx, my) -> {
			if (button == 0) setHue(cs, mx, x, w);
		}, (mx, my) -> setHue(cs, mx, x, w));
	}

	private void setSv(ColorSetting cs, float mx, float my, float x, float y, float w) {
		screen.markDragging(cs);
		float[] hsb = cs.getHsb();
		float s = clamp01((mx - x) / w), b = clamp01(1 - (my - y) / PICKER_SV);
		// у чёрного/серого RGB→HSB теряет тон — держим его, чтобы точка не прыгала
		float h = screen.rememberHue(cs, hsb);
		cs.setHsb(h, s, b);
		ConfigManager.saveLater();
	}

	private void setHue(ColorSetting cs, float mx, float x, float w) {
		screen.markDragging(cs);
		float[] hsb = cs.getHsb();
		float h = Math.min(0.999f, clamp01((mx - x) / w));
		screen.setRememberedHue(cs, h);
		cs.setHsb(h, Math.max(hsb[1], 0.05f), Math.max(hsb[2], 0.05f));
		ConfigManager.saveLater();
	}

	private void bindRow(GuiGraphics g, Module m, float x, float y, float w) {
		boolean binding = screen.binding() == m;
		label(g, "Бинд", x, y + 4.5f, w - 50);
		String key = binding ? "Нажми клавишу…" : m.getKey() < 0 ? "Нет" : ClickGuiScreen.keyName(m.getKey());
		float kw = SdfFont.MEDIUM.width(key, 6.5f) + 12;
		boolean hover = kit.hover(x + w - kw, y + 2, kw, 12);
		float pulse = binding ? 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 180.0) : 0;
		int bg = binding ? Theme.first(Math.round(0x30 + 0x30 * pulse)) : hover ? 0x18FFFFFF : 0x0CFFFFFF;
		Ui.rect(g, x + w - kw, y + 2, kw, 12, 6, bg);
		Ui.outline(g, x + w - kw, y + 2, kw, 12, 6, 1, binding ? Theme.first(0x90) : 0x12FFFFFF);
		Ui.textCentered(g, SdfFont.MEDIUM, key, x + w - kw / 2, y + 4.75f, 6.5f, binding || m.getKey() >= 0 ? Theme.TEXT : Theme.TEXT_DIM);
		kit.hit(x - 4, y, w + 8, ROW, (button, mx, my) -> {
			if (button == 0) screen.startBinding(m);
			else if (button == 1) {
				m.setKey(-1);
				screen.cancelBinding();
				ConfigManager.saveLater();
			}
		});
	}

	// ------------------------------------------------------------------ бинды команд

	private static TextInput commandInput(CommandBindsSetting.Bind b) {
		return new TextInput(b, "cmd", () -> b.command, v -> b.command = v, 96, TextInput.ANY);
	}

	private void commandsEditor(GuiGraphics g, CommandBindsSetting cb, float x, float y, float w) {
		label(g, cb.getName(), x, y + 2, w);
		float ry = y + LIST_LABEL;
		for (CommandBindsSetting.Bind b : new ArrayList<>(cb.list())) {
			boolean binding = screen.binding() == b;
			String key = binding ? "…" : b.getKey() < 0 ? "Клавиша" : ClickGuiScreen.keyName(b.getKey());
			float kw = Math.max(30, SdfFont.MEDIUM.width(key, 6.5f) + 12);
			float fw = w - kw - 4 - 15;
			field(g, commandInput(b), x, ry, fw, "/home", null);
			keyChip(g, b, key, x + fw + 4, ry, kw);
			trash(g, x + w - 12, ry, () -> {
				cb.remove(b);
				screen.dropFocus(b);
				if (screen.binding() == b) screen.cancelBinding();
			});
			ry += FIELD_H + 4;
		}
		addButton(g, cb, x, ry, w, Icons.PLUS, "Добавить команду", cb.list().size() < CommandBindsSetting.MAX, () -> {
			CommandBindsSetting.Bind b = cb.add();
			b.command = "/"; // сразу с косой — дописать home и всё
			TextInput in = commandInput(b);
			in.end();
			screen.focus(in);
		});
	}

	private void keyChip(GuiGraphics g, Bindable b, String text, float x, float y, float w) {
		boolean binding = screen.binding() == b;
		boolean hover = kit.hover(x, y, w, FIELD_H);
		float pulse = binding ? 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 180.0) : 0;
		int bg = binding ? Theme.first(Math.round(0x30 + 0x30 * pulse)) : hover ? 0x18FFFFFF : 0x0CFFFFFF;
		Ui.rect(g, x, y, w, FIELD_H, 4, bg);
		Ui.outline(g, x, y, w, FIELD_H, 4, 1, binding ? Theme.first(0x90) : 0x12FFFFFF);
		Ui.textCentered(g, SdfFont.MEDIUM, text, x + w / 2, y + 3.25f, 6.5f, binding || b.getKey() >= 0 ? Theme.TEXT : Theme.TEXT_DIM);
		kit.hit(x, y, w, FIELD_H, (button, mx, my) -> {
			if (button == 0) screen.startBinding(b);
			else if (button == 1) {
				b.setKey(-1);
				screen.cancelBinding();
				ConfigManager.saveLater();
			}
		});
	}

	// ------------------------------------------------------------------ метки

	private static TextInput nameInput(Waypoint wp) {
		return new TextInput(wp, "name", () -> wp.name, v -> wp.name = v, 24, TextInput.ANY);
	}

	private static TextInput coordInput(Waypoint wp, String axis) {
		return new TextInput(wp, axis,
				() -> switch (axis) {
					case "x" -> wp.x;
					case "y" -> wp.y;
					default -> wp.z;
				},
				v -> {
					switch (axis) {
						case "x" -> wp.x = v;
						case "y" -> wp.y = v;
						default -> wp.z = v;
					}
				}, 8, TextInput.NUMBER)
				.spaceAdvances()
				// «123 64 -456» или «X: 123.5 Y: 64 Z: -456.2» из чата/F3 — сразу во все три поля
				.onPaste(text -> {
					Matcher m = NUMBER.matcher(text);
					List<String> nums = new ArrayList<>();
					while (m.find()) nums.add(String.valueOf((long) Math.floor(Double.parseDouble(m.group()))));
					if (nums.size() < 3) return false;
					wp.x = nums.get(0);
					wp.y = nums.get(1);
					wp.z = nums.get(2);
					return true;
				});
	}

	private void waypointsEditor(GuiGraphics g, WaypointsSetting ws, float x, float y, float w) {
		label(g, ws.getName(), x, y + 2, w * 0.4f);
		String srv = SdfFont.MEDIUM.ellipsize(WaypointsModule.serverLabel(), 6, w * 0.6f - 4);
		Ui.textRight(g, SdfFont.MEDIUM, srv, x + w, y + 2.75f, 6, Theme.TEXT_DIM);
		float ry = y + LIST_LABEL;
		for (Waypoint wp : WaypointsModule.forThisServer(ws)) {
			// строка 1: название, видимость, удалить
			float fw = w - 16 - 4 - 15;
			field(g, nameInput(wp), x, ry, fw, "Название", null);
			toggle(g, new GuiKit.Key("wpvis", wp), x + fw + 4, ry + 2, 16, 9, wp.visible);
			kit.hit(x + fw + 2, ry, 20, FIELD_H, (b, mx, my) -> {
				if (b == 0) {
					wp.visible = !wp.visible;
					ConfigManager.saveLater();
				}
			});
			trash(g, x + w - 12, ry, () -> {
				ws.remove(wp);
				screen.dropFocus(wp);
			});
			// строка 2: X Y Z и измерение
			float ly = ry + FIELD_H + 3;
			float dimW = 24, gap = 3;
			float cw = (w - dimW - gap * 3) / 3;
			field(g, coordInput(wp, "x"), x, ly, cw, "0", "X");
			field(g, coordInput(wp, "y"), x + cw + gap, ly, cw, "64", "Y");
			field(g, coordInput(wp, "z"), x + 2 * (cw + gap), ly, cw, "0", "Z");
			dimChip(g, wp, x + w - dimW, ly, dimW);
			ry += WP_H;
			Ui.rect(g, x, ry - 5, w, 1, 0, Theme.DIVIDER);
		}
		WaypointsModule mod = ModuleManager.get(WaypointsModule.class);
		float bw = (w - 4) / 2;
		boolean can = ws.canAdd() && !WaypointsModule.serverKey().isEmpty();
		addButton(g, ws, x, ry, bw, Icons.PLUS, "Добавить", can, () -> screen.focus(nameInput(mod.create(false))));
		addButton(g, ws, x + bw + 4, ry, bw, Icons.LOCATION_ARROW, "Где стою", can, () -> mod.create(true));
	}

	private void dimChip(GuiGraphics g, Waypoint wp, float x, float y, float w) {
		boolean hover = kit.hover(x, y, w, FIELD_H);
		Ui.rect(g, x, y, w, FIELD_H, 4, hover ? 0x18FFFFFF : 0x0CFFFFFF);
		Ui.outline(g, x, y, w, FIELD_H, 4, 1, 0x12FFFFFF);
		Ui.textCentered(g, SdfFont.MEDIUM, wp.dimLabel(), x + w / 2, y + 3.5f, 6f, hover ? Theme.TEXT : Theme.TEXT_2);
		kit.hit(x, y, w, FIELD_H, (b, mx, my) -> {
			if (b == 0) {
				wp.cycleDim();
				ConfigManager.saveLater();
			}
		});
	}

	// ------------------------------------------------------------------ виджеты

	/** Текстовое поле: рамка темы при фокусе, мигающая каретка, прокрутка длинного текста. */
	void field(GuiGraphics g, TextInput in, float x, float y, float w, String placeholder, String prefix) {
		float h = FIELD_H;
		kit.fields.add(in);
		TextInput f = screen.focused(in);
		boolean focused = f != null;
		TextInput cur = focused ? f : in;
		boolean hover = kit.hover(x, y, w, h);
		float k = kit.anim(new GuiKit.Key("field:" + in.field, in.owner), focused ? 1 : 0, 16);
		Ui.rect(g, x, y, w, h, 4, ColorUtil.lerp(hover ? 0x10FFFFFF : 0x08FFFFFF, 0x12FFFFFF, k));
		Ui.outline(g, x, y, w, h, 4, 1, ColorUtil.lerp(hover ? 0x1CFFFFFF : 0x10FFFFFF, Theme.first(0xA0), k));
		float tx = x + 5;
		if (prefix != null) {
			Ui.text(g, SdfFont.BOLD, prefix, tx - 1, y + 3.5f, 6f, ColorUtil.lerp(Theme.TEXT_DIM, Theme.first(), Math.max(k, 0.45f)));
			tx += SdfFont.BOLD.width(prefix, 6f) + 2.5f;
		}
		float area = x + w - 4 - tx;
		String text = cur.text();
		float size = 6.5f, ty = y + 3.25f;
		if (!focused) cur.scroll = 0;
		if (text.isEmpty()) {
			if (!focused) Ui.textRaw(g, SdfFont.MEDIUM, SdfFont.MEDIUM.ellipsize(placeholder, size, area), tx, ty, size, 0xFF5D6170);
		} else if (!focused) {
			Ui.textRaw(g, SdfFont.MEDIUM, SdfFont.MEDIUM.ellipsizeRaw(text, size, area), tx, ty, size, Theme.TEXT);
		} else {
			// текст игрока не переводим: «Ивент» в поле так и остаётся «Ивент», каретка не съезжает
			cur.clampCursor();
			float caret = SdfFont.MEDIUM.rawWidth(text.substring(0, cur.cursor), size);
			float full = SdfFont.MEDIUM.rawWidth(text, size);
			if (caret - cur.scroll > area - 1) cur.scroll = caret - area + 1;
			if (caret - cur.scroll < 0) cur.scroll = caret;
			cur.scroll = Math.max(0, Math.min(cur.scroll, Math.max(0, full - area + 1)));
			kit.pushClip(g, tx - 1, y, area + 2, h);
			Ui.textRaw(g, SdfFont.MEDIUM, text, tx - cur.scroll, ty, size, Theme.TEXT);
			kit.popClip(g);
		}
		if (focused && (System.currentTimeMillis() - cur.lastEdit) % 1000 < 550) {
			float caret = SdfFont.MEDIUM.rawWidth(text.substring(0, Math.min(cur.cursor, text.length())), size) - cur.scroll;
			Ui.rect(g, tx + caret, y + 3, 0.8f, h - 6, 0, Theme.first());
		}
		float textX = tx - cur.scroll;
		kit.hit(x, y, w, h, (button, mx, my) -> {
			if (button != 0) return;
			cur.cursor = indexAt(cur.text(), mx - textX, size);
			cur.lastEdit = System.currentTimeMillis();
			screen.focus(cur);
		});
	}

	/** Позиция каретки ближе всего к точке rel (от начала текста). */
	private static int indexAt(String text, float rel, float size) {
		float prev = 0;
		for (int i = 1; i <= text.length(); i++) {
			float wi = SdfFont.MEDIUM.rawWidth(text.substring(0, i), size);
			if (wi >= rel) return rel - prev < wi - rel ? i - 1 : i;
			prev = wi;
		}
		return text.length();
	}

	private void trash(GuiGraphics g, float x, float y, Runnable action) {
		boolean hover = kit.hover(x, y, 12, FIELD_H);
		Ui.icon(g, Icons.TRASH, x + 6, y + FIELD_H / 2, 6.5f, hover ? Theme.NEGATIVE : Theme.TEXT_DIM);
		kit.hit(x, y, 12, FIELD_H, (b, mx, my) -> {
			if (b == 0) {
				action.run();
				ConfigManager.saveLater();
			}
		});
	}

	void addButton(GuiGraphics g, Object owner, float x, float y, float w, int icon, String text, boolean enabled, Runnable action) {
		boolean hover = enabled && kit.hover(x, y, w, FIELD_H);
		float hk = kit.anim(new GuiKit.Key("btn:" + text, owner), hover ? 1 : 0, 16);
		Ui.rect(g, x, y, w, FIELD_H, 4, ColorUtil.lerp(0x08FFFFFF, Theme.first(0x26), hk));
		Ui.outline(g, x, y, w, FIELD_H, 4, 1, ColorUtil.lerp(0x14FFFFFF, Theme.first(0x80), hk));
		float tw = SdfFont.MEDIUM.width(text, 6.5f);
		float sx = x + (w - tw - 10) / 2;
		Ui.icon(g, icon, sx + 3, y + FIELD_H / 2, 6f, enabled ? Theme.first() : Theme.TEXT_DIM);
		Ui.text(g, SdfFont.MEDIUM, text, sx + 10, y + 3.25f, 6.5f, enabled ? ColorUtil.lerp(Theme.TEXT_2, Theme.TEXT, hk) : Theme.TEXT_DIM);
		if (enabled) kit.hit(x, y, w, FIELD_H, (b, mx, my) -> {
			if (b == 0) {
				action.run();
				ConfigManager.saveLater();
			}
		});
	}

	// ------------------------------------------------------------------ виджеты-общие

	/** Переключатель-«таблетка» с плавно едущим кружком. */
	void toggle(GuiGraphics g, Object key, float x, float y, float w, float h, boolean on) {
		float k = kit.anim(key, on ? 1 : 0, 14);
		Ui.rect(g, x, y, w, h, h / 2, ColorUtil.lerp(Theme.TRACK, 0xFF000000, 0));
		if (k > 0.01f) {
			Ui.gradientH(g, x, y, w, h, h / 2, Theme.first(Math.round(255 * k)), Theme.second(Math.round(255 * k)));
		}
		float r = h / 2 - 1.5f;
		float kx = x + h / 2 + (w - h) * k;
		Ui.circle(g, kx, y + h / 2, r, ColorUtil.lerp(0xFF8A8E9C, 0xFFFFFFFF, k));
	}

	static String formatNumber(double v, double step) {
		if (step >= 1) return String.valueOf((long) Math.round(v));
		if (step >= 0.1) return String.format("%.1f", v);
		return String.format("%.2f", v);
	}

	private static float clamp01(float v) {
		return Math.max(0f, Math.min(1f, v));
	}
}
