package dev.lumen.gui;

import dev.lumen.config.ConfigProfiles;
import dev.lumen.hud.Notifications;
import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/**
 * Вкладка «Конфиги»: сохранить текущие настройки под именем, загрузить, перезаписать,
 * скопировать строкой для друга, вставить из буфера, привязать к серверу, удалить.
 */
final class ConfigsPage {
	private static final float FIELD_H = 13;
	private static final float ROW_H = 32;
	private static final float ROW_GAP = 5;
	private static final float BTN_H = 15;
	private static final Object NAME_OWNER = new Object();
	/** Имя нового конфига (поле ввода переживает закрытие меню). */
	static String newName = "";

	private final GuiKit kit;
	private final ClickGuiScreen screen;
	private final ModuleCard cards;
	private List<ConfigProfiles.Profile> cache;
	private long cacheAt;
	/** Удаление — со второго клика: первый только спрашивает. */
	private String confirmDelete;
	private long confirmUntil;
	/** Строка-отклик под полем: что сейчас произошло. */
	private String status = "";
	private boolean statusOk;
	private long statusAt;

	ConfigsPage(GuiKit kit, ClickGuiScreen screen, ModuleCard cards) {
		this.kit = kit;
		this.screen = screen;
		this.cards = cards;
	}

	static TextInput nameInput() {
		return new TextInput(NAME_OWNER, "cfgname", () -> newName, v -> newName = v, 32, TextInput.ANY);
	}

	List<ConfigProfiles.Profile> profiles() {
		long now = System.currentTimeMillis();
		if (cache == null || now - cacheAt > 1500) { // папку могли поменять руками
			cache = ConfigProfiles.list();
			cacheAt = now;
		}
		return cache;
	}

	private void changed() {
		cache = null;
	}

	private void say(String text, boolean ok) {
		status = text;
		statusOk = ok;
		statusAt = System.currentTimeMillis();
		Notifications.push("Конфиги", text, ok);
	}

	// ------------------------------------------------------------------ шапка

	void renderHeader(GuiGraphics g, float x0, float x1) {
		List<ConfigProfiles.Profile> list = profiles();
		Ui.text(g, SdfFont.BOLD, "Конфиги", x0 + 2, 14, 12, Theme.TEXT);
		String active = ConfigProfiles.active();
		String sub = list.size() + " " + ClickGuiScreen.plural(list.size(), "конфиг", "конфига", "конфигов")
				+ (active.isEmpty() || !ConfigProfiles.exists(active) ? "" : " · загружен «" + active + "»");
		Ui.textRaw(g, SdfFont.MEDIUM, SdfFont.MEDIUM.ellipsize(sub, 6.5f, x1 - x0 - 90), x0 + 2, 29, 6.5f, Theme.TEXT_DIM);
		cards.addButton(g, this, x1 - 74, 16, 74, Icons.DESKTOP, "Открыть папку", true, ConfigProfiles::openFolder);
		kit.tip(x1 - 74, 16, 74, FIELD_H, "Папка конфигов", "Открыть config/lumen/configs в проводнике: файлы можно копировать, переименовывать и кидать друзьям.");
	}

	// ------------------------------------------------------------------ содержимое

	/** Рисует страницу с верхнего края y0 (уже со сдвигом прокрутки). Возвращает высоту содержимого. */
	float render(GuiGraphics g, float x, float y0, float w) {
		float y = y0;
		float bw = 70;
		float fw = w - (bw + 4) * 2;
		cards.field(g, nameInput(), x, y, fw, "Имя нового конфига", null);
		cards.addButton(g, this, x + fw + 4, y, bw, Icons.PLUS, "Сохранить", true, this::saveNew);
		cards.addButton(g, this, x + fw + 4 + bw + 4, y, bw, Icons.CLOUD, "Вставить", true, this::importClipboard);
		kit.tip(x + fw + 4, y, bw, FIELD_H, "Сохранить", "Текущие настройки всех модулей и HUD — в новый конфиг с этим именем (такой же перезапишется). Ник и метки не входят.");
		kit.tip(x + fw + 4 + bw + 4, y, bw, FIELD_H, "Вставить", "Конфиг из буфера обмена — строка, которую тебе скинули («LUMEN-CFG:…»). Ляжет в список под именем из поля.");
		y += FIELD_H + 5;

		long now = System.currentTimeMillis();
		boolean fresh = now - statusAt < 4000 && !status.isEmpty();
		String line = fresh ? status : "Загрузить — применить конфиг. Ник и метки Waypoints в конфиги не входят.";
		int color = fresh ? (statusOk ? Theme.first() : Theme.NEGATIVE) : 0xFF5D6170;
		Ui.textRaw(g, SdfFont.MEDIUM, SdfFont.MEDIUM.ellipsize(line, 6, w), x + 1, y, 6, color);
		y += 13;

		List<ConfigProfiles.Profile> list = profiles();
		if (list.isEmpty()) {
			Ui.icon(g, Icons.SLIDERS, x + w / 2, y + 40, 18, 0x30FFFFFF);
			Ui.textCentered(g, SdfFont.MEDIUM, "Конфигов пока нет", x + w / 2, y + 58, 8, Theme.TEXT_DIM);
			Ui.textCentered(g, SdfFont.MEDIUM, "Введи имя и нажми «Сохранить»", x + w / 2, y + 70, 6.5f, 0xFF5D6170);
			return y + 80 - y0;
		}
		for (ConfigProfiles.Profile p : list) {
			row(g, p, x, y, w);
			y += ROW_H + ROW_GAP;
		}
		return y - ROW_GAP - y0;
	}

	private void row(GuiGraphics g, ConfigProfiles.Profile p, float x, float y, float w) {
		boolean active = p.name().equals(ConfigProfiles.active());
		boolean hover = kit.hover(x, y, w, ROW_H);
		float a = kit.anim(new GuiKit.Key("cfgrow", p.name()), active ? 1 : hover ? 0.4f : 0, 14);
		Ui.rect(g, x, y, w, ROW_H, 7, ColorUtil.lerp(0x08FFFFFF, Theme.first(0x16), a));
		Ui.outline(g, x, y, w, ROW_H, 7, 1, ColorUtil.lerp(0x0EFFFFFF, Theme.first(0x55), a));
		if (active) Ui.rect(g, x, y + 8, 2, ROW_H - 16, 1, Theme.first());

		// кнопки справа налево: удалить, сервер, копировать, перезаписать, загрузить
		float by = y + (ROW_H - BTN_H) / 2;
		float bx = x + w - 8;
		bx -= BTN_H;
		deleteButton(g, p, bx, by);
		boolean canBind = !ConfigProfiles.currentServer().isEmpty();
		boolean boundHere = ConfigProfiles.isBoundHere(p.name());
		bx -= BTN_H + 3;
		iconButton(g, p, "bind", bx, by, Icons.GLOBE, boundHere, canBind,
				boundHere ? "Отвязать от сервера" : "Привязать к серверу",
				canBind ? (boundHere ? "Сейчас при заходе на " + ConfigProfiles.serverLabel(ConfigProfiles.currentServer())
						+ " этот конфиг грузится сам. Клик — отвязать."
						: "Грузить этот конфиг сам при каждом заходе на " + ConfigProfiles.serverLabel(ConfigProfiles.currentServer()) + ".")
						: "Зайди на сервер — конфиг привяжется к нему.",
				() -> {
					boolean on = ConfigProfiles.toggleBinding(p.name());
					say(on ? "«" + p.name() + "» — для " + ConfigProfiles.serverLabel(ConfigProfiles.currentServer())
							: "«" + p.name() + "» отвязан от сервера", true);
					changed();
				});
		bx -= BTN_H + 3;
		iconButton(g, p, "copy", bx, by, Icons.CLOUD, false, true, "Скопировать строкой",
				"Конфиг одной строкой в буфер обмена — скинь другу, он нажмёт «Вставить».", () -> copy(p.name()));
		bx -= BTN_H + 3;
		iconButton(g, p, "save", bx, by, Icons.REFRESH, false, true, "Перезаписать",
				"Сохранить в этот конфиг текущие настройки (старые в нём заменятся).", () -> {
					if (ConfigProfiles.save(p.name())) say("«" + p.name() + "» перезаписан текущими настройками", true);
					else say("Не удалось сохранить «" + p.name() + "»", false);
					changed();
				});
		float lw = SdfFont.MEDIUM.width("Загрузить", 6.5f) + 22;
		bx -= lw + 5;
		loadButton(g, p, bx, by, lw);

		// имя и подпись
		float nameMax = bx - x - 18;
		String name = SdfFont.BOLD.ellipsizeRaw(p.name(), 7.5f, nameMax); // имя дал игрок — не переводим
		float nw = Ui.textRaw(g, SdfFont.BOLD, name, x + 10, y + 6.5f, 7.5f, Theme.TEXT);
		if (active && nw + 50 < nameMax) {
			float tx = x + 10 + nw + 5;
			float tw = SdfFont.MEDIUM.width("загружен", 5.5f) + 8;
			Ui.rect(g, tx, y + 6.5f, tw, 9, 4.5f, Theme.first(0x30));
			Ui.textCentered(g, SdfFont.MEDIUM, "загружен", tx + tw / 2, y + 8.25f, 5.5f, Theme.first());
		}
		String date = p.modified() > 0 ? new SimpleDateFormat("dd.MM HH:mm").format(new Date(p.modified())) : "";
		String srv = p.servers().isEmpty() ? "" : "сервер " + String.join(", ", p.servers().stream().map(ConfigProfiles::serverLabel).toList());
		String sub = date.isEmpty() ? srv : srv.isEmpty() ? "сохранён " + date : "сохранён " + date + " · " + srv;
		Ui.textRaw(g, SdfFont.MEDIUM, SdfFont.MEDIUM.ellipsize(sub, 6, nameMax), x + 10, y + 18.5f, 6, Theme.TEXT_DIM);
	}

	private void loadButton(GuiGraphics g, ConfigProfiles.Profile p, float x, float y, float w) {
		boolean hover = kit.hover(x, y, w, BTN_H);
		float k = kit.anim(new GuiKit.Key("cfgload", p.name()), hover ? 1 : 0, 16);
		Ui.gradientH(g, x, y, w, BTN_H, BTN_H / 2, Theme.first(Math.round(0x50 + 0x60 * k)), Theme.second(Math.round(0x38 + 0x60 * k)));
		Ui.icon(g, Icons.CHECK, x + 9, y + BTN_H / 2, 5.5f, 0xFFFFFFFF);
		Ui.text(g, SdfFont.MEDIUM, "Загрузить", x + 15, y + 4.25f, 6.5f, 0xFFFFFFFF);
		kit.tip(x, y, w, BTN_H, "Загрузить", "Применить конфиг: все модули, их настройки, бинды и места HUD станут как в нём.");
		kit.hit(x, y, w, BTN_H, (b, mx, my) -> {
			if (b != 0) return;
			if (ConfigProfiles.load(p.name())) say("Загружен «" + p.name() + "»", true);
			else say("«" + p.name() + "» не загрузился — файл битый?", false);
			changed();
		});
	}

	private void iconButton(GuiGraphics g, ConfigProfiles.Profile p, String kind, float x, float y, int icon, boolean on, boolean enabled,
							String title, String tip, Runnable action) {
		boolean hover = enabled && kit.hover(x, y, BTN_H, BTN_H);
		float k = kit.anim(new GuiKit.Key("cfg" + kind, p.name()), hover ? 1 : 0, 16);
		int bg = on ? Theme.first(0x40) : ColorUtil.lerp(0x0CFFFFFF, Theme.first(0x28), k);
		Ui.rect(g, x, y, BTN_H, BTN_H, 5, bg);
		Ui.outline(g, x, y, BTN_H, BTN_H, 5, 1, on ? Theme.first(0x90) : ColorUtil.lerp(0x12FFFFFF, Theme.first(0x80), k));
		int color = !enabled ? 0x40FFFFFF : on ? Theme.first() : ColorUtil.lerp(Theme.TEXT_2, Theme.TEXT, k);
		Ui.icon(g, icon, x + BTN_H / 2, y + BTN_H / 2, 6.5f, color);
		kit.tip(x, y, BTN_H, BTN_H, title, tip);
		if (enabled) kit.hit(x, y, BTN_H, BTN_H, (b, mx, my) -> {
			if (b == 0) action.run();
		});
	}

	private void deleteButton(GuiGraphics g, ConfigProfiles.Profile p, float x, float y) {
		long now = System.currentTimeMillis();
		boolean asking = p.name().equals(confirmDelete) && now < confirmUntil;
		boolean hover = kit.hover(x, y, BTN_H, BTN_H);
		Ui.rect(g, x, y, BTN_H, BTN_H, 5, asking ? ColorUtil.withAlpha(Theme.NEGATIVE, 0x50) : hover ? 0x14FFFFFF : 0x0CFFFFFF);
		Ui.outline(g, x, y, BTN_H, BTN_H, 5, 1, asking ? Theme.NEGATIVE : 0x12FFFFFF);
		Ui.icon(g, Icons.TRASH, x + BTN_H / 2, y + BTN_H / 2, 6.5f, asking || hover ? Theme.NEGATIVE : Theme.TEXT_2);
		if (asking) {
			// «точно?» слева от кнопки
			String q = "Ещё раз — удалить";
			float qw = SdfFont.MEDIUM.width(q, 6) + 10;
			Ui.rect(g, x - qw - 3, y, qw, BTN_H, BTN_H / 2, 0xF0201218);
			Ui.text(g, SdfFont.MEDIUM, q, x - qw + 2, y + 4.5f, 6, Theme.NEGATIVE);
		}
		kit.tip(x, y, BTN_H, BTN_H, "Удалить", "Удалить файл конфига. Нажми два раза — защита от случайного клика.");
		kit.hit(x, y, BTN_H, BTN_H, (b, mx, my) -> {
			if (b != 0) return;
			long t = System.currentTimeMillis();
			if (p.name().equals(confirmDelete) && t < confirmUntil) {
				confirmDelete = null;
				if (ConfigProfiles.delete(p.name())) say("«" + p.name() + "» удалён", true);
				else say("Не удалось удалить «" + p.name() + "»", false);
				changed();
			} else {
				confirmDelete = p.name();
				confirmUntil = t + 3000;
			}
		});
	}

	// ------------------------------------------------------------------ действия

	private void saveNew() {
		String clean = ConfigProfiles.cleanName(newName);
		String name = clean != null ? clean : ConfigProfiles.freeName(null);
		boolean existed = ConfigProfiles.exists(name);
		if (ConfigProfiles.save(name)) {
			say(existed ? "«" + name + "» перезаписан" : "Сохранён «" + name + "»", true);
			newName = "";
			screen.dropFocus(NAME_OWNER);
		} else {
			say("Не удалось сохранить «" + name + "»", false);
		}
		changed();
	}

	private void importClipboard() {
		String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
		String name = ConfigProfiles.importText(clip, ConfigProfiles.cleanName(newName));
		if (name == null) {
			say("В буфере не конфиг Lumen — скопируй строку «LUMEN-CFG:…»", false);
			return;
		}
		say("Добавлен «" + name + "» — нажми «Загрузить», чтобы применить", true);
		newName = "";
		screen.dropFocus(NAME_OWNER);
		changed();
	}

	private void copy(String name) {
		String text = ConfigProfiles.export(name);
		if (text == null) {
			say("«" + name + "» не прочитался", false);
			return;
		}
		Minecraft.getInstance().keyboardHandler.setClipboard(text);
		say("«" + name + "» в буфере (" + text.length() + " симв.) — скинь другу", true);
	}
}
