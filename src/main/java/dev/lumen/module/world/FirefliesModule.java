package dev.lumen.module.world;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.EffectTexture;
import dev.lumen.render.GlowParticle;
import dev.lumen.render.ParticleSystem;
import dev.lumen.render.WorldRenderer3D;
import dev.lumen.setting.SliderSetting;
import net.minecraft.core.BlockPos;

import java.util.concurrent.ThreadLocalRandom;

/** Светлячки: мерцающие огоньки, которые медленно летают вокруг игрока. */
public class FirefliesModule extends Module {
	public final SliderSetting count = add(new SliderSetting("Количество", 60, 10, 300, 5).describe("Сколько светлячков летает вокруг."));
	public final SliderSetting radius = add(new SliderSetting("Радиус", 10, 3, 24, 1).describe("На каком расстоянии от тебя они летают."));
	public final SliderSetting size = add(new SliderSetting("Размер", 0.22, 0.05, 0.6, 0.01).describe("Размер светлячка."));
	public final SliderSetting speed = add(new SliderSetting("Скорость", 1.0, 0.1, 3.0, 0.1).describe("Как быстро они летают."));
	public final SliderSetting brightness = add(new SliderSetting("Яркость", 0.9, 0.1, 1.0, 0.05).describe("Яркость мерцания."));

	private final ParticleSystem particles = new ParticleSystem(600);

	public FirefliesModule() {
		super("Fireflies", "Мерцающие светлячки вокруг игрока", Category.WORLD);
		about("Вокруг тебя летают мерцающие светлячки в цветах темы.");
		setEnabledSilently(true);
	}

	@Override
	public void onTick() {
		if (mc.player == null || mc.level == null) return;
		ThreadLocalRandom rnd = ThreadLocalRandom.current();
		double r = radius.get();
		double sp = 0.02 * speed.get();
		double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();

		// улетевших далеко — гасим, чтобы рой держался рядом
		for (GlowParticle p : particles.list()) {
			double dx = p.x - px, dz = p.z - pz;
			if (dx * dx + dz * dz > r * r * 2.2 && p.age < p.maxAge - 20) p.age = p.maxAge - 20;
			// броуновское блуждание
			p.vx += rnd.nextGaussian() * sp * 0.35;
			p.vy += rnd.nextGaussian() * sp * 0.25;
			p.vz += rnd.nextGaussian() * sp * 0.35;
		}
		particles.tick();

		// досыпаем до нужного количества — по нескольку за тик, чтобы не появлялись разом
		int need = count.getInt() - particles.size();
		for (int i = 0; i < Math.min(need, 4); i++) {
			double x = px + rnd.nextDouble(-r, r);
			double z = pz + rnd.nextDouble(-r, r);
			double y = py + rnd.nextDouble(-1.0, 4.0);
			BlockPos pos = BlockPos.containing(x, y, z);
			if (!mc.level.getBlockState(pos).isAir()) continue; // не спавним внутри блоков
			GlowParticle p = new GlowParticle(x, y, z, rnd.nextInt(80, 220),
					(float) (size.get() * rnd.nextDouble(0.6, 1.3)), rnd.nextDouble(0, 1), EffectTexture.GLOW);
			p.drag = 0.9f;
			p.twinkle = 0.6f;
			p.fadeIn = 0.2f;
			p.fadeOut = 0.3f;
			particles.add(p);
		}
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
