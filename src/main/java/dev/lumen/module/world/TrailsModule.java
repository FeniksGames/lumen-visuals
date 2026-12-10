package dev.lumen.module.world;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.EffectTexture;
import dev.lumen.render.GlowParticle;
import dev.lumen.render.ParticleSystem;
import dev.lumen.render.WorldRenderer3D;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.ModeSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import dev.lumen.util.Visibility;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Шлейф за игроком: вертикальная шторка вдоль пути (от ног вверх, сверху тает).
 * Свой шлейф виден только с видом от 3-го лица. У камеры шторка гаснет,
 * чтобы чужой хвост не вставал стеной перед глазами, когда идёшь следом.
 */
public class TrailsModule extends Module {
	public final ModeSetting mode = add(new ModeSetting("Режим", "Лента", "Лента", "Частицы").describe("«Лента» — светящаяся шторка вдоль пути, «Частицы» — след из огоньков."));
	public final SliderSetting length = add(new SliderSetting("Длина", 20, 5, 60, 1).describe("Длина шлейфа."));
	public final SliderSetting size = add(new SliderSetting("Высота шторки", 0.8, 0.1, 2.0, 0.05).describe("Высота шторки в блоках."));
	public final SliderSetting height = add(new SliderSetting("Высота над ногами", 0.1, 0.0, 1.8, 0.05).describe("На какой высоте над землёй начинается шлейф."));
	public final BoolSetting others = add(new BoolSetting("Другие игроки", false).describe("Шлейф и за другими игроками."));
	public final SliderSetting brightness = add(new SliderSetting("Яркость", 0.8, 0.2, 1.0, 0.05).describe("Яркость шлейфа."));

	private final Map<UUID, Deque<Vec3>> history = new HashMap<>();
	private final ParticleSystem particles = new ParticleSystem(1200);

	public TrailsModule() {
		super("Trails", "Светящийся шлейф за игроком", Category.WORLD);
		about("За игроком тянется светящаяся шторка или след из огоньков. Свой шлейф виден с вида от третьего лица.");
	}

	@Override
	public void onTick() {
		if (mc.level == null || mc.player == null) return;
		int max = length.getInt();
		ThreadLocalRandom rnd = ThreadLocalRandom.current();
		for (Player p : mc.level.players()) {
			if (p != mc.player && !others.isOn()) continue;
			if (Visibility.hidden(p)) { // невидимку не палим — и старый хвост выкидываем
				history.remove(p.getUUID());
				continue;
			}
			Deque<Vec3> h = history.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
			Vec3 pos = p.position().add(0, height.get(), 0);
			// стоим на месте — хвост постепенно «втягивается»
			if (h.isEmpty() || h.peekFirst().distanceToSqr(pos) > 1e-4) h.addFirst(pos);
			else if (!h.isEmpty()) h.pollLast();
			while (h.size() > max) h.pollLast();

			if (mode.is("Частицы") && (p != mc.player || !mc.options.getCameraType().isFirstPerson())) {
				Vec3 m = p.getDeltaMovement();
				if (m.horizontalDistanceSqr() > 0.001) {
					GlowParticle gp = new GlowParticle(pos.x + rnd.nextGaussian() * 0.1, pos.y + rnd.nextDouble(0, 0.3),
							pos.z + rnd.nextGaussian() * 0.1, max, (float) (size.get() * 0.3), rnd.nextDouble(), EffectTexture.GLOW);
					gp.velocity(rnd.nextGaussian() * 0.01, 0.01, rnd.nextGaussian() * 0.01);
					gp.fadeIn = 0.05f;
					gp.fadeOut = 0.8f;
					particles.add(gp);
				}
			}
		}
		// чистим историю ушедших игроков
		Iterator<UUID> it = history.keySet().iterator();
		while (it.hasNext()) {
			UUID id = it.next();
			if (mc.level.getPlayerByUUID(id) == null) it.remove();
		}
		particles.tick();
	}

	@Override
	protected void onDisable() {
		history.clear();
		particles.clear();
	}

	@Override
	public void onWorldRender(WorldRenderer3D r) {
		if (mode.is("Частицы")) {
			particles.render(r, brightness.getFloat());
			return;
		}
		if (mc.level == null || mc.player == null) return;
		float pt = r.partialTick();
		int a = Math.round(255 * brightness.getFloat());
		Vec3 cam = r.camera().position();
		for (Player p : mc.level.players()) {
			if (p == mc.player && mc.options.getCameraType().isFirstPerson()) continue;
			if (Visibility.hidden(p)) continue;
			Deque<Vec3> h = history.get(p.getUUID());
			if (h == null || h.size() < 2) continue;
			// голова ленты — интерполированная позиция, чтобы не отставала от игрока
			Vec3[] pts = new Vec3[h.size() + 1];
			pts[0] = p.getPosition(pt).add(0, height.get(), 0);
			int i = 1;
			for (Vec3 v : h) pts[i++] = v;
			int n = pts.length;
			r.curtain(pts, size.get(), idx -> {
				float tail = 1f - idx / (float) (n - 1);
				return ColorUtil.withAlpha(Theme.gradient(idx * 0.03), Math.round(a * tail * nearFade(pts[idx], cam)));
			}, 0f);
		}
	}

	/** 0 вплотную к камере → 1 дальше ~2.5 блоков: шторка не лезет в лицо. */
	private static float nearFade(Vec3 p, Vec3 cam) {
		double dx = p.x - cam.x, dz = p.z - cam.z;
		float d = (float) Math.sqrt(dx * dx + dz * dz);
		float k = Math.max(0f, Math.min(1f, (d - 0.6f) / 1.9f));
		return k * k * (3 - 2 * k);
	}
}
