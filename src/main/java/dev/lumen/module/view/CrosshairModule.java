package dev.lumen.module.view;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.ui.Anim;
import dev.lumen.render.ui.Ui;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.ModeSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.util.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.world.level.GameType;

/** Свой прицел. Подменяет ванильный элемент HUD (см. LumenClient). */
public class CrosshairModule extends Module {
	public final ModeSetting style = add(new ModeSetting("Вид", "Крест", "Крест", "Точка", "Круг", "Крест + точка").describe("Форма прицела."));
	public final SliderSetting length = add(new SliderSetting("Длина", 4, 1, 12, 1).describe("Длина палочек креста."));
	public final SliderSetting gap = add(new SliderSetting("Зазор", 2, 0, 10, 1).describe("Пустое место в центре креста."));
	public final SliderSetting thickness = add(new SliderSetting("Толщина", 1, 1, 4, 1).describe("Толщина линий прицела."));
	public final BoolSetting dynamic = add(new BoolSetting("Расходится при движении", true).describe("При беге и прыжках прицел немного расходится."));
	public final BoolSetting attackIndicator = add(new BoolSetting("Индикатор атаки", true).describe("Полоска под прицелом показывает перезарядку удара."));
	public final BoolSetting outline = add(new BoolSetting("Обводка", true).describe("Тёмная обводка — прицел видно и на светлом фоне."));

	private static final int SHADE = 0x90000000;
	private float spread;
	private float attackFade;
	private float px = 0.5f;
	private long lastFrame = System.nanoTime();

	public CrosshairModule() {
		super("Crosshair", "Свой прицел в цветах темы", Category.VIEW);
		about("Свой прицел вместо ванильного: крест, точка или круг в цветах темы, с индикатором атаки.");
	}

	/** Рисовать ли прицел вообще — те же условия, что и у ванильного. */
	public boolean shouldRender() {
		if (mc.player == null || mc.gameMode == null) return false;
		if (!mc.options.getCameraType().isFirstPerson()) return false;
		// в спектаторе прицела нет (ванилла показывает его только над сундуками и т.п.)
		if (mc.gameMode.getPlayerMode() == GameType.SPECTATOR) return false;
		// при включённом 3D-прицеле из F3 рисует ванилла
		return !mc.debugEntries.isCurrentlyEnabled(DebugScreenEntries.THREE_DIMENSIONAL_CROSSHAIR);
	}

	public void render(GuiGraphics g) {
		if (!shouldRender()) return;
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;
		// размер реального пикселя в GUI-единицах: всё прилипает к сетке экрана,
		// иначе тонкие линии на дробных координатах мылятся
		px = 1f / (float) mc.getWindow().getGuiScale();
		float cx = snap(g.guiWidth() / 2f), cy = snap(g.guiHeight() / 2f);
		float t = thickness.getInt();
		float len = length.getInt();

		float target = 0;
		if (dynamic.isOn() && mc.player != null) {
			double v = mc.player.getDeltaMovement().horizontalDistance();
			target = (float) Math.min(6, v * 25) + (mc.player.onGround() ? 0 : 2);
		}
		spread = Anim.approach(spread, target, dt, 14f);
		float gp = snap(gap.getInt() + spread);
		int color = Theme.gradient(0);

		switch (style.get()) {
			case "Точка" -> dot(g, cx, cy, (t + 1) / 2f + 0.5f, color);
			case "Круг" -> ring(g, cx, cy, gp + 3, t, color);
			case "Крест + точка" -> {
				cross(g, cx, cy, gp, len, t, color);
				dot(g, cx, cy, t / 2f + 0.5f, color);
			}
			default -> cross(g, cx, cy, gp, len, t, color);
		}

		// индикатор атаки: плавно появляется и уезжает, заливка — градиент темы
		float k = attackIndicator.isOn() && mc.player != null ? mc.player.getAttackStrengthScale(0f) : 1f;
		attackFade = Anim.approach(attackFade, k < 1f ? 1f : 0f, dt, k < 1f ? 30f : 10f);
		if (attackFade > 0.01f) {
			float w = 18, h = 2, x = snap(cx - w / 2), y = snap(cy + gp + len + 4);
			Ui.setAlpha(attackFade);
			Ui.rect(g, x - 0.5f, y - 0.5f, w + 1, h + 1, 1.5f, SHADE);
			Ui.rect(g, x, y, w, h, 1, 0x50FFFFFF);
			if (k > 0.02f) Ui.gradientH(g, x, y, Math.max(h, w * k), h, 1, Theme.gradient(0), Theme.gradient(0.5));
			Ui.setAlpha(1f);
		}
	}

	private float snap(float v) {
		return Math.round(v / px) * px;
	}

	private void cross(GuiGraphics g, float cx, float cy, float gp, float len, float t, int color) {
		float h = t / 2f, r = t * 0.35f;
		float[][] bars = {
				{cx - h, cy - gp - len, t, len}, // верх
				{cx - h, cy + gp, t, len},       // низ
				{cx - gp - len, cy - h, len, t}, // лево
				{cx + gp, cy - h, len, t}        // право
		};
		if (outline.isOn()) {
			for (float[] b : bars) Ui.rect(g, b[0] - 0.75f, b[1] - 0.75f, b[2] + 1.5f, b[3] + 1.5f, r + 0.75f, SHADE);
		}
		for (float[] b : bars) Ui.rect(g, b[0], b[1], b[2], b[3], r, color);
	}

	private void dot(GuiGraphics g, float cx, float cy, float radius, int color) {
		if (outline.isOn()) Ui.circle(g, cx, cy, radius + 0.75f, SHADE);
		Ui.circle(g, cx, cy, radius, color);
	}

	private void ring(GuiGraphics g, float cx, float cy, float r, float t, int color) {
		float th = Math.max(0.75f, t * 0.75f);
		if (outline.isOn()) Ui.outline(g, cx - r - 0.75f, cy - r - 0.75f, r * 2 + 1.5f, r * 2 + 1.5f, r + 0.75f, th + 1.5f, SHADE);
		Ui.outline(g, cx - r, cy - r, r * 2, r * 2, r, th, color);
		Ui.circle(g, cx, cy, 0.75f, color);
	}
}
