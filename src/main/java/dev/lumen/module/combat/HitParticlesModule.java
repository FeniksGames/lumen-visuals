package dev.lumen.module.combat;

import dev.lumen.combat.TargetTracker;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.EffectTexture;
import dev.lumen.render.GlowParticle;
import dev.lumen.render.ParticleSystem;
import dev.lumen.render.WorldRenderer3D;
import dev.lumen.setting.ModeSetting;
import dev.lumen.setting.SliderSetting;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

import java.util.concurrent.ThreadLocalRandom;

/** Вспышка светящихся частиц на цели при ударе. */
public class HitParticlesModule extends Module {
	public final ModeSetting shape = add(new ModeSetting("Форма", "Свечение", "Свечение", "Звёзды", "Сердца", "Микс").describe("Какие частицы: мягкое свечение, звёздочки, сердечки или всё вперемешку."));
	public final SliderSetting amount = add(new SliderSetting("Количество", 14, 2, 60, 1).describe("Сколько частиц вылетает за один удар."));
	public final SliderSetting size = add(new SliderSetting("Размер", 0.18, 0.05, 0.6, 0.01).describe("Размер одной частицы."));
	public final SliderSetting speed = add(new SliderSetting("Разлёт", 0.15, 0.02, 0.5, 0.01).describe("С какой скоростью частицы разлетаются от цели."));
	public final SliderSetting gravity = add(new SliderSetting("Гравитация", 0.01, 0.0, 0.05, 0.002).describe("Насколько сильно частицы падают вниз. 0 — парят на месте."));
	public final SliderSetting lifetime = add(new SliderSetting("Время жизни", 30, 8, 100, 1).describe("Сколько живёт частица, в тиках (20 тиков = 1 секунда)."));
	public final SliderSetting brightness = add(new SliderSetting("Яркость", 1.0, 0.2, 1.0, 0.05).describe("Яркость частиц."));

	private static final EffectTexture[] MIX = {EffectTexture.GLOW, EffectTexture.STAR, EffectTexture.HEART};

	private final ParticleSystem particles = new ParticleSystem(1500);

	public HitParticlesModule() {
		super("HitParticles", "Светящиеся частицы на цели при ударе", Category.COMBAT);
		about("При ударе из цели вылетают светящиеся частицы в цветах темы. Видишь только ты.");
		TargetTracker.onHit(this::onHit);
	}

	private void onHit(Entity target) {
		if (!isEnabled()) return;
		ThreadLocalRandom rnd = ThreadLocalRandom.current();
		AABB box = target.getBoundingBox();
		int n = amount.getInt();
		double sp = speed.get();
		for (int i = 0; i < n; i++) {
			double x = rnd.nextDouble(box.minX, box.maxX);
			double y = rnd.nextDouble(box.minY + box.getYsize() * 0.2, box.maxY);
			double z = rnd.nextDouble(box.minZ, box.maxZ);
			EffectTexture tex = switch (shape.get()) {
				case "Звёзды" -> EffectTexture.STAR;
				case "Сердца" -> EffectTexture.HEART;
				case "Микс" -> MIX[rnd.nextInt(MIX.length)];
				default -> EffectTexture.GLOW;
			};
			float s = (float) (size.get() * rnd.nextDouble(0.6, 1.3));
			// у текстурных форм размер чуть больше, чтобы читались
			if (tex != EffectTexture.GLOW) s *= 1.3f;
			GlowParticle p = new GlowParticle(x, y, z, (int) (lifetime.get() * rnd.nextDouble(0.7, 1.2)), s,
					rnd.nextDouble(0, 1), tex);
			p.velocity(rnd.nextGaussian() * sp, rnd.nextDouble(0.3, 1.0) * sp * 1.2, rnd.nextGaussian() * sp);
			p.gravity = gravity.getFloat();
			p.drag = 0.92f;
			p.fadeIn = 0.05f;
			p.fadeOut = 0.5f;
			if (tex != EffectTexture.GLOW) {
				p.rotation = (float) rnd.nextDouble(0, Math.PI * 2);
				p.rotationSpeed = (float) rnd.nextGaussian() * 0.15f;
			}
			particles.add(p);
		}
	}

	@Override
	public void onTick() {
		particles.tick();
	}

	@Override
	protected void onDisable() {
		particles.clear();
	}

	@Override
	public void onWorldRender(WorldRenderer3D r) {
		particles.render(r, brightness.getFloat());
	}
}
