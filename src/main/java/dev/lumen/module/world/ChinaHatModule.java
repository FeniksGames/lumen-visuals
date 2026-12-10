package dev.lumen.module.world;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.WorldRenderer3D;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** «Китайская шляпа» — градиентный конус над головой. Своя видна с 3-го лица. */
public class ChinaHatModule extends Module {
	public final SliderSetting radius = add(new SliderSetting("Радиус", 0.6, 0.3, 1.2, 0.05).describe("Ширина шляпы."));
	public final SliderSetting hatHeight = add(new SliderSetting("Высота", 0.3, 0.1, 0.8, 0.05).describe("Высота конуса."));
	public final SliderSetting opacity = add(new SliderSetting("Непрозрачность", 0.55, 0.1, 1.0, 0.05).describe("Насколько шляпа плотная: меньше — прозрачнее."));
	public final BoolSetting glow = add(new BoolSetting("Свечение", true).describe("Шляпа светится в темноте."));
	public final BoolSetting others = add(new BoolSetting("Другие игроки", false).describe("Рисовать шляпу и на других игроках."));

	public ChinaHatModule() {
		super("ChinaHat", "Градиентная шляпа-конус над головой", Category.WORLD);
		about("Полупрозрачная градиентная шляпа-конус над головой. Видна с вида от третьего лица.");
	}

	@Override
	public void onWorldRender(WorldRenderer3D r) {
		if (mc.level == null || mc.player == null) return;
		float pt = r.partialTick();
		int a = Math.round(255 * opacity.getFloat());
		double spin = (System.currentTimeMillis() % 100_000L) / 1000.0 * 0.3;
		for (Player p : mc.level.players()) {
			if (p == mc.player) {
				if (mc.options.getCameraType().isFirstPerson()) continue;
			} else if (!others.isOn()) continue;
			if (p.isInvisible()) continue;
			// макушка: позиция глаз + немного вверх (учитывает присед и плавание)
			Vec3 eye = p.getEyePosition(pt);
			Vec3 base = eye.add(0, 0.28, 0);
			int segs = 40;
			r.cone(base, radius.get(), hatHeight.get(), segs,
					i -> ColorUtil.withAlpha(Theme.gradient(spin + i / (double) segs), a), Math.round(a * 0.8f), glow.isOn());
			r.horizontalRing(base, radius.get(), 0.03, segs,
					i -> ColorUtil.withAlpha(Theme.gradient(spin + i / (double) segs), Math.min(255, a + 60)), true);
		}
	}
}
