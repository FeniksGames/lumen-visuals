package dev.lumen.module.hud;

import dev.lumen.hud.HudElement;
import dev.lumen.hud.HudManager;
import dev.lumen.hud.HudStyle;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.ModeSetting;
import dev.lumen.util.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Карточка: сколько у тебя тотемов, гэпплов, перлов, зелий — без открытия инвентаря. */
public class ItemCounterModule extends Module {
	public final ModeSetting layout = add(new ModeSetting("Расположение", "Горизонтально", "Горизонтально", "Вертикально")
			.describe("Значки в ряд или столбиком с подписями."));
	public final BoolSetting totems = add(new BoolSetting("Тотемы", true).describe("Тотемы бессмертия. Ноль подсвечивается красным."));
	public final BoolSetting gapples = add(new BoolSetting("Золотые яблоки", true).describe("Обычные золотые яблоки."));
	public final BoolSetting enchanted = add(new BoolSetting("Чарки", true).describe("Зачарованные золотые яблоки."));
	public final BoolSetting pearls = add(new BoolSetting("Перлы", true).describe("Жемчуг Края."));
	public final BoolSetting potions = add(new BoolSetting("Зелья", true).describe("Все зелья: обычные, взрывные и туманные."));
	public final BoolSetting bottles = add(new BoolSetting("Пузырьки опыта", false).describe("Пузырьки опыта — чинить броню с Починкой."));
	public final BoolSetting rockets = add(new BoolSetting("Фейерверки", false).describe("Фейерверки — топливо для элитр."));
	public final BoolSetting hideZero = add(new BoolSetting("Прятать нули", false)
			.describe("Не показывать то, чего нет в инвентаре (кроме тотемов — их ноль важно видеть)."));

	/** Что считаем: значок, подпись, какие предметы, включено ли. */
	private record Kind(ItemStack icon, String label, List<Item> items, BoolSetting on, boolean critical) {
	}

	private final List<Kind> kinds;

	public ItemCounterModule() {
		super("ItemCounter", "Счётчик тотемов, яблок, перлов, зелий", Category.HUD);
		about("Карточка на экране: сколько у тебя тотемов, золотых яблок, перлов и зелий — считается весь инвентарь и вторая рука. "
				+ "Что показывать — выбираешь в настройках.");
		kinds = List.of(
				new Kind(new ItemStack(Items.TOTEM_OF_UNDYING), "Тотемы", List.of(Items.TOTEM_OF_UNDYING), totems, true),
				new Kind(new ItemStack(Items.GOLDEN_APPLE), "Яблоки", List.of(Items.GOLDEN_APPLE), gapples, false),
				new Kind(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), "Чарки", List.of(Items.ENCHANTED_GOLDEN_APPLE), enchanted, false),
				new Kind(new ItemStack(Items.ENDER_PEARL), "Перлы", List.of(Items.ENDER_PEARL), pearls, false),
				new Kind(new ItemStack(Items.SPLASH_POTION), "Зелья", List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION), potions, false),
				new Kind(new ItemStack(Items.EXPERIENCE_BOTTLE), "Опыт", List.of(Items.EXPERIENCE_BOTTLE), bottles, false),
				new Kind(new ItemStack(Items.FIREWORK_ROCKET), "Ракеты", List.of(Items.FIREWORK_ROCKET), rockets, false));
		HudManager.register(new Element(this));
	}

	/** Сколько предметов этого вида во всём инвентаре (с бронёй и второй рукой). */
	static int count(Inventory inv, List<Item> items) {
		int n = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty() && items.contains(s.getItem())) n += s.getCount();
		}
		return n;
	}

	/** «Тотемы=2,Яблоки=0,…» — для теста. */
	public String countsText() {
		StringBuilder b = new StringBuilder();
		for (Kind k : kinds) {
			if (!k.on().isOn()) continue;
			if (b.length() > 0) b.append(',');
			b.append(k.label()).append('=').append(mc.player != null ? count(mc.player.getInventory(), k.items()) : 0);
		}
		return b.toString();
	}

	private static final class Element extends HudElement {
		/** Ширина с прошлого кадра — чтобы по умолчанию стоять вплотную слева от хотбара, не наезжая на него. */
		private static float lastW = 108, lastH = 28;
		private final ItemCounterModule m;

		Element(ItemCounterModule m) {
			super("item_counter", m, (sw, sh) -> new float[]{sw / 2f - 91 - 6 - lastW, sh - lastH - 2});
			this.m = m;
		}

		private record Cell(Kind kind, int count) {
		}

		@Override
		public void render(GuiGraphics g, DeltaTracker delta, boolean editor) {
			List<Cell> cells = new ArrayList<>();
			int sample = 0;
			for (Kind k : m.kinds) {
				if (!k.on().isOn()) continue;
				int n = mc.player != null ? count(mc.player.getInventory(), k.items()) : editor ? 3 - sample % 3 : 0;
				sample++;
				if (n == 0 && m.hideZero.isOn() && !k.critical() && !editor) continue;
				cells.add(new Cell(k, n));
			}
			if (cells.isEmpty()) {
				setSize(24, 24);
				return;
			}
			boolean vertical = m.layout.is("Вертикально");
			float pad = 4, cell = 20;
			float labelW = 0;
			if (vertical) for (Cell c : cells) labelW = Math.max(labelW, SdfFont.MEDIUM.width(c.kind().label(), 6f));
			float w = vertical ? pad * 2 + 18 + labelW + 30 : pad * 2 + cells.size() * cell;
			float h = vertical ? pad * 2 + cells.size() * cell : pad * 2 + cell;
			HudStyle.card(g, 0, 0, w, h);
			float x = pad, y = pad;
			for (Cell c : cells) {
				int color = c.count() == 0 ? c.kind().critical() ? Theme.NEGATIVE : Theme.TEXT_DIM : Theme.TEXT;
				g.pose().pushMatrix();
				g.pose().translate(x + 2, y + 2);
				if (c.count() == 0) g.pose().scale(0.9f, 0.9f);
				g.renderItem(c.kind().icon(), 0, 0);
				g.pose().popMatrix();
				String n = String.valueOf(c.count());
				if (vertical) {
					Ui.text(g, SdfFont.MEDIUM, c.kind().label(), x + 22, y + 6.5f, 6f, Theme.TEXT_DIM);
					Ui.textRight(g, SdfFont.BOLD, n, w - pad - 2, y + 6, HudStyle.TEXT, color);
					y += cell;
				} else {
					Ui.textRight(g, SdfFont.BOLD, n, x + cell - 1, y + cell - 8, 6.5f, color);
					x += cell;
				}
			}
			lastW = w;
			lastH = h;
			setSize(Math.round(w), Math.round(h));
		}
	}
}
