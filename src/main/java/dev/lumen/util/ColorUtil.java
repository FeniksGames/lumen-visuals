package dev.lumen.util;

public final class ColorUtil {
	private ColorUtil() {
	}

	public static int alpha(int c) {
		return (c >>> 24) & 0xFF;
	}

	public static int red(int c) {
		return (c >> 16) & 0xFF;
	}

	public static int green(int c) {
		return (c >> 8) & 0xFF;
	}

	public static int blue(int c) {
		return c & 0xFF;
	}

	public static int argb(int a, int r, int g, int b) {
		return (clamp(a) << 24) | (clamp(r) << 16) | (clamp(g) << 8) | clamp(b);
	}

	public static int withAlpha(int c, int a) {
		return (clamp(a) << 24) | (c & 0xFFFFFF);
	}

	/** Умножить текущую альфу цвета на коэффициент 0..1. */
	public static int fade(int c, float factor) {
		return withAlpha(c, Math.round(alpha(c) * Math.max(0f, Math.min(1f, factor))));
	}

	public static int lerp(int a, int b, float t) {
		t = Math.max(0f, Math.min(1f, t));
		return argb(
				Math.round(alpha(a) + (alpha(b) - alpha(a)) * t),
				Math.round(red(a) + (red(b) - red(a)) * t),
				Math.round(green(a) + (green(b) - green(a)) * t),
				Math.round(blue(a) + (blue(b) - blue(a)) * t));
	}

	public static int darker(int c, float factor) {
		return argb(alpha(c), Math.round(red(c) * factor), Math.round(green(c) * factor), Math.round(blue(c) * factor));
	}

	private static int clamp(int v) {
		return Math.max(0, Math.min(255, v));
	}
}
