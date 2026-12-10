package dev.lumen.module.world;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.view.ZoomModule;
import dev.lumen.render.WorldRenderer3D;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Своя обводка блока под прицелом в цвет темы вместо ванильной чёрной рамки: толщина в пикселях
 * экрана (не тоньше вдали), заливка граней, переливание. Ванильную рамку глушит LumenClient
 * через {@code WorldRenderEvents.BEFORE_BLOCK_OUTLINE}.
 */
public class BlockOutlineModule extends Module {
	/** Рамка чуть больше блока — не мерцает на его гранях. */
	private static final double GROW = 0.002;

	public final SliderSetting width = add(new SliderSetting("Толщина", 1.5, 0.5, 4, 0.25)
			.describe("Толщина линий в пикселях интерфейса — вдали не становится тоньше."));
	public final BoolSetting fill = add(new BoolSetting("Заливка", true).describe("Полупрозрачная заливка граней блока."));
	public final SliderSetting fillAlpha = add(new SliderSetting("Заливка, %", 12, 3, 50, 1).describe("Насколько плотная заливка."));
	public final BoolSetting flow = add(new BoolSetting("Переливание", true)
			.describe("Цвет рамки переливается между двумя цветами темы. Выключено — первый цвет темы."));
	public final BoolSetting glow = add(new BoolSetting("Свечение", false).describe("Рамка светится (аддитивно) — ярче в темноте."));

	/** Сколько кадров рисовали (для теста). */
	public int frames;

	public BlockOutlineModule() {
		super("BlockOutline", "Обводка блока в цвет темы", Category.WORLD);
		about("Обводка блока, на который смотришь, в цвет темы вместо ванильной чёрной рамки. "
				+ "Толщина, заливка граней, переливание и свечение — в настройках.");
	}

	/** Блок под прицелом, который надо обвести; null — не надо (ванилла тоже бы не стала). */
	private BlockPos target() {
		if (mc.options.hideGui || mc.level == null || mc.gameMode == null) return null;
		if (mc.gameMode.getPlayerMode() == GameType.SPECTATOR) return null;
		HitResult hit = mc.hitResult;
		if (!(hit instanceof BlockHitResult bh) || hit.getType() != HitResult.Type.BLOCK) return null;
		BlockPos pos = bh.getBlockPos();
		if (mc.level.getBlockState(pos).isAir() || !mc.level.getWorldBorder().isWithinBounds(pos)) return null;
		return pos;
	}

	@Override
	public void onWorldRender(WorldRenderer3D r) {
		BlockPos pos = target();
		if (pos == null) return;
		BlockState state = mc.level.getBlockState(pos);
		var eye = mc.getCameraEntity();
		VoxelShape shape = state.getShape(mc.level, pos, eye != null ? CollisionContext.of(eye) : CollisionContext.empty());
		if (shape.isEmpty()) return;
		frames++;
		// пиксели интерфейса → блоки на расстоянии 1 (FOV с учётом зума)
		double fov = Math.toRadians(mc.options.fov().get()) / ModuleManager.get(ZoomModule.class).factor();
		double pxToWorld = 2 * Math.tan(fov / 2) / Math.max(1, mc.getWindow().getGuiScaledHeight());
		double px = width.get();
		boolean flowing = flow.isOn(), glowing = glow.isOn();
		int base = Theme.first();
		double ox = pos.getX(), oy = pos.getY(), oz = pos.getZ();
		if (fill.isOn()) {
			int fa = (int) Math.round(fillAlpha.get() * 2.55);
			shape.forAllBoxes((x0, y0, z0, x1, y1, z1) -> r.boxFaces(new AABB(ox + x0, oy + y0, oz + z0, ox + x1, oy + y1, oz + z1).inflate(GROW),
					ColorUtil.withAlpha(base, fa)));
		}
		Vec3 center = Vec3.atCenterOf(pos);
		shape.forAllEdges((x0, y0, z0, x1, y1, z1) -> {
			Vec3 a = grow(new Vec3(ox + x0, oy + y0, oz + z0), center), b = grow(new Vec3(ox + x1, oy + y1, oz + z1), center);
			int ca = flowing ? Theme.gradient((a.x + a.y + a.z) * 0.35, 235) : ColorUtil.withAlpha(base, 235);
			int cb = flowing ? Theme.gradient((b.x + b.y + b.z) * 0.35, 235) : ca;
			r.line(a, b, px, pxToWorld, ca, cb, glowing);
		});
	}

	/** Точка рамки чуть дальше от центра блока — рамка не тонет в гранях. */
	private static Vec3 grow(Vec3 p, Vec3 center) {
		return new Vec3(p.x + Math.signum(p.x - center.x) * GROW, p.y + Math.signum(p.y - center.y) * GROW, p.z + Math.signum(p.z - center.z) * GROW);
	}
}
