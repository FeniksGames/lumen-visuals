package dev.lumen.module.view;

import dev.lumen.hud.HudElement;
import dev.lumen.hud.HudManager;
import dev.lumen.hud.HudStyle;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.util.Theme;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Locale;

/**
 * Зум, пока держишь клавишу (C, меняется в настройках управления Minecraft). Плавно приближает,
 * колесо мыши меняет силу, мышь замедляется вместе с зумом. FOV меняет GameRendererMixin,
 * мышь и колесо — MouseHandlerMixin.
 */
public class ZoomModule extends Module {
	private static final double MIN = 1.5, MAX = 50;

	/** Клавиша зума — регистрирует LumenClient (её видно в «Управлении» Minecraft). */
	public static KeyMapping key;
	/** Тест: зум «зажат» без клавиатуры. */
	public static boolean forceHeld;

	public final SliderSetting strength = add(new SliderSetting("Приближение", 4, MIN, MAX, 0.5)
			.describe("Во сколько раз приближать. Колесо мыши во время зума меняет силу, отпустил клавишу — вернётся это значение."));
	public final SliderSetting speed = add(new SliderSetting("Скорость анимации", 5, 1, 10, 1)
			.describe("Как быстро камера приближается и отдаляется. 10 — почти мгновенно."));
	public final BoolSetting wheel = add(new BoolSetting("Колесо меняет зум", true)
			.describe("Пока держишь клавишу, колесо мыши приближает и отдаляет вместо смены слота."));
	public final BoolSetting slowMouse = add(new BoolSetting("Медленнее мышь", true)
			.describe("Чувствительность мыши падает вместе с зумом — легче навестись на далёкое."));
	public final BoolSetting cinematic = add(new BoolSetting("Плавная камера", false)
			.describe("Во время зума камера двигается кинематографично, с инерцией."));

	/** Текущий множитель (1 — без зума) и сила этого нажатия (колесо меняет её, а не настройку). */
	private float current = 1;
	private double level;
	private boolean wasHeld, savedSmooth;
	private long lastFrame;

	public ZoomModule() {
		super("Zoom", "Приближение на клавишу C", Category.VIEW);
		about("Держишь C — камера плавно приближается, отпустил — возвращается. Колесо мыши меняет силу зума, "
				+ "мышь замедляется, чтобы было легче целиться. Клавиша меняется в настройках управления Minecraft.");
		setEnabledSilently(true);
		HudManager.register(new Element(this));
	}

	/** Клавиша зажата в игре (не в чате и не в меню). */
	public boolean held() {
		return isEnabled() && mc.screen == null && mc.player != null && (forceHeld || key != null && key.isDown());
	}

	/** Зум сейчас виден (в том числе анимация отдаления). */
	public boolean active() {
		return current > 1.001f;
	}

	public float factor() {
		return current;
	}

	/** Множитель FOV (1 — без изменений). Зовётся из GameRenderer каждый кадр, иногда не раз. */
	public float fovMultiplier() {
		long now = System.nanoTime();
		float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;
		boolean held = held();
		if (held && !wasHeld) {
			level = strength.get();
			if (cinematic.isOn()) {
				savedSmooth = mc.options.smoothCamera;
				mc.options.smoothCamera = true;
			}
		} else if (!held && wasHeld && cinematic.isOn()) {
			mc.options.smoothCamera = savedSmooth;
		}
		wasHeld = held;
		float target = held ? (float) level : 1f;
		// экспонента по времени кадра — скорость анимации не зависит от FPS
		float k = 1 - (float) Math.exp(-dt * speed.get() * 3);
		current += (target - current) * k;
		if (Math.abs(target - current) < 0.002f) current = target;
		return 1f / current;
	}

	/** Колесо во время зума: true — прокрутку съели (слот не меняем). */
	public boolean onScroll(double amount) {
		if (!held() || !wheel.isOn() || amount == 0) return false;
		level = Math.max(MIN, Math.min(MAX, level * (amount > 0 ? 1.25 : 0.8)));
		return true;
	}

	/** Чувствительность мыши во время зума. */
	public double mouseScale() {
		return active() && slowMouse.isOn() ? 1.0 / current : 1.0;
	}

	@Override
	protected void onDisable() {
		if (wasHeld && cinematic.isOn()) mc.options.smoothCamera = savedSmooth;
		wasHeld = false;
		current = 1;
	}

	/** «×4.0» под прицелом, пока зум виден. */
	private static final class Element extends HudElement {
		private final ZoomModule m;

		Element(ZoomModule m) {
			super("zoom", m, (sw, sh) -> new float[]{sw / 2f - 14, sh / 2f + 12});
			this.m = m;
		}

		@Override
		public boolean isActive() {
			return super.isActive() && m.active();
		}

		@Override
		public void render(GuiGraphics g, DeltaTracker delta, boolean editor) {
			String t = "×" + String.format(Locale.ROOT, "%.1f", m.held() ? m.level : m.current);
			float w = SdfFont.BOLD.width(t, 6.5f) + 10;
			HudStyle.card(g, 0, 0, w, 12);
			Ui.text(g, SdfFont.BOLD, t, 5, 2.75f, 6.5f, Theme.first());
			setSize(Math.round(w), 12);
		}
	}
}
