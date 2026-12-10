package dev.lumen.render.ui;

/**
 * Плавное значение: каждый кадр подтягивается к цели по экспоненте,
 * поэтому скорость не зависит от FPS.
 */
public final class Anim {
	private float value;
	private long last = System.nanoTime();

	public Anim(float initial) {
		this.value = initial;
	}

	/** Подтянуть к target и вернуть текущее значение. speed ~ 10..20 — быстро. */
	public float update(float target, float speed) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - last) / 1e9f);
		last = now;
		value = approach(value, target, dt, speed);
		return value;
	}

	public float get() {
		return value;
	}

	public void set(float v) {
		value = v;
		last = System.nanoTime();
	}

	public static float approach(float cur, float target, float dt, float speed) {
		float k = 1f - (float) Math.exp(-speed * dt);
		float next = cur + (target - cur) * k;
		return Math.abs(target - next) < 0.001f ? target : next;
	}

	public static float easeOutCubic(float t) {
		t = clamp01(t);
		float u = 1f - t;
		return 1f - u * u * u;
	}

	public static float easeOutBack(float t) {
		t = clamp01(t);
		float c1 = 1.4f, c3 = c1 + 1f;
		float u = t - 1f;
		return 1f + c3 * u * u * u + c1 * u * u;
	}

	public static float clamp01(float t) {
		return Math.max(0f, Math.min(1f, t));
	}
}
