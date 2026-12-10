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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

public class ArmorModule extends Module {
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	public final ModeSetting layout = add(new ModeSetting("Расположение", "Горизонтально", "Горизонтально", "Вертикально").describe("Иконки брони в ряд или столбиком."));
	public final BoolSetting percent = add(new BoolSetting("Прочность в %", true).describe("Подписывать под вещью прочность в процентах."));
	public final BoolSetting hands = add(new BoolSetting("Предметы в руках", false).describe("Показывать ещё и предметы в руках."));
	public final BoolSetting background = add(new BoolSetting("Фон", true).describe("Тёмная подложка под карточкой."));

	public ArmorModule() {
		super("Armor", "Броня и её прочность", Category.HUD);
		about("Надетая броня и её прочность на экране. Почти сломанная вещь подсвечивается красным.");
		HudManager.register(new Element(this));
	}

	private static final class Element extends HudElement {
		private final ArmorModule m;

		Element(ArmorModule m) {
			super("armor", m, (sw, sh) -> new float[]{sw / 2f + 96, sh - 30}); // справа от хотбара
			this.m = m;
		}

		@Override
		public void render(GuiGraphics g, DeltaTracker delta, boolean editor) {
			int n = m.hands.isOn() ? 6 : 4;
			ItemStack[] stacks = new ItemStack[n];
			for (int i = 0; i < 4; i++) {
				stacks[i] = mc.player != null ? mc.player.getItemBySlot(SLOTS[i]) : ItemStack.EMPTY;
			}
			if (m.hands.isOn()) {
				stacks[4] = mc.player != null ? mc.player.getMainHandItem() : ItemStack.EMPTY;
				stacks[5] = mc.player != null ? mc.player.getOffhandItem() : ItemStack.EMPTY;
			}
			boolean vertical = m.layout.is("Вертикально");
			boolean pct = m.percent.isOn();
			float textW = pct ? SdfFont.MEDIUM.width("100%", 5.5f) : 0;
			float cell = vertical ? 18 : Math.max(18, textW + 4);
			float pad = m.background.isOn() ? 4 : 0;

			int count = 0;
			for (ItemStack s : stacks) if (!s.isEmpty() || editor) count++;
			if (count == 0) {
				setSize(20, 18);
				return;
			}
			float w = vertical ? 18 + (pct ? textW + 4 : 0) : count * cell;
			float h = vertical ? count * cell : 16 + (pct ? 9 : 0);
			if (pad > 0) HudStyle.card(g, 0, 0, w + pad * 2, h + pad * 2);

			float x = pad, y = pad;
			for (ItemStack s : stacks) {
				if (s.isEmpty() && !editor) continue;
				float ix = vertical ? x + 1 : x + (cell - 16) / 2;
				if (!s.isEmpty()) {
					g.pose().pushMatrix();
					g.pose().translate(ix, y);
					g.renderItem(s, 0, 0);
					g.renderItemDecorations(mc.font, s, 0, 0);
					g.pose().popMatrix();
					if (pct && s.isDamageableItem()) {
						int p = Math.round(100f * (s.getMaxDamage() - s.getDamageValue()) / s.getMaxDamage());
						int col = p > 50 ? Theme.first() : p > 20 ? Theme.WARNING : Theme.NEGATIVE;
						if (vertical) Ui.text(g, SdfFont.MEDIUM, p + "%", x + 20, y + 5, 5.5f, col);
						else Ui.textCentered(g, SdfFont.MEDIUM, p + "%", x + cell / 2, y + 17, 5.5f, col);
					}
				} else {
					Ui.outline(g, ix + 1, y + 1, 14, 14, 3, 1, 0x30FFFFFF);
				}
				if (vertical) y += cell;
				else x += cell;
			}
			setSize(Math.round(w + pad * 2), Math.round(h + pad * 2));
		}
	}
}
