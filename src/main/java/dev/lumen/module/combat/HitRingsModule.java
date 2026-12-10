package dev.lumen.module.combat;

import dev.lumen.combat.TargetTracker;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.WorldRenderer3D;
import dev.lumen.setting.ModeSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Светящиеся кольца при ударе.
 * «Поток» — цепочка колец летит от тебя к цели (как на скрине),
 * «Взрыв» — кольца расходятся от цели в случайных плоскостях.
 */
public class HitRingsModule extends Module {
	public final ModeSetting mode = add(new ModeSetting("Режим", "Поток", "Поток", "Взрыв").describe("«Поток» — кольца летят цепочкой от руки к цели. «Взрыв» — разлетаются вокруг цели в разные стороны."));
	public final SliderSetting count = add(new SliderSetting("Количество", 5, 1, 12, 1).describe("Сколько колец за один удар."));
	public final SliderSetting size = add(new SliderSetting("Размер", 0.5, 0.2, 1.5, 0.05).describe("Размер колец."));
	public final SliderSetting thickness = add(new SliderSetting("Толщина", 0.08, 0.02, 0.3, 0.01).describe("Толщина линии кольца."));
	public final SliderSetting lifetime = add(new SliderSetting("Время жизни", 12, 4, 40, 1).describe("Сколько видно кольца, в тиках (20 тиков = 1 секунда)."));
	public final SliderSetting brightness = add(new SliderSetting("Яркость", 1.0, 0.2, 1.0, 0.05).describe("Яркость колец."));

	private record Ring(Vec3 pos, Vector3f u, Vector3f v, double radius, int delay, int life, double colorOffset) {
	}

	private final List<Ring> rings = new ArrayList<>();
	private final List<Integer> ages = new ArrayList<>();

	public HitRingsModule() {
		super("HitRings", "Светящиеся кольца при ударе", Category.COMBAT);
		about("При ударе появляются светящиеся кольца в цветах темы.");
		setEnabledSilently(true);
		TargetTracker.onHit(this::onHit);
	}

	private void onHit(Entity target) {
		if (!isEnabled() || mc.player == null) return;
		Vec3 eye = mc.player.getEyePosition();
		Vec3 center = target.getBoundingBox().getCenter();
		int n = count.getInt();
		int life = lifetime.getInt();
		ThreadLocalRandom rnd = ThreadLocalRandom.current();

		if (mode.is("Поток")) {
			// старт чуть ниже глаз и вправо — «из руки»
			Vec3 look = mc.player.getLookAngle();
			Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
			Vec3 start = eye.add(look.scale(0.6)).add(right.scale(0.25)).add(0, -0.25, 0);
			Vec3 dir = center.subtract(start);
			Vector3f[] basis = basis(dir);
			for (int i = 0; i < n; i++) {
				double t = n == 1 ? 1 : (i + 1) / (double) n;
				Vec3 p = start.add(dir.scale(t));
				add(new Ring(p, basis[0], basis[1], size.get() * (0.6 + 0.4 * t), i, life, i * 0.12));
			}
		} else {
			for (int i = 0; i < n; i++) {
				Vec3 dir = new Vec3(rnd.nextDouble(-1, 1), rnd.nextDouble(-1, 1), rnd.nextDouble(-1, 1));
				if (dir.lengthSqr() < 1e-4) dir = new Vec3(0, 1, 0);
				Vector3f[] basis = basis(dir);
				add(new Ring(center, basis[0], basis[1], size.get() * 1.4, i / 2, life, i * 0.15));
			}
		}
	}

	private void add(Ring r) {
		if (rings.size() > 200) {
			rings.remove(0);
			ages.remove(0);
		}
		rings.add(r);
		ages.add(0);
	}

	/** Два перпендикулярных к dir единичных вектора — плоскость кольца. */
	static Vector3f[] basis(Vec3 dir) {
		Vector3f d = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z).normalize();
		Vector3f up = Math.abs(d.y) > 0.95f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
		Vector3f u = new Vector3f(d).cross(up).normalize();
		Vector3f v = new Vector3f(u).cross(d).normalize();
		return new Vector3f[]{u, v};
	}

	@Override
	public void onTick() {
		Iterator<Ring> it = rings.iterator();
		int i = 0;
		while (it.hasNext()) {
			Ring r = it.next();
			int age = ages.get(i) + 1;
			if (age > r.delay + r.life) {
				it.remove();
				ages.remove(i);
				continue;
			}
			ages.set(i, age);
			i++;
		}
	}

	@Override
	protected void onDisable() {
		rings.clear();
		ages.clear();
	}

	@Override
	public void onWorldRender(WorldRenderer3D r) {
		float pt = r.partialTick();
		for (int i = 0; i < rings.size(); i++) {
			Ring ring = rings.get(i);
			float age = ages.get(i) + pt - ring.delay;
			if (age < 0) continue;
			float k = Math.min(1f, age / ring.life);
			// быстрое появление, плавное расширение и затухание
			float ease = 1f - (1f - k) * (1f - k);
			double radius = ring.radius * (0.35 + 0.65 * ease);
			float alpha = (k < 0.15f ? k / 0.15f : 1f - (k - 0.15f) / 0.85f) * brightness.getFloat();
			int a = Math.round(255 * Math.max(0, alpha));
			if (a < 3) continue;
			double off = ring.colorOffset;
			r.ring(ring.pos, ring.u, ring.v, radius, thickness.get() * (1.2 - 0.5 * ease), 40,
					seg -> ColorUtil.withAlpha(Theme.gradient(off + seg / 40.0), a), true);
		}
	}
}
