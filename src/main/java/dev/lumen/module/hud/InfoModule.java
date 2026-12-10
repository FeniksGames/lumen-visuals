package dev.lumen.module.hud;

import dev.lumen.hud.HudElement;
import dev.lumen.hud.HudManager;
import dev.lumen.hud.HudStyle;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.setting.BoolSetting;
import dev.lumen.util.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public class InfoModule extends Module {
	public final BoolSetting coords = add(new BoolSetting("Координаты", true).describe("Твои координаты X Y Z."));
	public final BoolSetting nether = add(new BoolSetting("Координаты ада/мира", true).describe("Пересчёт: в обычном мире — куда попадёшь в аду, в аду — куда в обычном мире."));
	public final BoolSetting speed = add(new BoolSetting("Скорость", true).describe("Скорость движения в блоках в секунду."));
	public final BoolSetting direction = add(new BoolSetting("Направление", true).describe("Сторона света, куда ты смотришь."));

	/** Скорость в блоках/сек — по смещению за тик. */
	private double bps;
	private double lastX, lastZ;
	private boolean hasLast;

	public InfoModule() {
		super("Info", "Координаты, скорость, направление", Category.HUD);
		about("Карточка с координатами, пересчётом для ада, скоростью и стороной света.");
		HudManager.register(new Element(this));
	}

	@Override
	public void onTick() {
		if (mc.player == null) return;
		double x = mc.player.getX(), z = mc.player.getZ();
		if (hasLast) {
			double d = Math.hypot(x - lastX, z - lastZ) * 20.0;
			bps += (d - bps) * 0.5; // сглаживание
		}
		lastX = x;
		lastZ = z;
		hasLast = true;
	}

	@Override
	protected void onDisable() {
		hasLast = false;
	}

	private static final class Element extends HudElement {
		private static final float ROW = 11;
		private final InfoModule m;

		private record Line(int icon, String label, String value) {
		}

		Element(InfoModule m) {
			super("info", m, (sw, sh) -> new float[]{4, 26}); // под ватермаркой (внизу слева мешал бы чат)
			this.m = m;
		}

		@Override
		public void render(GuiGraphics g, DeltaTracker delta, boolean editor) {
			if (mc.player == null) return;
			var p = mc.player;
			List<Line> lines = new ArrayList<>();
			if (m.coords.isOn()) {
				// координаты блока, как в F3 (floor), — без «-0» от округления
				lines.add(new Line(Icons.MAP_MARKER, "XYZ", Mth.floor(p.getX()) + "  " + Mth.floor(p.getY()) + "  " + Mth.floor(p.getZ())));
			}
			if (m.nether.isOn() && mc.level != null) {
				boolean inNether = mc.level.dimension() == Level.NETHER;
				double k = inNether ? 8 : 1 / 8.0;
				lines.add(new Line(Icons.GLOBE, inNether ? "Мир" : "Ад", Mth.floor(p.getX() * k) + "  " + Mth.floor(p.getZ() * k)));
			}
			if (m.speed.isOn()) lines.add(new Line(Icons.BOLT, "Скорость", String.format("%.2f б/с", m.bps)));
			if (m.direction.isOn()) lines.add(new Line(Icons.COMPASS, "Сторона", directionName(p.getDirection().getName())));
			if (lines.isEmpty()) {
				setSize(20, 10);
				return;
			}

			float size = HudStyle.TEXT;
			float labelW = 0, valueW = 0;
			for (Line l : lines) {
				labelW = Math.max(labelW, SdfFont.MEDIUM.width(l.label, size));
				valueW = Math.max(valueW, SdfFont.MEDIUM.width(l.value, size));
			}
			float w = 7 + 9 + labelW + 8 + valueW + 7;
			float h = lines.size() * ROW + 8;
			HudStyle.card(g, 0, 0, w, h);
			float y = 4;
			for (Line l : lines) {
				Ui.icon(g, l.icon, 11, y + ROW / 2, 6, Theme.first());
				Ui.text(g, SdfFont.MEDIUM, l.label, 18, y + 2, size, Theme.TEXT_DIM);
				Ui.text(g, SdfFont.MEDIUM, l.value, 18 + labelW + 8, y + 2, size, Theme.TEXT);
				y += ROW;
			}
			setSize(Math.round(w), Math.round(h));
		}

		private static String directionName(String dir) {
			return switch (dir) {
				case "north" -> "Север (-Z)";
				case "south" -> "Юг (+Z)";
				case "west" -> "Запад (-X)";
				case "east" -> "Восток (+X)";
				default -> dir;
			};
		}
	}
}
