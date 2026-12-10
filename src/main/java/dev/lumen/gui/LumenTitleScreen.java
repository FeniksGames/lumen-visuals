package dev.lumen.gui;

import dev.lumen.platform.Platform;
import dev.lumen.i18n.Lang;
import dev.lumen.render.ui.Anim;
import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.NickManager;
import dev.lumen.util.Theme;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Главное меню Lumen вместо ванильного: стеклянная панель слева (лого, разделы, карточка ника,
 * выход), справа часы и «Что нового», на фоне — {@link MenuBackground}.
 *
 * <p>Наследник {@link TitleScreen}: игра и тестовый раннер Fabric узнают главное меню по
 * {@code instanceof TitleScreen}. Ванильную раскладку не строим ({@link #init} свой).
 */
public final class LumenTitleScreen extends TitleScreen {
	private static final float PANEL_W = 176, BTN_H = 26, BTN_GAP = 4;
	private static final List<String> NEWS = List.of(
			"Своё главное меню и аккаунты: ники в один клик",
			"Зум на C — колесом ближе или дальше",
			"FullBright — светло ночью и в пещерах",
			"Ивенты FT и Прайм: стрелка, время пути, тревога",
			"Счётчик предметов и обводка блока",
			"Язык меню: русский, украинский, английский");

	private record Entry(int icon, String label, Runnable action) {
	}

	private final GuiKit kit = new GuiKit();
	private long openedAt;
	private float s = 1, vw, vh;

	public LumenTitleScreen() {
		super(false);
	}

	@Override
	protected void init() {
		openedAt = System.currentTimeMillis();
		NickManager.applySaved();
		s = MenuParts.scaleFor(height);
		vw = width / s;
		vh = height / s;
	}

	// ванильные Realms-уведомления и прочее TitleScreen нам не нужны
	@Override
	public void tick() {
	}

	@Override
	public void added() {
	}

	@Override
	public void removed() {
	}

	private List<Entry> entries() {
		return List.of(
				new Entry(Icons.GAMEPAD, "Одиночная игра", () -> minecraft.setScreen(new SelectWorldScreen(this))),
				new Entry(Icons.SERVER, "Сетевая игра", () -> minecraft.setScreen(minecraft.options.skipMultiplayerWarning
						? new JoinMultiplayerScreen(this) : new SafetyScreen(this))),
				new Entry(Icons.USERS, "Аккаунты", () -> minecraft.setScreen(new AccountsScreen(this))),
				new Entry(Icons.COG, "Настройки", () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options))),
				new Entry(Icons.LANGUAGE, "Язык", () -> minecraft.setScreen(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager()))));
	}

	// ------------------------------------------------------------------ отрисовка

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		MenuBackground.INSTANCE.render(g, width, height, mouseX, mouseY);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		float age = (System.currentTimeMillis() - openedAt) / 1000f;
		float mx = mouseX / s, my = mouseY / s;
		kit.beginFrame(mx, my, age > 0.25f);
		float prevAlpha = Ui.alpha();
		g.pose().pushMatrix();
		g.pose().scale(s, s);
		try {
			renderPanel(g, age);
			renderRight(g, age);
		} finally {
			g.pose().popMatrix();
			Ui.setAlpha(prevAlpha);
		}
	}

	private static float appear(float age, float delay) {
		return Anim.easeOutCubic(Math.max(0, Math.min(1, (age - delay) / 0.45f)));
	}

	private void renderPanel(GuiGraphics g, float age) {
		float e = appear(age, 0);
		float x = 12 - (1 - e) * 24, y = 12, w = PANEL_W, h = vh - 24;
		Ui.setAlpha(e);
		Ui.shadow(g, x, y + 4, w, h, 14, 18, 0x70000000);
		Ui.rect(g, x, y, w, h, 14, 0xD80C0D13);
		Ui.outline(g, x, y, w, h, 14, 1, Theme.BORDER);
		// тонкий градиент темы по верхнему краю
		Ui.gradientH(g, x + 14, y, w - 28, 1, 0.5f, Theme.first(0x00), Theme.first(0x90));
		Ui.gradientH(g, x + w / 2, y, w / 2 - 14, 1, 0.5f, Theme.second(0x90), Theme.second(0x00));

		// лого
		float lx = x + 14, ly = y + 16;
		Ui.shadow(g, lx, ly + 2, 30, 30, 9, 12, Theme.first(0x50));
		Ui.gradientH(g, lx, ly, 30, 30, 9, Theme.first(), Theme.second());
		Ui.icon(g, Icons.BOLT, lx + 15, ly + 15, 14, 0xFF0B0C10);
		Ui.text(g, SdfFont.BOLD, "Lumen", lx + 38, ly + 3, 14, Ui.Paint.gradient(Theme.first(), Theme.second()));
		Ui.text(g, SdfFont.MEDIUM, "visuals " + Platform.version(), lx + 38, ly + 19, 6.5f, Theme.TEXT_DIM);

		// разделы
		Ui.text(g, SdfFont.MEDIUM, "МЕНЮ", x + 16, y + 64, 5.5f, Theme.TEXT_DIM);
		List<Entry> list = entries();
		float by = y + 76;
		for (int i = 0; i < list.size(); i++) {
			Entry en = list.get(i);
			float be = appear(age, 0.08f + i * 0.05f);
			Ui.setAlpha(e * be);
			menuButton(g, en, i, x + 8 - (1 - be) * 10, by, w - 16);
			by += BTN_H + BTN_GAP;
		}
		Ui.setAlpha(e);

		// низ: карточка ника и выход
		float qh = 24, qy = y + h - 10 - qh;
		float cardH = 40, cy = qy - 8 - cardH;
		if (cy > by + 4) {
			Ui.rect(g, x + 14, cy - 8, w - 28, 1, 0, Theme.DIVIDER);
			accountCard(g, x + 10, cy, w - 20, cardH);
		}
		quitButton(g, x + 10, qy, w - 20, qh);
	}

	private void menuButton(GuiGraphics g, Entry en, int i, float x, float y, float w) {
		boolean hover = kit.hover(x, y, w, BTN_H);
		float k = kit.anim(new GuiKit.Key("title-btn", i), hover ? 1 : 0, 14);
		Ui.rect(g, x, y, w, BTN_H, 8, ColorUtil.lerp(0x00FFFFFF, 0x0EFFFFFF, k));
		if (k > 0.01f) {
			Ui.gradientH(g, x, y, w * 0.8f, BTN_H, 8, Theme.first(Math.round(0x2A * k)), Theme.first(0x00));
			Ui.rect(g, x + 1, y + 7, 2.5f, BTN_H - 14, 1.25f, Theme.first(Math.round(0xFF * k)));
		}
		Ui.icon(g, en.icon(), x + 16, y + BTN_H / 2, 8.5f, ColorUtil.lerp(Theme.TEXT_DIM, Theme.first(), k));
		Ui.text(g, SdfFont.MEDIUM, en.label(), x + 30 + 2 * k, y + 9.25f, 7.5f, ColorUtil.lerp(Theme.TEXT_2, Theme.TEXT, k));
		if (k > 0.01f) Ui.icon(g, Icons.CHEVRON_RIGHT, x + w - 12 + 2 * (1 - k), y + BTN_H / 2, 5.5f, Theme.first(Math.round(0xC0 * k)));
		kit.hit(x, y, w, BTN_H, (b, mx, my) -> {
			if (b == 0) en.action().run();
		});
	}

	private void accountCard(GuiGraphics g, float x, float y, float w, float h) {
		boolean hover = kit.hover(x, y, w, h);
		float k = kit.anim("title-account", hover ? 1 : 0, 14);
		Ui.rect(g, x, y, w, h, 10, ColorUtil.lerp(0x0AFFFFFF, 0x12FFFFFF, k));
		Ui.outline(g, x, y, w, h, 10, 1, ColorUtil.lerp(Theme.BORDER, Theme.first(0x70), k));
		String nick = NickManager.current();
		MenuParts.face(g, nick, x + 9, y + 9, 22);
		Ui.textRaw(g, SdfFont.BOLD, SdfFont.BOLD.ellipsizeRaw(nick, 7.5f, w - 60), x + 39, y + 10, 7.5f, Theme.TEXT);
		boolean offline = NickManager.isChanged();
		Ui.circle(g, x + 41.5f, y + 27, 2, offline ? Theme.first() : 0xFF45E08A);
		Ui.text(g, SdfFont.MEDIUM, offline ? "офлайн-ник" : "аккаунт лаунчера", x + 46, y + 24, 6, Theme.TEXT_DIM);
		kit.hit(x, y, w, h, (b, mx, my) -> {
			if (b == 0) minecraft.setScreen(new AccountsScreen(this));
		});
		kit.tip(x, y, w, h, "Аккаунты", "Сменить ник для серверов без лицензии или вернуть аккаунт лаунчера.");
		if (offline) {
			// сброс ника прямо с карточки: вернуть аккаунт лаунчера (зона поверх карточки)
			float bx = x + w - 24, by = y + h / 2 - 9;
			boolean hb = kit.hover(bx, by, 18, 18);
			float kb = kit.anim("title-reset", hb ? 1 : 0, 14);
			Ui.rect(g, bx, by, 18, 18, 6, ColorUtil.lerp(0x0AFFFFFF, ColorUtil.withAlpha(Theme.NEGATIVE, 0x26), kb));
			Ui.icon(g, Icons.UNDO, bx + 9, by + 9, 6.5f, ColorUtil.lerp(Theme.TEXT_DIM, Theme.NEGATIVE, kb));
			kit.hit(bx, by, 18, 18, (b, mx, my) -> {
				if (b == 0) NickManager.reset();
			});
			kit.tip(bx, by, 18, 18, "Сбросить ник", "Вернуть ник аккаунта лаунчера. Сохранённые ники останутся в списке.");
		} else {
			Ui.icon(g, Icons.USERS, x + w - 14, y + h / 2, 7, ColorUtil.lerp(Theme.TEXT_DIM, Theme.first(), k));
		}
	}

	private void quitButton(GuiGraphics g, float x, float y, float w, float h) {
		boolean hover = kit.hover(x, y, w, h);
		float k = kit.anim("title-quit", hover ? 1 : 0, 14);
		Ui.rect(g, x, y, w, h, 8, ColorUtil.lerp(0x08FFFFFF, ColorUtil.withAlpha(Theme.NEGATIVE, 0x24), k));
		Ui.outline(g, x, y, w, h, 8, 1, ColorUtil.lerp(0x10FFFFFF, ColorUtil.withAlpha(Theme.NEGATIVE, 0x70), k));
		float tw = SdfFont.MEDIUM.width("Выход", 7);
		float cx = x + w / 2 - (tw + 12) / 2;
		int c = ColorUtil.lerp(Theme.TEXT_2, Theme.NEGATIVE, k);
		Ui.icon(g, Icons.POWER_OFF, cx + 4, y + h / 2, 7, c);
		Ui.text(g, SdfFont.MEDIUM, "Выход", cx + 12, y + 8.5f, 7, c);
		kit.hit(x, y, w, h, (b, mx, my) -> {
			if (b == 0) minecraft.stop();
		});
	}

	private void renderRight(GuiGraphics g, float age) {
		float e = appear(age, 0.15f);
		Ui.setAlpha(e);
		float right = vw - 18;

		// часы и дата — на языке меню
		LocalDateTime now = LocalDateTime.now();
		String time = now.format(DateTimeFormatter.ofPattern("HH:mm"));
		Locale loc = switch (Lang.active()) {
			case UK -> Locale.forLanguageTag("uk");
			case EN -> Locale.ENGLISH;
			default -> Locale.forLanguageTag("ru");
		};
		String date = now.format(DateTimeFormatter.ofPattern(Lang.active() == Lang.Code.EN ? "EEEE, MMMM d" : "EEEE, d MMMM", loc));
		float ty = 18 - (1 - e) * 8;
		float tw = SdfFont.BOLD.rawWidth(time, 30);
		Ui.textRaw(g, SdfFont.BOLD, time, right - tw, ty, 30, Theme.TEXT);
		float dw = SdfFont.MEDIUM.rawWidth(date, 8);
		Ui.textRaw(g, SdfFont.MEDIUM, date, right - dw, ty + 34, 8, Theme.TEXT_2);
		String hello = Lang.tr("С возвращением,") + " ";
		String nick = NickManager.current();
		float hw = SdfFont.MEDIUM.rawWidth(hello, 7) + SdfFont.BOLD.rawWidth(nick, 7);
		Ui.textRaw(g, SdfFont.MEDIUM, hello, right - hw, ty + 48, 7, Theme.TEXT_DIM);
		Ui.text(g, SdfFont.BOLD, nick, right - SdfFont.BOLD.rawWidth(nick, 7), ty + 48, 7, Ui.Paint.gradient(Theme.first(), Theme.second()));

		// «Что нового»
		float cw = 206, rowH = 12;
		float ch = 30 + NEWS.size() * rowH + 6;
		float cx = right - cw, cy = vh - 26 - ch + (1 - e) * 10;
		if (cx > 12 + PANEL_W + 16 && cy > ty + 64) {
			Ui.shadow(g, cx, cy + 3, cw, ch, 12, 14, 0x60000000);
			Ui.rect(g, cx, cy, cw, ch, 12, 0xC80C0D13);
			Ui.outline(g, cx, cy, cw, ch, 12, 1, Theme.BORDER);
			Ui.icon(g, Icons.NEWSPAPER, cx + 16, cy + 15, 7.5f, Theme.first());
			Ui.text(g, SdfFont.BOLD, "Что нового", cx + 26, cy + 10.5f, 8, Theme.TEXT);
			Ui.textRight(g, SdfFont.MEDIUM, "v" + Platform.version(), cx + cw - 12, cy + 11.5f, 6, Theme.TEXT_DIM);
			float iy = cy + 28;
			for (int i = 0; i < NEWS.size(); i++) {
				Ui.circle(g, cx + 16, iy + 4.5f, 1.6f, Theme.gradient(i * 0.18, 255));
				String line = SdfFont.MEDIUM.ellipsize(NEWS.get(i), 6.5f, cw - 36);
				Ui.textRaw(g, SdfFont.MEDIUM, line, cx + 24, iy + 1.25f, 6.5f, Theme.TEXT_2);
				iy += rowH;
			}
		}
		String ver = "Minecraft " + SharedConstants.getCurrentVersion().name() + " · " + Platform.loader();
		Ui.textRight(g, SdfFont.MEDIUM, ver, right, vh - 16, 6, 0xFF5D6170);

		// подсказка под курсором (карточка аккаунта)
		GuiKit.Tip tip = kit.hoveredTip();
		if (tip != null && age > 0.6f) {
			float tx = Math.min(kit.mx + 8, vw - 160), tyy = kit.my + 10;
			List<String> lines = SdfFont.MEDIUM.wrap(tip.body(), 6.5f, 140);
			float th = 18 + lines.size() * 9;
			Ui.rect(g, tx, tyy, 152, th, 7, 0xF20E0F15);
			Ui.outline(g, tx, tyy, 152, th, 7, 1, Theme.BORDER);
			Ui.text(g, SdfFont.BOLD, tip.title(), tx + 7, tyy + 5, 7, Theme.TEXT);
			float ly = tyy + 15;
			for (String l : lines) {
				Ui.textRaw(g, SdfFont.MEDIUM, l, tx + 7, ly, 6.5f, Theme.TEXT_2);
				ly += 9;
			}
		}
	}

	// ------------------------------------------------------------------ ввод

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if ((System.currentTimeMillis() - openedAt) < 250) return true; // не ловим клик, которым закрыли прошлый экран
		float mx = (float) event.x() / s, my = (float) event.y() / s;
		GuiKit.Hit hit = kit.find(mx, my);
		if (hit != null) {
			hit.click().on(event.button(), mx, my);
			return true;
		}
		return false;
	}

	/** Центр кнопки раздела i в координатах GUI (для теста). */
	float[] buttonCenter(int i) {
		return new float[]{(12 + 8 + (PANEL_W - 16) / 2) * s, (12 + 76 + i * (BTN_H + BTN_GAP) + BTN_H / 2) * s};
	}
}
