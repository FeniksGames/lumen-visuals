package dev.lumen.gui;

import dev.lumen.i18n.Lang;
import dev.lumen.render.ui.Anim;
import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.NickManager;
import dev.lumen.util.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Экран «Аккаунты» (как «Одиночная игра» или «Настройки»): сверху поле нового ника,
 * кубик со случайным ником и «Добавить»; ниже поиск и список ников — клик входит под ником,
 * копировать, удалить (два клика). Первая строка — аккаунт лаунчера, его не удалить.
 */
public final class AccountsScreen extends Screen {
	private static final float CW = 300, ROW_H = 30, ROW_GAP = 4;
	private static final long DELETE_CONFIRM_MS = 2500;

	private final Screen parent;
	private final GuiKit kit = new GuiKit();
	private String nickText = "", searchText = "";
	final TextInput nickInput = new TextInput(this, "nick", () -> nickText, v -> nickText = v, 16,
			c -> c == '_' || c >= '0' && c <= '9' || c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z');
	final TextInput searchInput = new TextInput(this, "search", () -> searchText, v -> searchText = v, 16, TextInput.ANY);
	TextInput focus;

	private long openedAt;
	private float s = 1, vw, vh;
	private float scroll, scrollTarget, listViewH, listContentH;
	private String flash;
	private boolean flashOk;
	private long flashUntil;
	private String pendingDelete;
	private long pendingDeleteUntil;

	public AccountsScreen(Screen parent) {
		super(Component.literal("Accounts"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		openedAt = System.currentTimeMillis();
		s = MenuParts.scaleFor(height);
		vw = width / s;
		vh = height / s;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	// ------------------------------------------------------------------ действия

	/** Поле «новый ник» → в список и сразу войти под ним. */
	void addFromField() {
		String name = nickText.trim();
		if (name.isEmpty()) {
			focus = nickInput;
			return;
		}
		if (!NickManager.valid(name)) {
			say("Ник: 3–16 символов, только латиница, цифры и _", false);
			return;
		}
		if (NickManager.find(name) == null && !name.equals(NickManager.accountName()) && !NickManager.remember(name)) {
			say("Список полон — удали лишние ники", false);
			return;
		}
		use(name);
		nickInput.clear();
		focus = null;
	}

	void use(String name) {
		if (name.equals(NickManager.accountName())) {
			NickManager.reset();
			say("Аккаунт лаунчера: " + name, true);
		} else {
			NickManager.apply(name);
			say("Вход под ником " + name, true);
		}
	}

	private void copy(String name) {
		minecraft.keyboardHandler.setClipboard(name);
		say("Скопировано: " + name, true);
	}

	private void delete(String name) {
		long now = System.currentTimeMillis();
		if (!name.equals(pendingDelete) || now > pendingDeleteUntil) {
			pendingDelete = name;
			pendingDeleteUntil = now + DELETE_CONFIRM_MS;
			return;
		}
		pendingDelete = null;
		NickManager.forget(name);
		say("Удалён: " + name, true);
	}

	private void say(String text, boolean ok) {
		flash = text;
		flashOk = ok;
		flashUntil = System.currentTimeMillis() + 3000;
	}

	/** Строки списка: аккаунт лаунчера, потом сохранённые ники; с учётом поиска. */
	private List<String> rows() {
		String q = searchText.trim().toLowerCase(Locale.ROOT);
		List<String> out = new ArrayList<>();
		String launcher = NickManager.accountName();
		if (q.isEmpty() || launcher.toLowerCase(Locale.ROOT).contains(q)) out.add(launcher);
		for (NickManager.Account a : NickManager.accounts()) {
			if (a.name.equals(launcher)) continue;
			if (q.isEmpty() || a.name.toLowerCase(Locale.ROOT).contains(q)) out.add(a.name);
		}
		return out;
	}

	// ------------------------------------------------------------------ отрисовка

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		MenuBackground.INSTANCE.render(g, width, height, mouseX, mouseY);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		float age = (System.currentTimeMillis() - openedAt) / 1000f;
		float e = Anim.easeOutCubic(Math.min(1, age / 0.35f));
		kit.beginFrame(mouseX / s, mouseY / s, age > 0.2f);
		float prevAlpha = Ui.alpha();
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		Ui.setAlpha(e);
		try {
			float ch = Math.min(vh - 24, 320);
			float x = (vw - CW) / 2, y = (vh - ch) / 2 + (1 - e) * 10;
			renderCard(g, x, y, ch);
		} finally {
			g.pose().popMatrix();
			Ui.setAlpha(prevAlpha);
		}
	}

	private void renderCard(GuiGraphics g, float x, float y, float h) {
		Ui.shadow(g, x, y + 4, CW, h, 14, 18, 0x70000000);
		Ui.rect(g, x, y, CW, h, 14, 0xE00C0D13);
		Ui.outline(g, x, y, CW, h, 14, 1, Theme.BORDER);
		Ui.gradientH(g, x + 14, y, CW / 2 - 14, 1, 0.5f, Theme.first(0x00), Theme.first(0x90));
		Ui.gradientH(g, x + CW / 2, y, CW / 2 - 14, 1, 0.5f, Theme.second(0x90), Theme.second(0x00));

		// шапка: назад, заголовок
		boolean hb = kit.hover(x + 14, y + 14, 22, 22);
		float kb = kit.anim("acc-back", hb ? 1 : 0, 14);
		Ui.rect(g, x + 14, y + 14, 22, 22, 11, ColorUtil.lerp(0x0AFFFFFF, Theme.first(0x26), kb));
		Ui.outline(g, x + 14, y + 14, 22, 22, 11, 1, ColorUtil.lerp(0x12FFFFFF, Theme.first(0x70), kb));
		Ui.icon(g, Icons.CHEVRON_LEFT, x + 24.5f, y + 25, 6.5f, ColorUtil.lerp(Theme.TEXT_2, Theme.first(), kb));
		kit.hit(x + 14, y + 14, 22, 22, (b, mx, my) -> {
			if (b == 0) onClose();
		});
		Ui.text(g, SdfFont.BOLD, "Аккаунты", x + 44, y + 13, 12, Theme.TEXT);
		Ui.text(g, SdfFont.MEDIUM, "Ники для серверов без лицензии", x + 44, y + 28, 6.5f, Theme.TEXT_DIM);
		if (NickManager.isChanged()) resetButton(g, x + CW - 14, y + 15);
		Ui.rect(g, x + 14, y + 46, CW - 28, 1, 0, Theme.DIVIDER);

		// новый ник
		Ui.text(g, SdfFont.MEDIUM, "НОВЫЙ НИК", x + 16, y + 53, 5.5f, Theme.TEXT_DIM);
		float fy = y + 63, fh = 20, addW = 72, diceW = 22;
		float fw = CW - 28 - diceW - 4 - addW - 4;
		boolean bad = !nickText.isEmpty() && !NickManager.valid(nickText);
		field(g, nickInput, x + 14, fy, fw, fh, "Ник: латиница, цифры и _", Icons.USER, bad);
		iconButton(g, "acc-dice", Icons.RANDOM, x + 14 + fw + 4, fy, diceW, fh, () -> {
			nickText = NickManager.randomNick();
			nickInput.end();
			focus = nickInput;
		});
		kit.tip(x + 14 + fw + 4, fy, diceW, fh, "Случайный ник", "Придумать ник вроде Shadow_Fox42. Нажми «Добавить», чтобы войти под ним.");
		addButton(g, x + CW - 14 - addW, fy, addW, fh);

		// строка состояния
		String status;
		int statusColor;
		if (System.currentTimeMillis() < flashUntil) {
			status = flash;
			statusColor = flashOk ? Theme.first() : Theme.NEGATIVE;
		} else if (bad) {
			status = "Только латиница, цифры и _, от 3 до 16 символов";
			statusColor = Theme.NEGATIVE;
		} else {
			status = "Enter — добавить и войти. Сервер с лицензией пустит только под аккаунтом лаунчера.";
			statusColor = Theme.TEXT_DIM;
		}
		Ui.textRaw(g, SdfFont.MEDIUM, SdfFont.MEDIUM.ellipsize(status, 6, CW - 30), x + 15, y + 89, 6, statusColor);
		Ui.rect(g, x + 14, y + 102, CW - 28, 1, 0, Theme.DIVIDER);

		// список
		List<String> rows = rows();
		int saved = NickManager.accounts().size();
		float lw = Ui.text(g, SdfFont.BOLD, "Ники", x + 15, y + 111, 8, Theme.TEXT);
		Ui.textRaw(g, SdfFont.MEDIUM, "· " + (saved + 1), x + 15 + lw + 4, y + 112, 6.5f, Theme.TEXT_DIM);
		field(g, searchInput, x + CW - 14 - 112, y + 107, 112, 17, "Поиск", Icons.SEARCH, false);

		float lt = y + 132, lb = y + h - 26;
		listViewH = lb - lt;
		listContentH = rows.size() * (ROW_H + ROW_GAP) - ROW_GAP;
		scrollTarget = Math.max(0, Math.min(scrollTarget, Math.max(0, listContentH - listViewH)));
		scroll = kit.anim("acc-scroll", scrollTarget, 18);
		kit.pushClip(g, x + 8, lt - 2, CW - 16, listViewH + 4);
		float ry = lt - scroll;
		for (String name : rows) {
			if (ry + ROW_H > lt - 4 && ry < lb + 4) row(g, name, x + 14, ry, CW - 28);
			ry += ROW_H + ROW_GAP;
		}
		if (rows.isEmpty()) {
			Ui.textCentered(g, SdfFont.MEDIUM, "Ничего не нашлось", x + CW / 2, lt + 10, 7, Theme.TEXT_DIM);
		} else if (saved == 0 && searchText.isBlank()) {
			Ui.textCentered(g, SdfFont.MEDIUM, "Пока пусто — впиши ник сверху или брось кубик", x + CW / 2, ry + 6, 6.5f, Theme.TEXT_DIM);
		}
		kit.popClip(g);
		// полоса прокрутки
		if (listContentH > listViewH) {
			float th = Math.max(16, listViewH * listViewH / listContentH);
			float tyy = lt + (listViewH - th) * (scroll / (listContentH - listViewH));
			Ui.rect(g, x + CW - 9, tyy, 2, th, 1, 0x30FFFFFF);
		}

		Ui.textCentered(g, SdfFont.MEDIUM, "Клик — войти  ·  Ctrl+F — поиск  ·  Esc — назад", x + CW / 2, y + h - 17, 6, 0xFF5D6170);

		renderTooltip(g);
	}

	private void row(GuiGraphics g, String name, float x, float y, float w) {
		boolean launcher = name.equals(NickManager.accountName());
		boolean active = name.equals(NickManager.current());
		boolean hover = kit.hover(x, y, w, ROW_H);
		float k = kit.anim(new GuiKit.Key("acc-row", name), hover ? 1 : 0, 16);
		int bg = active ? Theme.first(0x16) : ColorUtil.lerp(0x07FFFFFF, 0x10FFFFFF, k);
		Ui.rect(g, x, y, w, ROW_H, 9, bg);
		Ui.outline(g, x, y, w, ROW_H, 9, 1, active ? Theme.first(0x70) : ColorUtil.lerp(0x0CFFFFFF, 0x1CFFFFFF, k));
		kit.hit(x, y, w, ROW_H, (b, mx, my) -> {
			if (b == 0 && !active) use(name);
		});

		MenuParts.face(g, name, x + 8, y + 5, 20);
		float nameMax = w - 36 - 70;
		Ui.textRaw(g, SdfFont.BOLD, SdfFont.BOLD.ellipsizeRaw(name, 7.5f, nameMax), x + 36, y + 6, 7.5f, Theme.TEXT);
		String sub;
		if (launcher) {
			long last = NickManager.originalLastUsed();
			sub = last > 0 ? Lang.tr("аккаунт лаунчера") + " · " + Lang.tr(MenuParts.ago(last)) : Lang.tr("аккаунт лаунчера");
		} else {
			NickManager.Account a = NickManager.find(name);
			sub = Lang.tr(MenuParts.ago(a != null ? a.lastUsed : 0));
		}
		Ui.textRaw(g, SdfFont.MEDIUM, SdfFont.MEDIUM.ellipsizeRaw(sub, 6, nameMax), x + 36, y + 17.5f, 6, Theme.TEXT_DIM);

		// справа: «сейчас», копировать, удалить
		float bx = x + w - 6;
		if (!launcher) {
			bx -= 18;
			boolean armed = name.equals(pendingDelete) && System.currentTimeMillis() < pendingDeleteUntil;
			smallButton(g, new GuiKit.Key("acc-del", name), Icons.TRASH, bx, y + 7, armed, () -> delete(name));
			kit.tip(bx, y + 7, 16, 16, armed ? "Нажми ещё раз" : "Удалить",
					armed ? "Второй клик удалит ник из списка." : "Убрать ник из списка. Нажми два раза — защита от случайного клика.");
		}
		bx -= 18;
		smallButton(g, new GuiKit.Key("acc-copy", name), Icons.COPY, bx, y + 7, false, () -> copy(name));
		kit.tip(bx, y + 7, 16, 16, "Копировать", "Скопировать ник в буфер обмена.");
		if (active) {
			String now = Lang.tr("сейчас");
			float cw = SdfFont.MEDIUM.rawWidth(now, 5.5f) + 10;
			bx -= cw + 6;
			Ui.rect(g, bx, y + 10.5f, cw, 9, 4.5f, Theme.first(0x30));
			Ui.textCenteredRaw(g, SdfFont.MEDIUM, now, bx + cw / 2, y + 12.25f, 5.5f, Theme.first());
		} else if (k > 0.01f) {
			Ui.icon(g, Icons.SIGN_IN, bx - 10, y + ROW_H / 2, 7, Theme.first(Math.round(0xC0 * k)));
		}
	}

	/** «Сбросить ник» справа в шапке (right — правый край): вернуть ник аккаунта лаунчера. */
	private void resetButton(GuiGraphics g, float right, float y) {
		float h = 20, tw = SdfFont.MEDIUM.width("Сбросить ник", 6.5f), w = tw + 26, x = right - w;
		lastResetX = x;
		lastResetY = y;
		boolean hover = kit.hover(x, y, w, h);
		float k = kit.anim("acc-reset", hover ? 1 : 0, 14);
		int tint = ColorUtil.lerp(Theme.TEXT_2, Theme.NEGATIVE, k);
		Ui.rect(g, x, y, w, h, 10, ColorUtil.lerp(0x0AFFFFFF, ColorUtil.withAlpha(Theme.NEGATIVE, 0x22), k));
		Ui.outline(g, x, y, w, h, 10, 1, ColorUtil.lerp(0x14FFFFFF, ColorUtil.withAlpha(Theme.NEGATIVE, 0x70), k));
		Ui.icon(g, Icons.UNDO, x + 11, y + h / 2, 6.5f, tint);
		Ui.text(g, SdfFont.MEDIUM, "Сбросить ник", x + 19, y + (h - 6.5f) / 2 + 0.25f, 6.5f, tint);
		kit.hit(x, y, w, h, (b, mx, my) -> {
			if (b == 0) resetNick();
		});
		kit.tip(x, y, w, h, "Сбросить ник", "Вернуть ник аккаунта лаунчера. Сохранённые ники останутся в списке.");
	}

	private float lastResetX = Float.NaN, lastResetY;

	void resetNick() {
		NickManager.reset();
		say("Аккаунт лаунчера: " + NickManager.accountName(), true);
	}

	private void smallButton(GuiGraphics g, GuiKit.Key key, int icon, float x, float y, boolean danger, Runnable action) {
		boolean hover = kit.hover(x, y, 16, 16);
		float k = kit.anim(key, hover ? 1 : 0, 16);
		int tint = danger ? Theme.NEGATIVE : Theme.first();
		Ui.rect(g, x, y, 16, 16, 5, danger ? ColorUtil.withAlpha(Theme.NEGATIVE, 0x30) : ColorUtil.lerp(0x00FFFFFF, ColorUtil.withAlpha(tint, 0x26), k));
		Ui.icon(g, icon, x + 8, y + 8, 6.5f, danger ? Theme.NEGATIVE : ColorUtil.lerp(Theme.TEXT_DIM, tint, k));
		kit.hit(x, y, 16, 16, (b, mx, my) -> {
			if (b == 0) action.run();
		});
	}

	private void iconButton(GuiGraphics g, String key, int icon, float x, float y, float w, float h, Runnable action) {
		boolean hover = kit.hover(x, y, w, h);
		float k = kit.anim(key, hover ? 1 : 0, 14);
		Ui.rect(g, x, y, w, h, 6, ColorUtil.lerp(0x0AFFFFFF, Theme.first(0x26), k));
		Ui.outline(g, x, y, w, h, 6, 1, ColorUtil.lerp(0x12FFFFFF, Theme.first(0x70), k));
		Ui.icon(g, icon, x + w / 2, y + h / 2, 7.5f, ColorUtil.lerp(Theme.TEXT_2, Theme.first(), k));
		kit.hit(x, y, w, h, (b, mx, my) -> {
			if (b == 0) action.run();
		});
	}

	private void addButton(GuiGraphics g, float x, float y, float w, float h) {
		boolean hover = kit.hover(x, y, w, h);
		float k = kit.anim("acc-add", hover ? 1 : 0, 14);
		Ui.shadow(g, x, y + 1, w, h, 6, 8, Theme.first(Math.round(0x20 + 0x30 * k)));
		Ui.gradientH(g, x, y, w, h, 6, Theme.first(), Theme.second());
		if (k > 0.01f) Ui.rect(g, x, y, w, h, 6, ColorUtil.withAlpha(0xFFFFFF, Math.round(0x22 * k)));
		float tw = SdfFont.BOLD.width("Добавить", 7);
		float cx = x + w / 2 - (tw + 11) / 2;
		Ui.icon(g, Icons.USER_PLUS, cx + 4, y + h / 2, 7, 0xFF0B0C10);
		Ui.text(g, SdfFont.BOLD, "Добавить", cx + 11, y + (h - 7) / 2 + 0.25f, 7, 0xFF0B0C10);
		kit.hit(x, y, w, h, (b, mx, my) -> {
			if (b == 0) addFromField();
		});
	}

	/** Поле ввода: текст игрока рисуем как есть (без перевода), каретка, прокрутка. */
	private void field(GuiGraphics g, TextInput in, float x, float y, float w, float h, String placeholder, int icon, boolean error) {
		boolean focused = focus == in;
		boolean hover = kit.hover(x, y, w, h);
		float k = kit.anim(new GuiKit.Key("acc-field", in.field), focused ? 1 : 0, 16);
		Ui.rect(g, x, y, w, h, 6, ColorUtil.lerp(hover ? 0x10FFFFFF : 0x0AFFFFFF, 0x14FFFFFF, k));
		int border = error ? ColorUtil.withAlpha(Theme.NEGATIVE, 0xA0) : ColorUtil.lerp(hover ? 0x1CFFFFFF : 0x12FFFFFF, Theme.first(0xA0), k);
		Ui.outline(g, x, y, w, h, 6, 1, border);
		Ui.icon(g, icon, x + 9, y + h / 2, 6, ColorUtil.lerp(Theme.TEXT_DIM, Theme.first(), k));
		float tx = x + 17, size = 7, ty = y + (h - size) / 2 + 0.25f;
		float area = x + w - 5 - tx;
		String text = in.text();
		if (text.isEmpty() && !focused) {
			Ui.textRaw(g, SdfFont.MEDIUM, SdfFont.MEDIUM.ellipsize(placeholder, size, area), tx, ty, size, 0xFF5D6170);
		} else {
			in.clampCursor();
			float caret = SdfFont.MEDIUM.rawWidth(text.substring(0, in.cursor), size);
			float full = SdfFont.MEDIUM.rawWidth(text, size);
			if (!focused) in.scroll = 0;
			if (caret - in.scroll > area - 1) in.scroll = caret - area + 1;
			if (caret - in.scroll < 0) in.scroll = caret;
			in.scroll = Math.max(0, Math.min(in.scroll, Math.max(0, full - area + 1)));
			kit.pushClip(g, tx - 1, y, area + 2, h);
			Ui.textRaw(g, SdfFont.MEDIUM, text, tx - in.scroll, ty, size, Theme.TEXT);
			kit.popClip(g);
			if (focused && (System.currentTimeMillis() - in.lastEdit) % 1000 < 550) {
				Ui.rect(g, tx + caret - in.scroll, y + 4, 0.8f, h - 8, 0, Theme.first());
			}
		}
		float textX = tx - in.scroll;
		kit.hit(x, y, w, h, (b, mx, my) -> {
			if (b != 0) return;
			focus = in;
			in.cursor = indexAt(in.text(), mx - textX, size);
			in.lastEdit = System.currentTimeMillis();
		});
	}

	private static int indexAt(String text, float rel, float size) {
		float prev = 0;
		for (int i = 1; i <= text.length(); i++) {
			float wi = SdfFont.MEDIUM.rawWidth(text.substring(0, i), size);
			if (wi >= rel) return rel - prev < wi - rel ? i - 1 : i;
			prev = wi;
		}
		return text.length();
	}

	private void renderTooltip(GuiGraphics g) {
		GuiKit.Tip tip = kit.hoveredTip();
		if (tip == null) return;
		List<String> lines = SdfFont.MEDIUM.wrap(tip.body(), 6.5f, 140);
		float tw = 154, th = 18 + lines.size() * 9;
		float tx = Math.min(kit.mx + 8, vw - tw - 4), ty = Math.min(kit.my + 12, vh - th - 4);
		Ui.rect(g, tx, ty, tw, th, 7, 0xF20E0F15);
		Ui.outline(g, tx, ty, tw, th, 7, 1, Theme.BORDER);
		Ui.text(g, SdfFont.BOLD, tip.title(), tx + 7, ty + 5, 7, Theme.TEXT);
		float ly = ty + 15;
		for (String l : lines) {
			Ui.textRaw(g, SdfFont.MEDIUM, l, tx + 7, ly, 6.5f, Theme.TEXT_2);
			ly += 9;
		}
	}

	// ------------------------------------------------------------------ ввод

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		float mx = (float) event.x() / s, my = (float) event.y() / s;
		focus = null; // клик по полю поставит фокус заново
		GuiKit.Hit hit = kit.find(mx, my);
		if (hit != null) {
			hit.click().on(event.button(), mx, my);
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scrollTarget = Math.max(0, Math.min(Math.max(0, listContentH - listViewH), scrollTarget - (float) scrollY * 24));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		boolean ctrl = event.hasControlDown();
		if (focus != null) {
			switch (key) {
				case GLFW.GLFW_KEY_ESCAPE -> focus = null;
				case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
					if (focus == nickInput) addFromField();
					else focus = null;
				}
				case GLFW.GLFW_KEY_TAB -> focus = focus == nickInput ? searchInput : nickInput;
				case GLFW.GLFW_KEY_BACKSPACE -> focus.backspace(ctrl);
				case GLFW.GLFW_KEY_DELETE -> focus.delete(ctrl);
				case GLFW.GLFW_KEY_LEFT -> focus.move(-1, ctrl);
				case GLFW.GLFW_KEY_RIGHT -> focus.move(1, ctrl);
				case GLFW.GLFW_KEY_HOME -> focus.home();
				case GLFW.GLFW_KEY_END -> focus.end();
				default -> {
					if (event.isPaste()) focus.paste(minecraft.keyboardHandler.getClipboard().replaceAll("[\\r\\n\\t]", " ").trim());
				}
			}
			if (focus == searchInput) scrollTarget = 0;
			return true;
		}
		if (key == GLFW.GLFW_KEY_F && ctrl) {
			focus = searchInput;
			searchInput.end();
			return true;
		}
		if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
			addFromField();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (!event.isAllowedChatCharacter()) return false;
		if (focus == null) {
			// печатать можно сразу — буквы идут в поле нового ника
			int cp = event.codepoint();
			if (cp == ' ') return false;
			focus = nickInput;
			nickInput.end();
		}
		focus.insert(event.codepointAsString());
		if (focus == searchInput) scrollTarget = 0;
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ------------------------------------------------------------------ геометрия (для теста), координаты GUI

	private float cardX() {
		return (vw - CW) / 2;
	}

	private float cardY() {
		return (vh - Math.min(vh - 24, 320)) / 2;
	}

	float[] diceCenter() {
		float fw = CW - 28 - 22 - 4 - 72 - 4;
		return new float[]{(cardX() + 14 + fw + 4 + 11) * s, (cardY() + 73) * s};
	}

	float[] searchCenter() {
		return new float[]{(cardX() + CW - 14 - 56) * s, (cardY() + 115.5f) * s};
	}

	float[] rowCenter(int i) {
		return new float[]{(cardX() + 120) * s, (cardY() + 132 + i * (ROW_H + ROW_GAP) + ROW_H / 2 - scroll) * s};
	}

	float[] trashCenter(int i) {
		return new float[]{(cardX() + CW - 14 - 16) * s, (cardY() + 132 + i * (ROW_H + ROW_GAP) + 15 - scroll) * s};
	}

	/** Центр кнопки «Сбросить ник» (NaN — её нет: ник не менялся). */
	float[] resetCenter() {
		return new float[]{(lastResetX + 30) * s, (lastResetY + 10) * s};
	}

	List<String> rowNames() {
		return rows();
	}

	String nickField() {
		return nickText;
	}

	String searchField() {
		return searchText;
	}
}
