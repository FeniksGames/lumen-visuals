package dev.lumen.render;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Мир → экран для HUD. Матрицы ловим в начале LevelRenderer.renderLevel
 * (LevelRendererMixin), HUD рисуется в том же кадре позже — значения свежие.
 */
public final class Projection {
	private static final Matrix4f VIEW = new Matrix4f();
	private static final Matrix4f PROJ = new Matrix4f();
	private static Vec3 cam = Vec3.ZERO;
	private static boolean ready;

	private Projection() {
	}

	public static void capture(Matrix4f view, Matrix4f proj, Vec3 camera) {
		VIEW.set(view);
		PROJ.set(proj);
		cam = camera;
		ready = true;
	}

	public static Vec3 camera() {
		return cam;
	}

	/**
	 * @param x,y      точка на экране в GUI-координатах (если inFront)
	 * @param inFront  точка перед камерой
	 * @param dirX,dirY направление на точку от центра экрана (x вправо, y вниз) — для стрелок за краем
	 */
	public record Point(float x, float y, boolean inFront, float dirX, float dirY) {
		public boolean onScreen(float w, float h) {
			return inFront && x >= 0 && x <= w && y >= 0 && y <= h;
		}
	}

	public static Point project(Vec3 world, float guiW, float guiH) {
		if (!ready) return null;
		Vector4f v = new Vector4f((float) (world.x - cam.x), (float) (world.y - cam.y), (float) (world.z - cam.z), 1f);
		VIEW.transform(v);
		float dirX = v.x, dirY = -v.y;
		PROJ.transform(v);
		boolean front = v.w > 1e-4f;
		float sx = 0, sy = 0;
		if (front) {
			sx = (v.x / v.w * 0.5f + 0.5f) * guiW;
			sy = (0.5f - v.y / v.w * 0.5f) * guiH;
		}
		return new Point(sx, sy, front, dirX, dirY);
	}
}
