package dev.lumen.module.hud;

import dev.lumen.hud.HudElement;
import dev.lumen.hud.HudManager;
import dev.lumen.hud.HudStyle;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.module.ModuleManager;
import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Включённые модули одной карточкой, как «Инфо» и «Эффекты»: имя и вкладка; строки плавно появляются. */
public class ModuleListModule extends Module {
	public final BoolSetting showCategory = add(new BoolSetting("Вкладка справа", true)
			.describe("Серым справа — на какой вкладке меню модуль (Бой, Вид, Клиент…)."));
	public final SliderSetting maxRows = add(new SliderSetting("Строк максимум", 10, 3, 30, 1)
			.describe("Больше — строкой «+N ещё», чтобы карточка не закрывала полэкрана."));
	public final BoolSetting hideHud = add(new BoolSetting("Скрывать HUD-модули", true)
			.describe("Не писать модули с вкладки HUD (Watermark, Armor…) — их и так видно на экране."));

	public ModuleListModule() {
		super("ModuleList", "Список включённых модулей", Category.HUD);
		about("Карточка со списком включённых модулей: имя и вкладка меню. Включил или выключил — строка плавно появляется или уходит.");
		setEnabledSilently(true);
		HudManager.register(new Element(this));
	}

	private static final class Element extends HudElement {
		private static final float HEADER = 15;
		private static final float ROW = 12;
		private final ModuleListModule m;
		/** Появление строки 0..1 для каждого модуля. */
		private final Map<Module, Float> anim = new HashMap<>();
		private long lastFrame = System.nanoTime();

		Element(ModuleListModule m) {
			super("module_list", m, (sw, sh) -> new float[]{sw, 4}); // правый верхний угол (clampTo прижмёт)
			this.m = m;
		}

		private boolean listed(Module mod) {
			if (!mod.isShownInModuleList() || !mod.isToggleable()) return false;
			return !(m.hideHud.isOn() && mod.getCategory() == Category.HUD);
		}

		@Override
		public void render(GuiGraphics g, DeltaTracker delta, boolean editor) {
			long now = System.nanoTime();
			float dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
			lastFrame = now;
			for (Module mod : ModuleManager.all()) {
				float target = mod.isEnabled() && listed(mod) ? 1f : 0f;
				float cur = anim.getOrDefault(mod, target); // при первом кадре — без анимации
				cur += (target - cur) * Math.min(1f, dt * 12f);
				if (Math.abs(target - cur) < 0.01f) cur = target;
				anim.put(mod, cur);
			}

			// по вкладкам, внутри — по имени: порядок не прыгает, когда включаешь модуль
			List<Module> shown = new ArrayList<>();
			for (Map.Entry<Module, Float> e : anim.entrySet()) if (e.getValue() > 0f) shown.add(e.getKey());
			shown.sort(Comparator.comparing((Module x) -> x.getCategory().ordinal()).thenComparing(Module::getName, String.CASE_INSENSITIVE_ORDER));
			int on = 0;
			for (Module mod : shown) if (mod.isEnabled() && listed(mod)) on++;

			int limit = m.maxRows.getInt();
			List<Module> rows = shown.size() > limit ? shown.subList(0, limit) : shown;
			int more = shown.size() - rows.size();

			float size = HudStyle.TEXT, small = 6f;
			float nameW = 0, catW = 0;
			for (Module mod : rows) {
				nameW = Math.max(nameW, SdfFont.MEDIUM.width(mod.getName(), size));
				if (m.showCategory.isOn()) catW = Math.max(catW, SdfFont.MEDIUM.width(mod.getCategory().getTitle(), small));
			}
			String count = String.valueOf(on);
			float headW = 18 + SdfFont.BOLD.width("Модули", size) + 10 + SdfFont.MEDIUM.width(count, small) + 7;
			float w = Math.max(Math.max(100, headW), 19 + nameW + (catW > 0 ? 10 + catW : 0) + 8);

			float body = 0;
			for (Module mod : rows) body += ROW * anim.get(mod);
			if (more > 0) body += ROW;
			boolean empty = rows.isEmpty();
			if (empty) body = ROW;
			float h = HEADER + body + 4;

			HudStyle.card(g, 0, 0, w, h);
			Ui.icon(g, Icons.TH_LARGE, 11, 8, 6.5f, Theme.first());
			Ui.text(g, SdfFont.BOLD, "Модули", 18, 4.5f, size, Theme.TEXT);
			Ui.textRight(g, SdfFont.MEDIUM, count, w - 7, 5, small, Theme.TEXT_DIM);
			Ui.rect(g, 7, HEADER - 1, w - 14, 1, 0, 0x10FFFFFF);

			float y = HEADER + 1.5f;
			int i = 0;
			for (Module mod : rows) {
				float k = anim.get(mod);
				int dot = ColorUtil.fade(Theme.gradient(i * 0.08), k);
				Ui.circle(g, 11, y + ROW * k / 2, 1.6f * k, dot);
				// строка «въезжает» сбоку и проявляется
				float slide = (1 - k) * 6;
				Ui.text(g, SdfFont.MEDIUM, mod.getName(), 18 + slide, y + 1.5f * k, size, ColorUtil.fade(Theme.TEXT, k));
				if (catW > 0) {
					Ui.textRight(g, SdfFont.MEDIUM, mod.getCategory().getTitle(), w - 7, y + 2.25f * k, small, ColorUtil.fade(Theme.TEXT_DIM, k));
				}
				y += ROW * k;
				i++;
			}
			if (more > 0) Ui.text(g, SdfFont.MEDIUM, "+" + more + " ещё", 18, y + 2.25f, small, Theme.TEXT_DIM);
			if (empty) Ui.text(g, SdfFont.MEDIUM, "Всё выключено", 18, y + 1.5f, size, Theme.TEXT_DIM);
			setSize(Math.round(w), Math.round(h));
		}
	}
}
