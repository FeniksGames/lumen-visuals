package dev.lumen.gui;

import dev.lumen.config.ConfigManager;
import dev.lumen.hud.HudElement;
import dev.lumen.hud.HudManager;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.client.ClickGuiModule;
import dev.lumen.render.ui.Anim;
import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.setting.Bindable;
import dev.lumen.setting.ColorSetting;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Меню: одно окно с боковой панелью категорий и карточками модулей в две колонки.
 * ЛКМ по карточке — вкл/выкл, ПКМ или стрелка — настройки, СКМ — бинд.
 * Поиск — просто начни печатать. Редактор HUD — кнопка в боковой панели.
 */
public class ClickGuiScreen extends Screen {
	// размеры окна при масштабе 1 (GUI-пиксели); на маленьком экране окно уменьшается
	private static final float W = 476, H = 300;
	private static final float SIDEBAR = 122;
	private static final float RADIUS = 12;
	private static final float CONTENT_TOP = 46;
	private static final float GAP = 8;
	/** Вкладки боковой панели: категории и «Конфиги». */
	static final float TAB_H = 20, TAB_GAP = 2;

	// состояние, которое живёт между открытиями меню
	static Category selected = Category.COMBAT;
	static final Set<Module> EXPANDED = new HashSet<>();
	private static final Set<ColorSetting> COLOR_OPEN = new HashSet<>();
	private static final Map<Category, Float> SCROLL = new EnumMap<>(Category.class);
	/** Открыта вкладка «Конфиги» (вместо категории). */
	static boolean configsPage;
	private static float configsScroll;

	final GuiKit kit = new GuiKit();
	private final ModuleCard cards = new ModuleCard(kit, this);
	private final ConfigsPage configs = new ConfigsPage(kit, this, cards);
	private final Anim open = new Anim(0);
	private final Anim scrollAnim = new Anim(0);
	private final Anim hudMode = new Anim(0);
	private final Map<ColorSetting, Float> rememberedHue = new HashMap<>();

	float originX, originY, scale = 1;
	private boolean closing;
	String search = "";
	/**
	 * Поиск ловит буквы только после клика по нему (или Ctrl+F). Каждое открытие меню —
	 * новый экран, так что поиск снова выключен и случайные клавиши в него не попадут.
	 */
	boolean searchFocused;
	private Bindable binding;
	/** Поле ввода с фокусом: туда идут буквы вместо поиска. */
	private TextInput focus;
	private GuiKit.Hit dragging;
	private Object draggingTarget;
	private boolean hudEditor;
	private HudElement draggingHud;
	private float hudOffX, hudOffY;
	private float snapX = Float.NaN, snapY = Float.NaN;
	private float contentHeight;

	public ClickGuiScreen() {
		super(Component.literal("Lumen"));
	}

	private static ClickGuiModule cfg() {
		return ModuleManager.get(ClickGuiModule.class);
	}

	/** HUD-редактор открыт: тогда HUD рисует само меню (с рамками), а не HudManager. */
	public static boolean isHudEditing() {
		return mcScreen() instanceof ClickGuiScreen s && s.hudEditor;
	}

	private static Screen mcScreen() {
		return net.minecraft.client.Minecraft.getInstance().screen;
	}

	@Override
	protected void init() {
		closing = false;
		cfg().syncPreset();
		scrollAnim.set(SCROLL.getOrDefault(selected, 0f));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ------------------------------------------------------------------ закрытие с анимацией

	@Override
	public void onClose() {
		if (hudEditor) {
			setHudEditor(false);
			return;
		}
		if (!closing) {
			closing = true;
			binding = null;
			focus = null;
		}
	}

	@Override
	public void tick() {
		if (closing && open.get() < 0.05f) {
			ConfigManager.save();
			super.onClose();
		}
	}

	@Override
	public void removed() {
		ConfigManager.save();
		super.removed();
	}

	// ------------------------------------------------------------------ состояние для карточек

	boolean isExpanded(Module m) {
		return EXPANDED.contains(m);
	}

	void toggleExpanded(Module m) {
		if (!EXPANDED.remove(m)) EXPANDED.add(m);
	}

	boolean isColorOpen(ColorSetting cs) {
		return COLOR_OPEN.contains(cs);
	}

	void toggleColor(ColorSetting cs) {
		if (!COLOR_OPEN.remove(cs)) COLOR_OPEN.add(cs);
	}

	Bindable binding() {
		return binding;
	}

	void startBinding(Bindable b) {
		binding = b;
		focus = null;
	}

	// ------------------------------------------------------------------ поля ввода

	/** Поле с фокусом, если это оно (по владельцу и имени), иначе null. */
	TextInput focused(TextInput in) {
		return in.same(focus) ? focus : null;
	}

	void focus(TextInput in) {
		focus = in;
		searchFocused = false;
		binding = null;
	}

	/** Владельца поля удалили (строку бинда, метку) — фокус снимаем. */
	void dropFocus(Object owner) {
		if (focus != null && focus.owner == owner) focus = null;
	}

	private void focusNext(boolean forward) {
		List<TextInput> fields = kit.fields;
		int i = -1;
		for (int k = 0; k < fields.size(); k++) if (fields.get(k).same(focus)) i = k;
		if (i < 0 || fields.size() < 2) return;
		TextInput next = fields.get((i + (forward ? 1 : -1) + fields.size()) % fields.size());
		next.end();
		focus = next;
	}

	void cancelBinding() {
		binding = null;
	}

	void markDragging(Object target) {
		draggingTarget = target;
	}

	boolean isDraggingTarget(Object target) {
		return dragging != null && draggingTarget == target;
	}

	float rememberHue(ColorSetting cs, float[] hsb) {
		// пока тон известен (цвет не серый) — запоминаем его
		if (hsb[1] > 0.02f && hsb[2] > 0.02f) rememberedHue.put(cs, hsb[0]);
		return rememberedHue.getOrDefault(cs, hsb[0]);
	}

	void setRememberedHue(ColorSetting cs, float h) {
		rememberedHue.put(cs, h);
	}

	// ------------------------------------------------------------------ отрисовка

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
		float k = open.get();
		float menu = k * (1 - hudMode.get());
		// размытие можно включить лишь раз за кадр и нельзя «плавно» — включаем, пока окно видно
		if (cfg().blur.isOn() && !hudEditor && !closing && minecraft.options.getMenuBackgroundBlurriness() >= 1) {
			g.blurBeforeThisStratum();
		}
		Ui.rect(g, 0, 0, width, height, 0, ColorUtil.withAlpha(0x05060A, Math.round(0x70 * menu)));
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		float k = open.update(closing ? 0 : 1, closing ? 22 : 14);
		float hud = hudMode.update(hudEditor ? 1 : 0, 14);
		layout();

		if (hud > 0.01f) renderHudEditor(g, mouseX, mouseY, hud);

		// окно: прозрачность и лёгкий «наезд» масштаба при открытии и в редактор HUD
		float visible = k * (1 - hud);
		float ease = Anim.easeOutCubic(visible);
		float s = scale * (0.94f + 0.06f * ease);
		float ox = originX + W * (scale - s) / 2, oy = originY + H * (scale - s) / 2 + (1 - ease) * 6;
		float mx = (mouseX - ox) / s, my = (mouseY - oy) / s;
		kit.beginFrame(mx, my, visible > 0.95f && !closing && dragging == null);
		if (visible < 0.01f) {
			kit.hits.clear();
			return;
		}

		Ui.setAlpha(visible);
		g.pose().pushMatrix();
		g.pose().translate(ox, oy);
		g.pose().scale(s, s);

		renderWindow(g);
		renderSidebar(g);
		renderContent(g);

		g.pose().popMatrix();
		renderHint(g, ox, oy, s);
		Ui.setAlpha(1f);
		renderTooltip(g, mouseX, mouseY, visible);
	}

	// ------------------------------------------------------------------ подсказки

	private final Anim tipAnim = new Anim(0);
	private String tipKey;
	private long tipSince;

	/** Подсказка появляется, если курсор задержался на месте ~0.45 с; уходишь — сразу пропадает. */
	private void renderTooltip(GuiGraphics g, int mouseX, int mouseY, float visible) {
		boolean allowed = cfg().tooltips.isOn() && visible > 0.95f && binding == null && dragging == null && !hudEditor;
		GuiKit.Tip tip = allowed ? kit.hoveredTip() : null;
		String key = tip == null ? null : tip.title() + "\n" + tip.body();
		long now = System.currentTimeMillis();
		if (!java.util.Objects.equals(key, tipKey)) {
			tipKey = key;
			tipSince = now;
			tipAnim.set(0);
		}
		if (tip == null) return;
		float a = tipAnim.update(now - tipSince > 450 ? 1 : 0, 18);
		if (a < 0.01f) return;

		float pad = 7, size = 6.5f, lineH = 9, maxW = 180;
		List<String> lines = SdfFont.MEDIUM.wrap(tip.body(), size, maxW - pad * 2);
		float tw = SdfFont.BOLD.width(tip.title(), 7) + 6;
		for (String l : lines) tw = Math.max(tw, SdfFont.MEDIUM.rawWidth(l, size)); // строки уже переведены
		tw += pad * 2;
		float th = pad + 10 + lines.size() * lineH + pad - 2;
		// справа-снизу от курсора; не влезает — с другой стороны
		float x = mouseX + 10, y = mouseY + 12;
		if (x + tw > width - 4) x = mouseX - tw - 6;
		if (y + th > height - 4) y = mouseY - th - 6;
		x = Math.max(4, x);
		y = Math.max(4, y);
		y += (1 - a) * 3;

		g.nextStratum(); // поверх всего меню
		Ui.setAlpha(a);
		Ui.shadow(g, x, y + 2, tw, th, 7, 10, 0x70000000);
		Ui.rect(g, x, y, tw, th, 7, 0xF4111219);
		Ui.outline(g, x, y, tw, th, 7, 1, Theme.first(0x45));
		Ui.rect(g, x + pad, y + pad + 0.5f, 1.5f, 7.5f, 0.75f, Theme.first());
		Ui.text(g, SdfFont.BOLD, tip.title(), x + pad + 5, y + pad, 7, Theme.TEXT);
		for (int i = 0; i < lines.size(); i++) {
			Ui.textRaw(g, SdfFont.MEDIUM, lines.get(i), x + pad, y + pad + 11 + i * lineH, size, Theme.TEXT_2);
		}
		Ui.setAlpha(1f);
	}

	private void layout() {
		float fit = Math.min((width - 16) / W, (height - 30) / H);
		scale = Math.max(0.4f, Math.min(cfg().guiScale.getFloat(), fit));
		originX = (width - W * scale) / 2;
		originY = (height - H * scale) / 2 - 6;
	}

	private void renderWindow(GuiGraphics g) {
		Ui.shadow(g, 0, 6, W, H, RADIUS, 22, 0xA0000000);
		Ui.rect(g, 0, 0, W, H, RADIUS, Theme.WINDOW);
		// еле заметное свечение темы в левом верхнем углу
		Ui.rect4(g, 0, 0, W * 0.6f, H * 0.5f, RADIUS, 0, 0, 0,
				Theme.first(0x12), 0x00000000, 0x00000000, 0x00000000);
		Ui.outline(g, 0, 0, W, H, RADIUS, 1, Theme.BORDER);
	}

	// ------------------------------------------------------------------ боковая панель

	private void renderSidebar(GuiGraphics g) {
		float x = 8, y = 8, w = SIDEBAR - 8, h = H - 16;
		Ui.rect(g, x, y, w, h, 9, 0x08FFFFFF);
		Ui.outline(g, x, y, w, h, 9, 1, 0x0AFFFFFF);

		// логотип
		float lx = x + 10, ly = y + 10;
		Ui.shadow(g, lx, ly, 20, 20, 6, 8, Theme.first(0x50));
		Ui.rect4(g, lx, ly, 20, 20, 6, 6, 6, 6, Theme.first(), Theme.gradient(0.25), Theme.second(), Theme.gradient(0.75));
		Ui.icon(g, Icons.BOLT, lx + 10, ly + 10, 11, 0xFFFFFFFF);
		Ui.text(g, SdfFont.BOLD, "Lumen", lx + 27, ly + 1, 11, Ui.Paint.gradient(Theme.first(), Theme.second()));
		Ui.text(g, SdfFont.MEDIUM, "visuals " + version(), lx + 27.5f, ly + 13, 6, Theme.TEXT_DIM);

		// категории
		Ui.text(g, SdfFont.BOLD, "КАТЕГОРИИ", x + 10, y + 44, 5.5f, 0xFF5D6170);
		float ty = y + 54, th = TAB_H, tg = TAB_GAP;
		Category[] cats = Category.values();
		int index = 0;
		for (int i = 0; i < cats.length; i++) if (cats[i] == selected && search.isEmpty()) index = i;
		if (configsPage) index = cats.length;
		float pillY = kit.anim("tabPill", ty + index * (th + tg), 16);
		float pillA = kit.anim("tabPillA", search.isEmpty() ? 1 : 0, 14);
		if (pillA > 0.01f) {
			Ui.gradientH(g, x + 5, pillY, w - 10, th, 7, Theme.first(Math.round(0x34 * pillA)), Theme.second(Math.round(0x0C * pillA)));
			Ui.outline(g, x + 5, pillY, w - 10, th, 7, 1, Theme.first(Math.round(0x48 * pillA)));
			Ui.rect(g, x + 5, pillY + 6, 2, th - 12, 1, Theme.first(Math.round(255 * pillA)));
		}
		for (Category c : cats) {
			boolean active = c == selected && search.isEmpty() && !configsPage;
			boolean hover = kit.hover(x + 5, ty, w - 10, th);
			float a = kit.anim(new GuiKit.Key("tab", c), active ? 1 : hover ? 0.5f : 0, 14);
			if (hover && !active) Ui.rect(g, x + 5, ty, w - 10, th, 7, 0x0AFFFFFF);
			Ui.icon(g, categoryIcon(c), x + 18, ty + th / 2, 8.5f, ColorUtil.lerp(Theme.TEXT_DIM, Theme.first(), a));
			Ui.text(g, SdfFont.MEDIUM, c.getTitle(), x + 28, ty + th / 2 - 3.75f, 7.5f, ColorUtil.lerp(Theme.TEXT_DIM, Theme.TEXT, a));
			// счётчик включённых
			int on = 0;
			for (Module m : ModuleManager.byCategory(c)) if (m.isEnabled() && m.isToggleable()) on++;
			if (on > 0) {
				String n = String.valueOf(on);
				float nw = Math.max(11, SdfFont.MEDIUM.width(n, 5.5f) + 6);
				Ui.rect(g, x + w - 10 - nw, ty + th / 2 - 5, nw, 10, 5, active ? Theme.first(0x40) : 0x10FFFFFF);
				Ui.textCentered(g, SdfFont.MEDIUM, n, x + w - 10 - nw / 2, ty + th / 2 - 2.75f, 5.5f, active ? Theme.TEXT : Theme.TEXT_DIM);
			}
			final Category cat = c;
			kit.hit(x + 5, ty, w - 10, th, (b, mx, my) -> selectCategory(cat));
			ty += th + tg;
		}
		// вкладка «Конфиги» — последней, тем же видом
		{
			boolean active = configsPage && search.isEmpty();
			boolean hover = kit.hover(x + 5, ty, w - 10, th);
			float a = kit.anim("tabConfigs", active ? 1 : hover ? 0.5f : 0, 14);
			if (hover && !active) Ui.rect(g, x + 5, ty, w - 10, th, 7, 0x0AFFFFFF);
			Ui.icon(g, Icons.SLIDERS, x + 18, ty + th / 2, 8.5f, ColorUtil.lerp(Theme.TEXT_DIM, Theme.first(), a));
			Ui.text(g, SdfFont.MEDIUM, "Конфиги", x + 28, ty + th / 2 - 3.75f, 7.5f, ColorUtil.lerp(Theme.TEXT_DIM, Theme.TEXT, a));
			kit.tip(x + 5, ty, w - 10, th, "Конфиги", "Сохранить настройки под именем, загрузить, скинуть другу строкой, привязать к серверу.");
			kit.hit(x + 5, ty, w - 10, th, (b, mx, my) -> selectConfigs());
		}

		// кнопка редактора HUD
		float by = y + h - 62;
		boolean hoverBtn = kit.hover(x + 5, by, w - 10, 22);
		float hb = kit.anim("hudBtn", hoverBtn ? 1 : 0, 16);
		Ui.rect(g, x + 5, by, w - 10, 22, 7, ColorUtil.lerp(0x0AFFFFFF, Theme.first(0x26), hb));
		Ui.outline(g, x + 5, by, w - 10, 22, 7, 1, ColorUtil.lerp(0x10FFFFFF, Theme.first(0x60), hb));
		Ui.icon(g, Icons.ARROWS, x + 18, by + 11, 8, ColorUtil.lerp(Theme.TEXT_2, Theme.first(), hb));
		Ui.text(g, SdfFont.MEDIUM, "Редактор HUD", x + 28, by + 7.25f, 7.5f, ColorUtil.lerp(Theme.TEXT_2, Theme.TEXT, hb));
		kit.hit(x + 5, by, w - 10, 22, (b, mx, my) -> {
			if (b == 0) setHudEditor(true);
		});

		// профиль
		float py = y + h - 32;
		Ui.rect(g, x + 10, py - 4, w - 20, 1, 0, Theme.DIVIDER);
		if (minecraft.player != null) {
			g.pose().pushMatrix();
			g.pose().translate(x + 11, py + 3);
			PlayerFaceRenderer.draw(g, minecraft.player.getSkin(), 0, 0, 18, ColorUtil.fade(0xFFFFFFFF, Ui.alpha()));
			g.pose().popMatrix();
			Ui.outline(g, x + 10, py + 2, 20, 20, 4, 1, 0x30FFFFFF);
			String nick = SdfFont.BOLD.ellipsizeRaw(minecraft.player.getName().getString(), 7, w - 44);
			Ui.textRaw(g, SdfFont.BOLD, nick, x + 35, py + 4, 7, Theme.TEXT);
			Ui.circle(g, x + 37.5f, py + 17.5f, 2, 0xFF45E08A);
			Ui.text(g, SdfFont.MEDIUM, "в игре", x + 42, py + 14.5f, 6, Theme.TEXT_DIM);
		}
	}

	private static int categoryIcon(Category c) {
		return switch (c) {
			case COMBAT -> Icons.CROSSHAIRS;
			case WORLD -> Icons.GLOBE;
			case HUD -> Icons.DESKTOP;
			case VIEW -> Icons.EYE;
			case CLIENT -> Icons.COG;
		};
	}

	private void selectCategory(Category c) {
		if (!configsPage) SCROLL.put(selected, scrollTarget());
		configsPage = false;
		selected = c;
		search = "";
		searchFocused = false;
		scrollAnim.set(SCROLL.getOrDefault(c, 0f));
	}

	void selectConfigs() {
		if (!configsPage && search.isEmpty()) SCROLL.put(selected, scrollTarget());
		configsPage = true;
		search = "";
		searchFocused = false;
		scrollAnim.set(configsScroll);
	}

	private static String version() {
		return dev.lumen.platform.Platform.version();
	}

	// ------------------------------------------------------------------ содержимое

	private List<Module> visibleModules() {
		if (search.isEmpty()) return ModuleManager.byCategory(selected);
		String q = search.toLowerCase(Locale.ROOT);
		List<Module> out = new ArrayList<>();
		for (Module m : ModuleManager.all()) {
			if (m.getName().toLowerCase(Locale.ROOT).contains(q) || m.getDescription().toLowerCase(Locale.ROOT).contains(q)
					|| dev.lumen.i18n.Lang.tr(m.getDescription()).toLowerCase(Locale.ROOT).contains(q)) {
				out.add(m);
			}
		}
		return out;
	}

	private void renderContent(GuiGraphics g) {
		float x0 = SIDEBAR + 8, x1 = W - 12;
		if (configsPage && search.isEmpty()) {
			renderConfigs(g, x0, x1);
			return;
		}
		List<Module> mods = visibleModules();

		// заголовок раздела
		String title = search.isEmpty() ? selected.getTitle() : "Поиск";
		Ui.text(g, SdfFont.BOLD, title, x0 + 2, 14, 12, Theme.TEXT);
		int on = 0;
		for (Module m : mods) if (m.isEnabled() && m.isToggleable()) on++;
		String sub = mods.size() + " " + plural(mods.size(), "модуль", "модуля", "модулей")
				+ (on > 0 ? " · " + on + " " + plural(on, "включён", "включено", "включено") : "");
		Ui.text(g, SdfFont.MEDIUM, sub, x0 + 2, 29, 6.5f, Theme.TEXT_DIM);

		renderSearch(g, x1 - 128, 14, 128, 18);

		// карточки в две колонки по очереди: колонка у карточки постоянная,
		// поэтому при раскрытии настроек соседние карточки не прыгают между колонками
		float viewTop = CONTENT_TOP, viewH = H - CONTENT_TOP - 10;
		float colW = (x1 - x0 - GAP) / 2;
		float scroll = scrollAnim.update(scrollTarget(), 16);
		kit.pushClip(g, x0 - 2, viewTop, x1 - x0 + 4, viewH);
		float[] colH = {0, 0};
		for (int i = 0; i < mods.size(); i++) {
			Module m = mods.get(i);
			int col = i % 2;
			float cx = x0 + col * (colW + GAP);
			float cy = viewTop + colH[col] - scroll;
			float ch = cards.height(m, colW);
			if (cy + ch > viewTop - 4 && cy < viewTop + viewH + 4) cards.render(g, m, cx, cy, colW);
			colH[col] += ch + GAP;
		}
		contentHeight = Math.max(colH[0], colH[1]) - GAP;
		if (mods.isEmpty()) {
			Ui.icon(g, Icons.SEARCH, (x0 + x1) / 2, viewTop + 60, 18, 0x30FFFFFF);
			Ui.textCentered(g, SdfFont.MEDIUM, "Ничего не нашлось", (x0 + x1) / 2, viewTop + 78, 8, Theme.TEXT_DIM);
		}
		kit.popClip(g);

		scrollEdges(g, x0, x1, viewTop, viewH, scroll);
	}

	private void renderConfigs(GuiGraphics g, float x0, float x1) {
		configs.renderHeader(g, x0, x1);
		float viewTop = CONTENT_TOP, viewH = H - CONTENT_TOP - 10;
		float scroll = scrollAnim.update(scrollTarget(), 16);
		kit.pushClip(g, x0 - 2, viewTop, x1 - x0 + 4, viewH);
		contentHeight = configs.render(g, x0, viewTop - scroll, x1 - x0);
		kit.popClip(g);
		scrollEdges(g, x0, x1, viewTop, viewH, scroll);
	}

	/** Мягкие края и полоса, когда содержимое прокручено. */
	private void scrollEdges(GuiGraphics g, float x0, float x1, float viewTop, float viewH, float scroll) {
		float maxScroll = Math.max(0, contentHeight - viewH);
		if (scroll > 1) Ui.gradientV(g, x0 - 2, viewTop, x1 - x0 + 4, 10, 0, Theme.WINDOW, Theme.WINDOW & 0x00FFFFFF);
		if (scroll < maxScroll - 1) Ui.gradientV(g, x0 - 2, viewTop + viewH - 10, x1 - x0 + 4, 10, 0, Theme.WINDOW & 0x00FFFFFF, Theme.WINDOW);
		// полоса прокрутки
		if (maxScroll > 0) {
			float barH = Math.max(18, viewH * viewH / (contentHeight));
			float barY = viewTop + (viewH - barH) * (scroll / maxScroll);
			Ui.rect(g, W - 7, barY, 2.5f, barH, 1.25f, 0x30FFFFFF);
		}
	}

	private void renderSearch(GuiGraphics g, float x, float y, float w, float h) {
		boolean hover = kit.hover(x, y, w, h);
		float a = kit.anim("search", searchFocused ? 1 : !search.isEmpty() ? 0.7f : hover ? 0.4f : 0, 14);
		Ui.rect(g, x, y, w, h, h / 2, ColorUtil.lerp(0x0AFFFFFF, 0x12FFFFFF, a));
		Ui.outline(g, x, y, w, h, h / 2, 1, ColorUtil.lerp(0x12FFFFFF, Theme.first(0x80), searchFocused ? 1 : a * 0.5f));
		Ui.icon(g, Icons.SEARCH, x + 10, y + h / 2, 7, ColorUtil.lerp(Theme.TEXT_DIM, Theme.first(), a));
		// клик по полю — печатаем в поиск (крестик регистрируем позже — он поверх)
		kit.hit(x, y, w, h, (b, mx, my) -> searchFocused = true);
		boolean caret = searchFocused && (System.currentTimeMillis() / 500) % 2 == 0;
		if (search.isEmpty()) {
			String hint = searchFocused ? "Название модуля…" : "Нажми, чтобы искать";
			if (caret) Ui.rect(g, x + 18, y + 4.5f, 1, h - 9, 0, Theme.first());
			Ui.text(g, SdfFont.MEDIUM, hint, x + (searchFocused ? 21 : 18), y + 5.75f, 6.5f, 0xFF5D6170);
		} else {
			String shown = search;
			while (SdfFont.MEDIUM.rawWidth(shown, 7) > w - 34 && shown.length() > 1) shown = shown.substring(1);
			float tw = Ui.textRaw(g, SdfFont.MEDIUM, shown, x + 18, y + 5.5f, 7, Theme.TEXT);
			if (caret) Ui.rect(g, x + 19 + tw, y + 4.5f, 1, h - 9, 0, Theme.first());
			// крестик очистки
			boolean hx = kit.hover(x + w - 16, y, 16, h);
			Ui.icon(g, Icons.TIMES, x + w - 9, y + h / 2, 6, hx ? Theme.TEXT : Theme.TEXT_DIM);
			kit.hit(x + w - 16, y, 16, h, (b, mx, my) -> {
				search = "";
				searchFocused = true;
			});
		}
	}

	private void renderHint(GuiGraphics g, float ox, float oy, float s) {
		String hint;
		if (binding != null) hint = "Нажми клавишу для «" + binding.getName() + "»  ·  Esc — убрать бинд";
		else if (focus != null) hint = "Enter — готово   ·   Tab — следующее поле   ·   Ctrl+V — вставить";
		else if (searchFocused) hint = "Печатай название   ·   Enter — готово   ·   Esc — сбросить поиск";
		else if (configsPage && search.isEmpty()) hint = "Сохранить — текущие настройки   ·   Загрузить — применить   ·   наведи на кнопку — подсказка";
		else hint = "ЛКМ — вкл/выкл   ·   ПКМ — настройки   ·   СКМ — бинд   ·   Ctrl+F — поиск";
		float y = oy + H * s + 7;
		if (y + 14 > height) return;
		float size = 6.5f;
		float tw = SdfFont.MEDIUM.width(hint, size);
		float x = (width - tw) / 2;
		boolean accent = binding != null || focus != null;
		Ui.rect(g, x - 9, y, tw + 18, 14, 7, accent ? Theme.first(0x40) : 0x90101116);
		Ui.text(g, SdfFont.MEDIUM, hint, x, y + 3.75f, size, accent ? Theme.TEXT : Theme.TEXT_DIM);
	}

	// ------------------------------------------------------------------ редактор HUD

	private void setHudEditor(boolean on) {
		hudEditor = on;
		draggingHud = null;
		binding = null;
		focus = null;
		if (!on) ConfigManager.saveLater();
	}

	private void renderHudEditor(GuiGraphics g, int mouseX, int mouseY, float k) {
		var delta = minecraft.getDeltaTracker();
		Ui.setAlpha(k);
		// сетка-ориентир по центру экрана
		Ui.rect(g, width / 2f - 0.5f, 0, 1, height, 0, 0x10FFFFFF);
		Ui.rect(g, 0, height / 2f - 0.5f, width, 1, 0, 0x10FFFFFF);
		Ui.setAlpha(1f);
		for (HudElement e : HudManager.all()) {
			if (!e.isActive()) continue;
			HudManager.renderElement(g, delta, e, true);
			boolean hover = draggingHud == null && Ui.hovered(mouseX, mouseY, e.getX(), e.getY(), e.getWidth(), e.getHeight());
			boolean drag = e == draggingHud;
			Ui.setAlpha(k);
			int col = drag ? Theme.first() : hover ? 0xB0FFFFFF : 0x40FFFFFF;
			Ui.outline(g, e.getX() - 2, e.getY() - 2, e.getWidth() + 4, e.getHeight() + 4, 4, 1, col);
			if (hover || drag) {
				String name = e.getOwner().getName();
				float nw = SdfFont.MEDIUM.width(name, 6) + 8;
				float ny = e.getY() - 13 < 0 ? e.getY() + e.getHeight() + 3 : e.getY() - 13;
				Ui.rect(g, e.getX() - 2, ny, nw, 10, 3, drag ? Theme.first(0xD0) : 0xD0181A22);
				Ui.text(g, SdfFont.MEDIUM, name, e.getX() + 2, ny + 2, 6, Theme.TEXT);
			}
			Ui.setAlpha(1f);
		}
		Ui.setAlpha(k);
		if (draggingHud != null) {
			if (!Float.isNaN(snapX)) Ui.rect(g, snapX - 0.5f, 0, 1, height, 0, Theme.first(0xA0));
			if (!Float.isNaN(snapY)) Ui.rect(g, 0, snapY - 0.5f, width, 1, 0, Theme.first(0xA0));
		}
		// плашка-подсказка сверху
		String t1 = "Редактор HUD", t2 = "тащи мышкой  ·  СКМ — на место  ·  ПКМ или Esc — назад";
		float w1 = SdfFont.BOLD.width(t1, 7.5f), w2 = SdfFont.MEDIUM.width(t2, 6.5f);
		float pw = w1 + w2 + 34, px = (width - pw) / 2;
		Ui.shadow(g, px, 8, pw, 18, 9, 10, 0x80000000);
		Ui.rect(g, px, 8, pw, 18, 9, 0xF0101116);
		Ui.outline(g, px, 8, pw, 18, 9, 1, Theme.first(0x60));
		Ui.icon(g, Icons.ARROWS, px + 11, 17, 7.5f, Theme.first());
		Ui.text(g, SdfFont.BOLD, t1, px + 20, 13.25f, 7.5f, Theme.TEXT);
		Ui.text(g, SdfFont.MEDIUM, t2, px + 26 + w1, 13.75f, 6.5f, Theme.TEXT_DIM);
		Ui.setAlpha(1f);
	}

	private void dragHud(double mouseX, double mouseY) {
		float x = (float) mouseX - hudOffX, y = (float) mouseY - hudOffY;
		float w = draggingHud.getWidth(), h = draggingHud.getHeight();
		snapX = Float.NaN;
		snapY = Float.NaN;
		float snap = 4;
		// края экрана (с отступом 4) и центр
		if (Math.abs(x - 4) < snap) x = 4;
		if (Math.abs(x + w - (width - 4)) < snap) x = width - 4 - w;
		if (Math.abs(x + w / 2 - width / 2f) < snap) {
			x = width / 2f - w / 2;
			snapX = width / 2f;
		}
		if (Math.abs(y - 4) < snap) y = 4;
		if (Math.abs(y + h - (height - 4)) < snap) y = height - 4 - h;
		if (Math.abs(y + h / 2 - height / 2f) < snap) {
			y = height / 2f - h / 2;
			snapY = height / 2f;
		}
		draggingHud.setPosition(x, y);
	}

	// ------------------------------------------------------------------ ввод

	private float toWindowX(double x) {
		return (float) ((x - originX) / scale);
	}

	private float toWindowY(double y) {
		return (float) ((y - originY) / scale);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (closing) return true;
		int button = event.button();
		if (hudEditor) {
			if (button == 1) {
				setHudEditor(false);
				return true;
			}
			for (int i = HudManager.all().size() - 1; i >= 0; i--) {
				HudElement e = HudManager.all().get(i);
				if (e.isActive() && Ui.hovered(event.x(), event.y(), e.getX(), e.getY(), e.getWidth(), e.getHeight())) {
					if (button == 2) { // СКМ — вернуть на место по умолчанию
						e.resetPosition();
						ConfigManager.saveLater();
						return true;
					}
					if (button != 0) return true;
					draggingHud = e;
					hudOffX = (float) event.x() - e.getX();
					hudOffY = (float) event.y() - e.getY();
					return true;
				}
			}
			return true;
		}
		if (binding != null && button != 2) {
			// кликом мышью бинд не ставим — отменяем
			binding = null;
			return true;
		}
		// клик мимо поля снимает фокус; клик по полю поставит его заново (с кареткой под мышью)
		focus = null;
		searchFocused = false;
		float mx = toWindowX(event.x()), my = toWindowY(event.y());
		GuiKit.Hit hit = kit.find(mx, my);
		if (hit != null) {
			hit.click().on(button, mx, my);
			if (hit.drag() != null && button == 0) dragging = hit;
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (draggingHud != null) {
			dragHud(event.x(), event.y());
			return true;
		}
		if (dragging != null) {
			dragging.drag().on(toWindowX(event.x()), toWindowY(event.y()));
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (draggingHud != null) ConfigManager.saveLater();
		draggingHud = null;
		dragging = null;
		draggingTarget = null;
		snapX = snapY = Float.NaN;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (hudEditor || closing) return true;
		float mx = toWindowX(mouseX), my = toWindowY(mouseY);
		if (mx > SIDEBAR && mx < W && my > CONTENT_TOP && my < H) {
			setScrollTarget(scrollTarget() - (float) scrollY * 30f);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private float scrollTarget() {
		if (!search.isEmpty()) return searchScroll;
		return configsPage ? configsScroll : SCROLL.getOrDefault(selected, 0f);
	}

	private void setScrollTarget(float v) {
		float max = Math.max(0, contentHeight - (H - CONTENT_TOP - 10));
		v = Math.max(0, Math.min(max, v));
		if (!search.isEmpty()) searchScroll = v;
		else if (configsPage) configsScroll = v;
		else SCROLL.put(selected, v);
	}

	private float searchScroll;

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (binding != null) {
			// Esc / Backspace / Delete — снять бинд
			binding.setKey(key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE ? -1 : key);
			binding = null;
			ConfigManager.saveLater();
			return true;
		}
		if (focus != null) {
			// всё, что нажато в поле, — его (иначе правый Shift для заглавной закроет меню)
			fieldKey(event);
			return true;
		}
		if (searchFocused && !hudEditor) {
			// всё, что нажато в поиске, — его (правый Shift для заглавной не закрывает меню)
			switch (key) {
				case GLFW.GLFW_KEY_ESCAPE -> {
					search = "";
					searchFocused = false;
				}
				case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_TAB -> searchFocused = false;
				case GLFW.GLFW_KEY_BACKSPACE -> {
					if (!search.isEmpty()) search = event.hasControlDown() ? "" : search.substring(0, search.length() - 1);
				}
				default -> {
					if (event.isPaste()) {
						String clip = minecraft.keyboardHandler.getClipboard().replaceAll("[\\r\\n\\t]", "");
						if (!clip.isEmpty()) setSearch(search + clip);
					}
				}
			}
			return true;
		}
		if (key == GLFW.GLFW_KEY_RIGHT_SHIFT) {
			onClose();
			return true;
		}
		if (!hudEditor) {
			if (key == GLFW.GLFW_KEY_ESCAPE && !search.isEmpty()) {
				search = ""; // найденное ещё на экране — первый Esc сбрасывает поиск, второй закрывает меню
				return true;
			}
			if (key == GLFW.GLFW_KEY_F && event.hasControlDown()) {
				focus = null;
				configsPage = false; // поиск — по модулям
				searchFocused = true;
				return true;
			}
		}
		return super.keyPressed(event);
	}

	private void fieldKey(KeyEvent event) {
		boolean ctrl = event.hasControlDown();
		switch (event.key()) {
			case GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> focus = null;
			case GLFW.GLFW_KEY_TAB -> focusNext(!event.hasShiftDown());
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
		ConfigManager.saveLater();
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (hudEditor || binding != null || closing) return false;
		if (!event.isAllowedChatCharacter()) return false;
		if (focus != null) {
			if (focus.spaceAdvances && event.codepoint() == ' ') {
				focusNext(true);
				return true;
			}
			focus.insert(event.codepointAsString());
			ConfigManager.saveLater();
			return true;
		}
		if (!searchFocused) return false; // поиск ждёт клика — случайные буквы не ловим
		if (search.isEmpty() && event.codepoint() == ' ') return true;
		setSearch(search + event.codepointAsString());
		return true;
	}

	private void setSearch(String s) {
		if (s.length() > 32) s = s.substring(0, 32);
		if (search.isEmpty() && !s.isEmpty()) searchScroll = 0;
		search = s;
	}

	// ------------------------------------------------------------------ утилиты

	static String plural(int n, String one, String few, String many) {
		int m10 = n % 10, m100 = n % 100;
		if (m10 == 1 && m100 != 11) return one;
		if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return few;
		return many;
	}

	static String keyName(int key) {
		if (key < 0) return "Нет";
		String n = GLFW.glfwGetKeyName(key, 0);
		if (n != null) return n.toUpperCase(Locale.ROOT);
		return switch (key) {
			case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RShift";
			case GLFW.GLFW_KEY_LEFT_SHIFT -> "LShift";
			case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCtrl";
			case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCtrl";
			case GLFW.GLFW_KEY_RIGHT_ALT -> "RAlt";
			case GLFW.GLFW_KEY_LEFT_ALT -> "LAlt";
			case GLFW.GLFW_KEY_TAB -> "Tab";
			case GLFW.GLFW_KEY_CAPS_LOCK -> "Caps";
			case GLFW.GLFW_KEY_INSERT -> "Ins";
			case GLFW.GLFW_KEY_HOME -> "Home";
			case GLFW.GLFW_KEY_END -> "End";
			case GLFW.GLFW_KEY_PAGE_UP -> "PgUp";
			case GLFW.GLFW_KEY_PAGE_DOWN -> "PgDn";
			case GLFW.GLFW_KEY_DELETE -> "Del";
			case GLFW.GLFW_KEY_UP -> "↑";
			case GLFW.GLFW_KEY_DOWN -> "↓";
			case GLFW.GLFW_KEY_LEFT -> "←";
			case GLFW.GLFW_KEY_RIGHT -> "→";
			default -> key >= GLFW.GLFW_KEY_F1 && key <= GLFW.GLFW_KEY_F25 ? "F" + (key - GLFW.GLFW_KEY_F1 + 1) : "#" + key;
		};
	}
}
