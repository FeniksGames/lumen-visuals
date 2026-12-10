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
import dev.lumen.util.PlayerInfoUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class WatermarkModule extends Module {
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

	public final BoolSetting showFps = add(new BoolSetting("FPS", true).describe("Кадры в секунду."));
	public final BoolSetting showPing = add(new BoolSetting("Пинг", true).describe("Задержка до сервера в миллисекундах."));
	public final BoolSetting showTime = add(new BoolSetting("Время", true).describe("Текущее время на часах."));
	public final BoolSetting showName = add(new BoolSetting("Ник", false).describe("Твой ник в плашке."));

	public WatermarkModule() {
		super("Watermark", "Название клиента, FPS, пинг и время", Category.HUD);
		about("Плашка с названием клиента, FPS, пингом и временем.");
		setEnabledSilently(true);
		HudManager.register(new Element(this));
	}

	private static final class Element extends HudElement {
		private static final float H = 18;
		private final WatermarkModule m;

		Element(WatermarkModule m) {
			super("watermark", m, (sw, sh) -> new float[]{4, 4});
			this.m = m;
		}

		private record Part(int icon, String text) {
		}

		@Override
		public void render(GuiGraphics g, DeltaTracker delta, boolean editor) {
			List<Part> parts = new ArrayList<>();
			if (m.showName.isOn() && mc.player != null) parts.add(new Part(Icons.USER, mc.player.getName().getString()));
			if (m.showFps.isOn()) parts.add(new Part(Icons.TACHOMETER, mc.getFps() + " fps"));
			if (m.showPing.isOn()) parts.add(new Part(Icons.SIGNAL, PlayerInfoUtil.ping() + " ms"));
			if (m.showTime.isOn()) parts.add(new Part(Icons.CLOCK, LocalTime.now().format(TIME)));

			float size = HudStyle.TEXT;
			float titleW = SdfFont.BOLD.width("Lumen", 7.5f);
			float w = 6 + 12 + 5 + titleW + 6;
			for (Part p : parts) w += 9 + 9 + SdfFont.MEDIUM.width(p.text, size);
			w += 1;

			HudStyle.card(g, 0, 0, w, H);
			// логотип: квадратик с градиентом темы и молнией
			Ui.shadow(g, 5, 3, 12, 12, 3.5f, 4, Theme.first(0x60));
			Ui.rect4(g, 5, 3, 12, 12, 3.5f, 3.5f, 3.5f, 3.5f, Theme.gradient(0), Theme.gradient(0.25), Theme.gradient(0.5), Theme.gradient(0.75));
			Ui.icon(g, Icons.BOLT, 11, 9, 7, 0xFFFFFFFF);
			float x = 22;
			x += Ui.text(g, SdfFont.BOLD, "Lumen", x, 5.25f, 7.5f, Ui.Paint.gradient(Theme.gradient(0), Theme.gradient(0.4)));
			for (Part p : parts) {
				x += 4;
				Ui.rect(g, x, 5.5f, 1, 7, 0.5f, 0x22FFFFFF);
				x += 5;
				Ui.icon(g, p.icon, x + 3.5f, 9, 6, Theme.first());
				x += 9;
				x += Ui.text(g, SdfFont.MEDIUM, p.text, x, 5.5f, size, Theme.TEXT);
			}
			setSize(Math.round(w), Math.round(H));
		}
	}
}
