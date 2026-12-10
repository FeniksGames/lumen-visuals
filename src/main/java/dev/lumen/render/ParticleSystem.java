package dev.lumen.render;

import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Набор своих частиц: тик + отрисовка. У каждого модуля свой экземпляр. */
public final class ParticleSystem {
	private final List<GlowParticle> particles = new ArrayList<>();
	private final int limit;

	public ParticleSystem(int limit) {
		this.limit = limit;
	}

	public void add(GlowParticle p) {
		if (particles.size() >= limit) particles.remove(0);
		particles.add(p);
	}

	public int size() {
		return particles.size();
	}

	public List<GlowParticle> list() {
		return particles;
	}

	public void clear() {
		particles.clear();
	}

	public void tick() {
		Level level = Minecraft.getInstance().level;
		Iterator<GlowParticle> it = particles.iterator();
		while (it.hasNext()) {
			GlowParticle p = it.next();
			double ox = p.x, oy = p.y, oz = p.z;
			p.tick();
			if (p.collide && level != null && solid(level, p.x, p.y, p.z)) {
				// простая коллизия: откатываемся и гасим скорость по оси, где врезались
				if (solid(level, ox, p.y, oz)) {
					p.y = oy;
					p.vy = -p.vy * 0.35;
					p.vx *= 0.7;
					p.vz *= 0.7;
				}
				if (solid(level, p.x, oy, oz)) {
					p.x = ox;
					p.vx = -p.vx * 0.35;
				}
				if (solid(level, ox, oy, p.z)) {
					p.z = oz;
					p.vz = -p.vz * 0.35;
				}
			}
			if (p.isDead()) it.remove();
		}
	}

	private static boolean solid(Level level, double x, double y, double z) {
		BlockPos pos = BlockPos.containing(x, y, z);
		BlockState state = level.getBlockState(pos);
		return !state.isAir() && !state.getCollisionShape(level, pos).isEmpty();
	}

	/** brightness — множитель альфы (настройка «Яркость» у модулей). */
	public void render(WorldRenderer3D r, float brightness) {
		float pt = r.partialTick();
		for (GlowParticle p : particles) {
			float a = p.alpha(pt) * brightness;
			if (a <= 0.01f) continue;
			int color = ColorUtil.withAlpha(Theme.gradient(p.colorOffset), Math.round(255 * Math.min(1f, a)));
			r.billboard(p.texture, p.lerpX(pt), p.lerpY(pt), p.lerpZ(pt), p.size, p.lerpRotation(pt), color);
		}
	}
}
