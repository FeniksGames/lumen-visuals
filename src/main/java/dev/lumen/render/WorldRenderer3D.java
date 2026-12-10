package dev.lumen.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lumen.util.ColorUtil;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.function.DoubleUnaryOperator;
import java.util.function.IntUnaryOperator;

/**
 * Рисование в мире. Все координаты — мировые: перевод в «относительно камеры»
 * делается здесь же (ванильный PoseStack для мира начинается в позиции камеры).
 */
public final class WorldRenderer3D {
	private final PoseStack poses;
	private final MultiBufferSource buffers;
	private final Camera camera;
	private final float partialTick;
	private final Vec3 cam;

	public WorldRenderer3D(PoseStack poses, MultiBufferSource buffers, Camera camera, float partialTick) {
		this.poses = poses;
		this.buffers = buffers;
		this.camera = camera;
		this.partialTick = partialTick;
		this.cam = camera.position();
	}

	public float partialTick() {
		return partialTick;
	}

	public Camera camera() {
		return camera;
	}

	private Matrix4f matrix() {
		return poses.last().pose();
	}

	private static void vertex(VertexConsumer vc, Matrix4f m, double x, double y, double z, int argb) {
		vc.addVertex(m, (float) x, (float) y, (float) z).setColor(argb);
	}

	/**
	 * Кольцо (плоская лента по окружности) в плоскости, заданной двумя ортонормированными векторами u и v.
	 * colorAt(i) — цвет для сегмента i, чтобы по кольцу шёл градиент.
	 */
	public void ring(Vec3 center, Vector3fc u, Vector3fc v, double radius, double thickness, int segments,
					 IntUnaryOperator colorAt, boolean glow) {
		VertexConsumer vc = buffers.getBuffer(glow ? LumenRenderTypes.GLOW : LumenRenderTypes.TRANSLUCENT);
		Matrix4f m = matrix();
		double cx = center.x - cam.x, cy = center.y - cam.y, cz = center.z - cam.z;
		double rIn = Math.max(0, radius - thickness / 2), rOut = radius + thickness / 2;
		for (int i = 0; i < segments; i++) {
			double a0 = Math.PI * 2 * i / segments, a1 = Math.PI * 2 * (i + 1) / segments;
			int c0 = colorAt.applyAsInt(i), c1 = colorAt.applyAsInt((i + 1) % segments);
			// внешний край прозрачный — мягкое свечение вместо жёсткой границы
			int c0o = ColorUtil.withAlpha(c0, 0), c1o = ColorUtil.withAlpha(c1, 0);
			double[] p0 = onCircle(u, v, a0), p1 = onCircle(u, v, a1);
			double rMid = radius;
			// внутренняя половина: от прозрачного к яркому
			vertex(vc, m, cx + p0[0] * rIn, cy + p0[1] * rIn, cz + p0[2] * rIn, c0o);
			vertex(vc, m, cx + p0[0] * rMid, cy + p0[1] * rMid, cz + p0[2] * rMid, c0);
			vertex(vc, m, cx + p1[0] * rMid, cy + p1[1] * rMid, cz + p1[2] * rMid, c1);
			vertex(vc, m, cx + p1[0] * rIn, cy + p1[1] * rIn, cz + p1[2] * rIn, c1o);
			// внешняя половина: от яркого к прозрачному
			vertex(vc, m, cx + p0[0] * rMid, cy + p0[1] * rMid, cz + p0[2] * rMid, c0);
			vertex(vc, m, cx + p0[0] * rOut, cy + p0[1] * rOut, cz + p0[2] * rOut, c0o);
			vertex(vc, m, cx + p1[0] * rOut, cy + p1[1] * rOut, cz + p1[2] * rOut, c1o);
			vertex(vc, m, cx + p1[0] * rMid, cy + p1[1] * rMid, cz + p1[2] * rMid, c1);
		}
	}

	/** Горизонтальное кольцо (на земле / вокруг сущности). */
	public void horizontalRing(Vec3 center, double radius, double thickness, int segments, IntUnaryOperator colorAt, boolean glow) {
		ring(center, new Vector3f(1, 0, 0), new Vector3f(0, 0, 1), radius, thickness, segments, colorAt, glow);
	}

	/** Залитый круг с прозрачным краем (вспышка на земле). */
	public void disc(Vec3 center, Vector3fc u, Vector3fc v, double radius, int segments, IntUnaryOperator colorAt, float centerAlpha) {
		VertexConsumer vc = buffers.getBuffer(LumenRenderTypes.GLOW);
		Matrix4f m = matrix();
		double cx = center.x - cam.x, cy = center.y - cam.y, cz = center.z - cam.z;
		for (int i = 0; i < segments; i++) {
			double a0 = Math.PI * 2 * i / segments, a1 = Math.PI * 2 * (i + 1) / segments;
			int c0 = colorAt.applyAsInt(i), c1 = colorAt.applyAsInt((i + 1) % segments);
			int mid = ColorUtil.fade(c0, centerAlpha);
			double[] p0 = onCircle(u, v, a0), p1 = onCircle(u, v, a1);
			// треугольник через вырожденный квад (центр дважды)
			vertex(vc, m, cx, cy, cz, mid);
			vertex(vc, m, cx + p0[0] * radius, cy + p0[1] * radius, cz + p0[2] * radius, c0);
			vertex(vc, m, cx + p1[0] * radius, cy + p1[1] * radius, cz + p1[2] * radius, c1);
			vertex(vc, m, cx, cy, cz, mid);
		}
	}

	/**
	 * Вертикальная «стенка» по окружности — светящийся цилиндр, затухающий кверху
	 * (так выглядит маркер цели «Круг» и шлейф прыжка).
	 */
	public void glowWall(Vec3 center, double radius, double height, int segments, IntUnaryOperator colorAt) {
		VertexConsumer vc = buffers.getBuffer(LumenRenderTypes.GLOW);
		Matrix4f m = matrix();
		double cx = center.x - cam.x, cy = center.y - cam.y, cz = center.z - cam.z;
		for (int i = 0; i < segments; i++) {
			double a0 = Math.PI * 2 * i / segments, a1 = Math.PI * 2 * (i + 1) / segments;
			int c0 = colorAt.applyAsInt(i), c1 = colorAt.applyAsInt((i + 1) % segments);
			double x0 = Math.cos(a0) * radius, z0 = Math.sin(a0) * radius;
			double x1 = Math.cos(a1) * radius, z1 = Math.sin(a1) * radius;
			vertex(vc, m, cx + x0, cy, cz + z0, c0);
			vertex(vc, m, cx + x0, cy + height, cz + z0, ColorUtil.withAlpha(c0, 0));
			vertex(vc, m, cx + x1, cy + height, cz + z1, ColorUtil.withAlpha(c1, 0));
			vertex(vc, m, cx + x1, cy, cz + z1, c1);
		}
	}

	/** Билборд — квадрат, всегда повёрнутый к камере. rotation — поворот в плоскости экрана (радианы). */
	public void billboard(EffectTexture texture, double x, double y, double z, float size, float rotation, int argb) {
		VertexConsumer vc = buffers.getBuffer(LumenRenderTypes.glowTexture(texture));
		Matrix4f m = matrix();
		Vector3fc left = camera.leftVector(), up = camera.upVector();
		float cos = (float) Math.cos(rotation), sin = (float) Math.sin(rotation);
		float h = size / 2f;
		// базис квадрата с учётом поворота
		float ax = (left.x() * cos + up.x() * sin) * h, ay = (left.y() * cos + up.y() * sin) * h, az = (left.z() * cos + up.z() * sin) * h;
		float bx = (up.x() * cos - left.x() * sin) * h, by = (up.y() * cos - left.y() * sin) * h, bz = (up.z() * cos - left.z() * sin) * h;
		float px = (float) (x - cam.x), py = (float) (y - cam.y), pz = (float) (z - cam.z);
		vc.addVertex(m, px - ax - bx, py - ay - by, pz - az - bz).setUv(0, 1).setColor(argb);
		vc.addVertex(m, px - ax + bx, py - ay + by, pz - az + bz).setUv(0, 0).setColor(argb);
		vc.addVertex(m, px + ax + bx, py + ay + by, pz + az + bz).setUv(1, 0).setColor(argb);
		vc.addVertex(m, px + ax - bx, py + ay - by, pz + az - bz).setUv(1, 1).setColor(argb);
	}

	/** Текстурированный квад в произвольной плоскости (u, v — полуоси). Для «кольца-текстуры» и маркера. */
	public void texturedQuad(EffectTexture texture, Vec3 center, Vector3fc u, Vector3fc v, float halfSize, int argb) {
		VertexConsumer vc = buffers.getBuffer(LumenRenderTypes.glowTexture(texture));
		Matrix4f m = matrix();
		float px = (float) (center.x - cam.x), py = (float) (center.y - cam.y), pz = (float) (center.z - cam.z);
		float ux = u.x() * halfSize, uy = u.y() * halfSize, uz = u.z() * halfSize;
		float vx = v.x() * halfSize, vy = v.y() * halfSize, vz = v.z() * halfSize;
		vc.addVertex(m, px - ux - vx, py - uy - vy, pz - uz - vz).setUv(0, 1).setColor(argb);
		vc.addVertex(m, px - ux + vx, py - uy + vy, pz - uz + vz).setUv(0, 0).setColor(argb);
		vc.addVertex(m, px + ux + vx, py + uy + vy, pz + uz + vz).setUv(1, 0).setColor(argb);
		vc.addVertex(m, px + ux - vx, py + uy - vy, pz + uz - vz).setUv(1, 1).setColor(argb);
	}

	/** Конус (China Hat): вершина сверху, основание — окружность. */
	public void cone(Vec3 base, double radius, double height, int segments, IntUnaryOperator colorAt, int alphaTop, boolean glow) {
		VertexConsumer vc = buffers.getBuffer(glow ? LumenRenderTypes.GLOW : LumenRenderTypes.TRANSLUCENT);
		Matrix4f m = matrix();
		double cx = base.x - cam.x, cy = base.y - cam.y, cz = base.z - cam.z;
		for (int i = 0; i < segments; i++) {
			double a0 = Math.PI * 2 * i / segments, a1 = Math.PI * 2 * (i + 1) / segments;
			int c0 = colorAt.applyAsInt(i), c1 = colorAt.applyAsInt((i + 1) % segments);
			int top = ColorUtil.withAlpha(ColorUtil.lerp(c0, c1, 0.5f), alphaTop);
			vertex(vc, m, cx, cy + height, cz, top);
			vertex(vc, m, cx + Math.cos(a0) * radius, cy, cz + Math.sin(a0) * radius, c0);
			vertex(vc, m, cx + Math.cos(a1) * radius, cy, cz + Math.sin(a1) * radius, c1);
			vertex(vc, m, cx, cy + height, cz, top);
		}
	}

	/**
	 * Лента вдоль точек, повёрнутая к камере (шлейф). width — ширина в начале,
	 * к хвосту сужается; alphaAt — прозрачность по длине (0 — голова, 1 — хвост).
	 */
	public void ribbon(Vec3[] points, double width, IntUnaryOperator colorAt, DoubleUnaryOperator widthAt) {
		if (points.length < 2) return;
		VertexConsumer vc = buffers.getBuffer(LumenRenderTypes.GLOW);
		Matrix4f m = matrix();
		Vec3 prevA = null, prevB = null;
		int prevC = 0;
		for (int i = 0; i < points.length; i++) {
			Vec3 p = points[i];
			Vec3 dir = (i < points.length - 1 ? points[i + 1].subtract(p) : p.subtract(points[i - 1]));
			Vec3 toCam = cam.subtract(p);
			Vec3 side = dir.cross(toCam);
			double len = side.length();
			if (len < 1e-6) continue;
			double t = i / (double) (points.length - 1);
			side = side.scale(width * widthAt.applyAsDouble(t) / 2 / len);
			Vec3 a = p.add(side).subtract(cam), b = p.subtract(side).subtract(cam);
			int c = colorAt.applyAsInt(i);
			if (prevA != null) {
				vertex(vc, m, prevA.x, prevA.y, prevA.z, prevC);
				vertex(vc, m, prevB.x, prevB.y, prevB.z, prevC);
				vertex(vc, m, b.x, b.y, b.z, c);
				vertex(vc, m, a.x, a.y, a.z, c);
			}
			prevA = a;
			prevB = b;
			prevC = c;
		}
	}

	/**
	 * Вертикальная «шторка» вдоль ломаной: низ на точках, верх на height выше.
	 * Низ — цвет colorAt(i), к верху альфа плавно уходит в topAlpha (доля от низа).
	 */
	public void curtain(Vec3[] points, double height, IntUnaryOperator colorAt, float topAlpha) {
		if (points.length < 2) return;
		VertexConsumer vc = buffers.getBuffer(LumenRenderTypes.GLOW);
		Matrix4f m = matrix();
		Vec3 prev = points[0].subtract(cam);
		int prevC = colorAt.applyAsInt(0);
		for (int i = 1; i < points.length; i++) {
			Vec3 p = points[i].subtract(cam);
			int c = colorAt.applyAsInt(i);
			if (((prevC | c) >>> 24) != 0) {
				vertex(vc, m, prev.x, prev.y, prev.z, prevC);
				vertex(vc, m, p.x, p.y, p.z, c);
				vertex(vc, m, p.x, p.y + height, p.z, scaleAlpha(c, topAlpha));
				vertex(vc, m, prev.x, prev.y + height, prev.z, scaleAlpha(prevC, topAlpha));
			}
			prev = p;
			prevC = c;
		}
	}

	/**
	 * Отрезок толщиной в пиксели экрана: лента, повёрнутая к камере, ширина растёт с дистанцией
	 * (pxToWorld — сколько блоков в одном пикселе на расстоянии 1). Концы чуть продлены — углы рамки без щелей.
	 */
	public void line(Vec3 a, Vec3 b, double px, double pxToWorld, int colorA, int colorB, boolean glow) {
		Vec3 dir = b.subtract(a);
		double len = dir.length();
		if (len < 1e-6) return;
		Vec3 unit = dir.scale(1 / len);
		double ha = px * 0.5 * pxToWorld * a.distanceTo(cam), hb = px * 0.5 * pxToWorld * b.distanceTo(cam);
		Vec3 a2 = a.subtract(unit.scale(ha)), b2 = b.add(unit.scale(hb));
		Vec3 side = dir.cross(cam.subtract(a2.add(b2).scale(0.5)));
		double sl = side.length();
		if (sl < 1e-9) return; // смотрим ровно вдоль отрезка — его и не видно
		side = side.scale(1 / sl);
		VertexConsumer vc = buffers.getBuffer(glow ? LumenRenderTypes.GLOW : LumenRenderTypes.TRANSLUCENT);
		Matrix4f m = matrix();
		Vec3 pa = a2.subtract(cam), pb = b2.subtract(cam);
		vertex(vc, m, pa.x + side.x * ha, pa.y + side.y * ha, pa.z + side.z * ha, colorA);
		vertex(vc, m, pa.x - side.x * ha, pa.y - side.y * ha, pa.z - side.z * ha, colorA);
		vertex(vc, m, pb.x - side.x * hb, pb.y - side.y * hb, pb.z - side.z * hb, colorB);
		vertex(vc, m, pb.x + side.x * hb, pb.y + side.y * hb, pb.z + side.z * hb, colorB);
	}

	/** Полупрозрачные грани коробки (заливка блока). */
	public void boxFaces(net.minecraft.world.phys.AABB box, int argb) {
		VertexConsumer vc = buffers.getBuffer(LumenRenderTypes.TRANSLUCENT);
		Matrix4f m = matrix();
		double x0 = box.minX - cam.x, y0 = box.minY - cam.y, z0 = box.minZ - cam.z;
		double x1 = box.maxX - cam.x, y1 = box.maxY - cam.y, z1 = box.maxZ - cam.z;
		double[][] faces = {
				{x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1}, {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
				{x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0}, {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1},
				{x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0}, {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1}};
		for (double[] f : faces) {
			for (int i = 0; i < 12; i += 3) vertex(vc, m, f[i], f[i + 1], f[i + 2], argb);
		}
	}

	private static int scaleAlpha(int argb, float k) {
		int a = Math.round((argb >>> 24) * k);
		return (Math.max(0, Math.min(255, a)) << 24) | (argb & 0xFFFFFF);
	}

	/** Точка на единичной окружности в плоскости (u, v). */
	private static double[] onCircle(Vector3fc u, Vector3fc v, double angle) {
		double c = Math.cos(angle), s = Math.sin(angle);
		return new double[]{u.x() * c + v.x() * s, u.y() * c + v.y() * s, u.z() * c + v.z() * s};
	}
}
