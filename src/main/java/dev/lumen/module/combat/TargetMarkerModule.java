package dev.lumen.module.combat;

import dev.lumen.combat.TargetTracker;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.EffectTexture;
import dev.lumen.render.WorldRenderer3D;
import dev.lumen.setting.ModeSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Маркер вокруг того, кого ты бьёшь. Рисуется с тестом глубины —
 * за стеной маркер не виден (это не ESP).
 */
public class TargetMarkerModule extends Module {
	public final ModeSetting mode = add(new ModeSetting("Режим", "Круг", "Круг", "Призраки", "Метка").describe("«Круг» — кольцо ездит вверх-вниз по цели. «Призраки» — огоньки кружат вокруг. «Метка» — пульсирующий знак перед целью."));
	public final SliderSetting speed = add(new SliderSetting("Скорость", 1.0, 0.2, 3.0, 0.1).describe("Скорость движения метки."));
	public final SliderSetting size = add(new SliderSetting("Размер", 1.0, 0.5, 2.0, 0.05).describe("Размер метки."));
	public final SliderSetting ghostLength = add(new SliderSetting("Длина хвоста", 14, 4, 30, 1)
			.visibleWhen(() -> mode.is("Призраки")).describe("Длина светящегося хвоста у «призраков»."));
	public final SliderSetting brightness = add(new SliderSetting("Яркость", 1.0, 0.2, 1.0, 0.05).describe("Яркость метки."));

	/** Плавное появление/исчезновение маркера. */
	private float appear;
	private LivingEntity last;
	private long lastFrame = System.nanoTime();

	public TargetMarkerModule() {
		super("TargetMarker", "Маркер на цели, которую бьёшь", Category.COMBAT);
		about("Метка на том, кого ты бьёшь: видно, кто сейчас цель. За стенами не видна — это не ESP.");
		setEnabledSilently(true);
	}

	@Override
	public void onWorldRender(WorldRenderer3D r) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;

		LivingEntity target = TargetTracker.combatTarget();
		appear += ((target != null ? 1f : 0f) - appear) * Math.min(1f, dt * 8f);
		if (target != null) last = target;
		if (appear < 0.02f || last == null || last.isRemoved()) return;

		float pt = r.partialTick();
		Vec3 pos = last.getPosition(pt);
		double w = last.getBbWidth() * size.get();
		double h = last.getBbHeight();
		double time = (System.currentTimeMillis() % 1_000_000L) / 1000.0 * speed.get();
		float alpha = appear * brightness.getFloat();
		// при попадании маркер краснеет на мгновение
		float hurt = last.hurtTime > 0 ? last.hurtTime / 10f : 0f;

		switch (mode.get()) {
			case "Призраки" -> ghosts(r, pos, w, h, time, alpha);
			case "Метка" -> marker(r, pos, w, h, time, alpha, hurt);
			default -> circle(r, pos, w, h, time, alpha, hurt);
		}
	}

	/** Кольцо ходит вверх-вниз по высоте цели, за ним тянется светящаяся «юбка». */
	private void circle(WorldRenderer3D r, Vec3 pos, double w, double h, double time, float alpha, float hurt) {
		double phase = (Math.sin(time * 2.2) + 1) / 2; // 0..1
		double y = h * phase;
		double radius = w * 0.85;
		int a = Math.round(255 * alpha);
		Vec3 c = pos.add(0, y, 0);
		r.horizontalRing(c, radius, 0.06, 48, i -> tint(Theme.gradient(i / 48.0), hurt, a), true);
		// «юбка» тянется туда, откуда кольцо пришло: едет вверх — хвост снизу (высота < 0)
		double vel = Math.cos(time * 2.2);
		double wall = -0.4 * vel;
		if (Math.abs(wall) > 0.02) {
			int wa = Math.round(a * 0.55f);
			r.glowWall(c, radius, wall, 48, i -> tint(Theme.gradient(i / 48.0), hurt, wa));
		}
	}

	/** Три цепочки светящихся шариков кружат вокруг цели в разных плоскостях. */
	private void ghosts(WorldRenderer3D r, Vec3 pos, double w, double h, double time, float alpha) {
		int len = ghostLength.getInt();
		double radius = w * 0.9 + 0.2;
		Vec3 center = pos.add(0, h * 0.55, 0);
		for (int chain = 0; chain < 3; chain++) {
			double tilt = chain * Math.PI / 3;
			for (int i = 0; i < len; i++) {
				double t = time * 3.0 - i * 0.09 + chain * 2.1;
				double x = Math.cos(t) * radius;
				double z = Math.sin(t) * radius;
				// наклоняем орбиту вокруг оси X, затем вращаем вокруг Y — у каждой цепочки свой наклон
				double y = Math.sin(t * 1.3 + chain) * h * 0.35;
				double rx = x * Math.cos(tilt) - z * Math.sin(tilt);
				double rz = x * Math.sin(tilt) + z * Math.cos(tilt);
				float fade = 1f - i / (float) len;
				float s = (float) (0.32 * fade + 0.06) * size.getFloat();
				int col = ColorUtil.withAlpha(Theme.gradient(chain * 0.33 + i * 0.02), Math.round(255 * alpha * fade));
				r.billboard(EffectTexture.GLOW, center.x + rx, center.y + y, center.z + rz, s, 0, col);
			}
		}
	}

	/** Вращающаяся светящаяся метка перед целью (со стороны камеры), пульсирует. */
	private void marker(WorldRenderer3D r, Vec3 pos, double w, double h, double time, float alpha, float hurt) {
		Vec3 mid = pos.add(0, h * 0.5, 0);
		// выносим метку из тела цели к камере, иначе модель её закрывает (тест глубины)
		Vec3 toCam = r.camera().position().subtract(mid);
		double dist = toCam.length();
		Vec3 c = dist > 1e-3 ? mid.add(toCam.scale(Math.min(w * 0.75 + 0.1, dist * 0.5) / dist)) : mid;
		float pulse = (float) (1 + 0.12 * Math.sin(time * 5));
		float s = (float) (0.9 * size.get() * pulse);
		int a = Math.round(255 * alpha);
		int col = tint(Theme.gradient(0), hurt, a);
		r.billboard(EffectTexture.RING, c.x, c.y, c.z, s, (float) (time * 2), col);
		r.billboard(EffectTexture.STAR, c.x, c.y, c.z, s * 0.55f, (float) (-time * 3), tint(Theme.gradient(0.5), hurt, a));
		r.billboard(EffectTexture.GLOW, c.x, c.y, c.z, s * 1.4f, 0, ColorUtil.withAlpha(Theme.gradient(0.25), Math.round(a * 0.5f)));
	}

	private static int tint(int color, float hurt, int alpha) {
		int c = hurt > 0 ? ColorUtil.lerp(color, 0xFFFF3030, hurt) : color;
		return ColorUtil.withAlpha(c, alpha);
	}
}
