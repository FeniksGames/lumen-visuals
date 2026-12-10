package dev.lumen.module.hud;

import dev.lumen.hud.HudElement;
import dev.lumen.hud.HudManager;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.setting.BoolSetting;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

public class KeystrokesModule extends Module {
	public final BoolSetting showMouse = add(new BoolSetting("Кнопки мыши", true).describe("Показывать ЛКМ и ПКМ."));
	public final BoolSetting showCps = add(new BoolSetting("CPS", true).describe("Писать на кнопках мыши, сколько кликов в секунду."));
	public final BoolSetting showSpace = add(new BoolSetting("Пробел", true).describe("Показывать полоску пробела (прыжок)."));

	public KeystrokesModule() {
		super("Keystrokes", "Нажатия WASD, мыши и пробела", Category.HUD);
		about("Какие клавиши движения и кнопки мыши сейчас нажаты, плюс клики в секунду. Удобно для видео.");
		HudManager.register(new Element(this));
	}

	private static final class Element extends HudElement {
		private static final float KEY = 20;
		private static final float GAP = 2.5f;
		private final KeystrokesModule m;
		private final Map<KeyMapping, Float> glow = new HashMap<>();
		private final Deque<Long> leftClicks = new ArrayDeque<>();
		private final Deque<Long> rightClicks = new ArrayDeque<>();
		private boolean wasLeft, wasRight;
		private long lastFrame = System.nanoTime();

		Element(KeystrokesModule m) {
			super("keystrokes", m, (sw, sh) -> new float[]{sw, sh - 40}); // правый нижний угол
			this.m = m;
		}

		@Override
		public void render(GuiGraphics g, DeltaTracker delta, boolean editor) {
			long now = System.nanoTime();
			float dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
			lastFrame = now;
			var o = mc.options;

			// CPS считаем по переходам «не нажата → нажата» за последнюю секунду
			long ms = System.currentTimeMillis();
			boolean l = o.keyAttack.isDown(), r = o.keyUse.isDown();
			if (l && !wasLeft) leftClicks.add(ms);
			if (r && !wasRight) rightClicks.add(ms);
			wasLeft = l;
			wasRight = r;
			while (!leftClicks.isEmpty() && ms - leftClicks.peekFirst() > 1000) leftClicks.pollFirst();
			while (!rightClicks.isEmpty() && ms - rightClicks.peekFirst() > 1000) rightClicks.pollFirst();

			float x0 = KEY + GAP;
			key(g, o.keyUp, "W", null, x0, 0, KEY, KEY, dt);
			key(g, o.keyLeft, "A", null, 0, KEY + GAP, KEY, KEY, dt);
			key(g, o.keyDown, "S", null, x0, KEY + GAP, KEY, KEY, dt);
			key(g, o.keyRight, "D", null, x0 * 2, KEY + GAP, KEY, KEY, dt);
			float y = (KEY + GAP) * 2;
			float full = KEY * 3 + GAP * 2;
			if (m.showMouse.isOn()) {
				float half = (full - GAP) / 2;
				String lc = m.showCps.isOn() ? leftClicks.size() + " CPS" : null;
				String rc = m.showCps.isOn() ? rightClicks.size() + " CPS" : null;
				key(g, o.keyAttack, "ЛКМ", lc, 0, y, half, KEY, dt);
				key(g, o.keyUse, "ПКМ", rc, half + GAP, y, full - half - GAP, KEY, dt);
				y += KEY + GAP;
			}
			if (m.showSpace.isOn()) {
				key(g, o.keyJump, null, null, 0, y, full, 11, dt);
				y += 11 + GAP;
			}
			setSize(Math.round(full), Math.round(y - GAP));
		}

		/** label == null — рисуем полоску пробела. sub — мелкая подпись (CPS). */
		private void key(GuiGraphics g, KeyMapping km, String label, String sub, float x, float y, float w, float h, float dt) {
			float cur = glow.getOrDefault(km, 0f);
			float target = km.isDown() ? 1f : 0f;
			cur += (target - cur) * Math.min(1f, dt * 20f);
			glow.put(km, cur);

			int c1 = Theme.gradient((x + y) * 0.004), c2 = Theme.gradient((x + y) * 0.004 + 0.3);
			if (cur > 0.02f) Ui.shadow(g, x, y, w, h, 5, 6, ColorUtil.withAlpha(c1, Math.round(0x70 * cur)));
			Ui.rect(g, x, y, w, h, 5, Theme.HUD_BG);
			if (cur > 0.01f) Ui.gradientV(g, x, y, w, h, 5, ColorUtil.withAlpha(c1, Math.round(0xE0 * cur)), ColorUtil.withAlpha(c2, Math.round(0xE0 * cur)));
			Ui.outline(g, x, y, w, h, 5, 1, ColorUtil.lerp(Theme.HUD_BORDER, 0x40FFFFFF, cur));
			int tc = ColorUtil.lerp(Theme.TEXT, 0xFF0B0C11, cur);
			if (label == null) {
				Ui.rect(g, x + w / 2 - 12, y + h / 2 - 0.75f, 24, 1.5f, 0.75f, tc);
				return;
			}
			if (sub == null) {
				Ui.textCentered(g, SdfFont.BOLD, label, x + w / 2, y + (h - 7.5f) / 2, 7.5f, tc);
			} else {
				Ui.textCentered(g, SdfFont.BOLD, label, x + w / 2, y + 3, 6.5f, tc);
				Ui.textCentered(g, SdfFont.MEDIUM, sub, x + w / 2, y + 11.5f, 5f, ColorUtil.fade(tc, 0.75f));
			}
		}
	}
}
