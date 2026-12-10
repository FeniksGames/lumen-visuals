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
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class PotionsModule extends Module {
	public final BoolSetting hideVanilla = add(new BoolSetting("Скрыть ванильные иконки", true).describe("Убрать ванильные значки эффектов в правом верхнем углу, чтобы не было дублей."));

	public PotionsModule() {
		super("Potions", "Активные эффекты с таймером", Category.HUD);
		about("Активные эффекты зелий с иконкой и оставшимся временем.");
		HudManager.register(new Element(this));
	}

	private static final class Element extends HudElement {
		private static final float HEADER = 15;
		private static final float ROW = 13;

		Element(PotionsModule m) {
			super("potions", m, (sw, sh) -> new float[]{4, 82});
		}

		@Override
		public void render(GuiGraphics g, DeltaTracker delta, boolean editor) {
			List<MobEffectInstance> effects = new ArrayList<>();
			if (mc.player != null) effects.addAll(mc.player.getActiveEffects());
			effects.sort(Comparator.comparingInt(MobEffectInstance::getDuration).reversed());
			// без эффектов карточку не показываем — только заглушку в редакторе HUD
			if (effects.isEmpty() && !editor) {
				setSize(96, Math.round(HEADER + 6));
				return;
			}

			float size = HudStyle.TEXT;
			float tickRate = mc.level != null ? mc.level.tickRateManager().tickrate() : 20f;
			List<String[]> rows = new ArrayList<>();
			float nameW = 0, timeW = 0;
			for (MobEffectInstance e : effects) {
				String name = e.getEffect().value().getDisplayName().getString();
				if (e.getAmplifier() > 0) name += " " + roman(e.getAmplifier() + 1);
				String time = MobEffectUtil.formatDuration(e, 1.0f, tickRate).getString();
				rows.add(new String[]{name, time});
				nameW = Math.max(nameW, SdfFont.MEDIUM.width(name, size));
				timeW = Math.max(timeW, SdfFont.MEDIUM.width(time, size));
			}
			float w = Math.max(96, 7 + 12 + nameW + 10 + timeW + 7);
			float h = HEADER + Math.max(1, rows.size()) * ROW + 5;
			HudStyle.card(g, 0, 0, w, h);
			Ui.icon(g, Icons.FLASK, 11, 8, 6.5f, Theme.first());
			Ui.text(g, SdfFont.BOLD, "Эффекты", 18, 4.5f, size, Theme.TEXT);
			if (!effects.isEmpty()) {
				String n = String.valueOf(effects.size());
				Ui.textRight(g, SdfFont.MEDIUM, n, w - 7, 4.5f, 6, Theme.TEXT_DIM);
			}
			Ui.rect(g, 7, HEADER - 1, w - 14, 1, 0, 0x10FFFFFF);
			if (effects.isEmpty()) {
				Ui.text(g, SdfFont.MEDIUM, "Нет активных", 7, HEADER + 3, size, Theme.TEXT_DIM);
				setSize(Math.round(w), Math.round(h));
				return;
			}
			float y = HEADER + 2;
			for (int i = 0; i < effects.size(); i++) {
				MobEffectInstance e = effects.get(i);
				g.pose().pushMatrix();
				g.pose().translate(6, y + 1.5f);
				g.pose().scale(10 / 18f, 10 / 18f);
				g.blitSprite(RenderPipelines.GUI_TEXTURED, Gui.getMobEffectSprite(e.getEffect()), 0, 0, 18, 18);
				g.pose().popMatrix();
				Ui.text(g, SdfFont.MEDIUM, rows.get(i)[0], 19, y + 3, size, Theme.TEXT);
				// последние 10 секунд таймер мигает цветом темы
				boolean ending = e.endsWithin(200) && (System.currentTimeMillis() / 400) % 2 == 0;
				int tc = ending ? Theme.first() : ColorUtil.lerp(Theme.TEXT_DIM, Theme.TEXT_2, 0.5f);
				Ui.textRight(g, SdfFont.MEDIUM, rows.get(i)[1], w - 7, y + 3, size, tc);
				y += ROW;
			}
			setSize(Math.round(w), Math.round(h));
		}

		private static String roman(int n) {
			return switch (n) {
				case 2 -> "II";
				case 3 -> "III";
				case 4 -> "IV";
				case 5 -> "V";
				default -> String.valueOf(n);
			};
		}
	}
}
