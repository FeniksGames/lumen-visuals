package dev.lumen.render;

/**
 * Своя лёгкая частица (не ванильная Particle): обновляется в тике, рисуется
 * билбордом с аддитивным свечением. Позиция интерполируется между тиками.
 */
public class GlowParticle {
	public double x, y, z;
	public double prevX, prevY, prevZ;
	public double vx, vy, vz;
	public int age;
	public final int maxAge;
	public float size;
	public float gravity;
	public float drag = 0.96f;
	public float rotation;
	public float rotationSpeed;
	public float prevRotation;
	/** Сдвиг по градиенту темы — чтобы частицы были разных оттенков. */
	public final double colorOffset;
	public final EffectTexture texture;
	/** Время появления/исчезновения в долях жизни. */
	public float fadeIn = 0.15f;
	public float fadeOut = 0.4f;
	/** Мерцание (для светлячков): амплитуда 0..1. */
	public float twinkle;
	public final float twinklePhase = (float) (Math.random() * Math.PI * 2);
	public boolean collide = true;

	public GlowParticle(double x, double y, double z, int maxAge, float size, double colorOffset, EffectTexture texture) {
		this.x = this.prevX = x;
		this.y = this.prevY = y;
		this.z = this.prevZ = z;
		this.maxAge = Math.max(1, maxAge);
		this.size = size;
		this.colorOffset = colorOffset;
		this.texture = texture;
	}

	public GlowParticle velocity(double vx, double vy, double vz) {
		this.vx = vx;
		this.vy = vy;
		this.vz = vz;
		return this;
	}

	public void tick() {
		prevX = x;
		prevY = y;
		prevZ = z;
		prevRotation = rotation;
		age++;
		vy -= gravity;
		vx *= drag;
		vy *= drag;
		vz *= drag;
		x += vx;
		y += vy;
		z += vz;
		rotation += rotationSpeed;
	}

	public boolean isDead() {
		return age >= maxAge;
	}

	/** Прозрачность 0..1 с учётом появления, затухания и мерцания. */
	public float alpha(float partial) {
		float life = Math.min(1f, (age + partial) / maxAge);
		float a = 1f;
		if (life < fadeIn) a = life / fadeIn;
		else if (life > 1f - fadeOut) a = (1f - life) / fadeOut;
		if (twinkle > 0) {
			float t = (age + partial) * 0.15f + twinklePhase;
			a *= 1f - twinkle * (0.5f + 0.5f * (float) Math.sin(t));
		}
		return Math.max(0f, Math.min(1f, a));
	}

	public double lerpX(float p) {
		return prevX + (x - prevX) * p;
	}

	public double lerpY(float p) {
		return prevY + (y - prevY) * p;
	}

	public double lerpZ(float p) {
		return prevZ + (z - prevZ) * p;
	}

	public float lerpRotation(float p) {
		return prevRotation + (rotation - prevRotation) * p;
	}
}
