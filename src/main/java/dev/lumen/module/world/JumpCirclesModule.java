package dev.lumen.module.world;

import dev.lumen.util.Visibility;
import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.render.EffectTexture;
import dev.lumen.render.WorldRenderer3D;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.ModeSetting;
import dev.lumen.setting.SliderSetting;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Расходящийся светящийся круг на земле при прыжке. */
public class JumpCirclesModule extends Module {
	private static final Vector3f X = new Vector3f(1, 0, 0);
	private static final Vector3f Z = new Vector3f(0, 0, 1);

	public final ModeSetting mode = add(new ModeSetting("Режим", "Кольцо", "Кольцо", "Волна", "Текстура").describe("«Кольцо» — кольцо с мягкой заливкой, «Волна» — три кольца друг за другом, «Текстура» — светящийся круг-текстура."));
	public final SliderSetting radius = add(new SliderSetting("Радиус", 1.2, 0.4, 3.0, 0.05).describe("Насколько широко расходится круг."));
	public final SliderSetting lifetime = add(new SliderSetting("Время жизни", 20, 6, 60, 1).describe("Сколько виден круг, в тиках (20 тиков = 1 секунда)."));
	public final BoolSetting others = add(new BoolSetting("Другие игроки", false).describe("Круги и от прыжков других игроков."));
	public final SliderSetting brightness = add(new SliderSetting("Яркость", 1.0, 0.2, 1.0, 0.05).describe("Яркость круга."));

	private static final class Circle {
		final Vec3 pos;
		final double offset;
		int age;

		Circle(Vec3 pos, double offset) {
			this.pos = pos;
			this.offset = offset;
		}
	}

	private final List<Circle> circles = new ArrayList<>();
	private final Map<UUID, Boolean> wasOnGround = new HashMap<>();

	public JumpCirclesModule() {
		super("JumpCircles", "Круг на земле при прыжке", Category.WORLD);
		about("При прыжке на земле расходится светящийся круг в цветах темы.");
	}

	@Override
	public void onTick() {
		if (mc.level == null || mc.player == null) return;
		int life = lifetime.getInt();
		circles.removeIf(c -> ++c.age > life);

		for (Player p : mc.level.players()) {
			if (p != mc.player && !others.isOn()) continue;
			if (Visibility.hidden(p)) continue; // круг под невидимкой выдал бы его
			boolean onGround = p.onGround();
			Boolean was = wasOnGround.put(p.getUUID(), onGround);
			// оторвался от земли и летит вверх — значит прыгнул
			if (was != null && was && !onGround && p.getDeltaMovement().y > 0.1) {
				circles.add(new Circle(p.position().add(0, 0.02, 0), Math.random()));
				if (circles.size() > 64) circles.remove(0);
			}
		}
		if (wasOnGround.size() > 256) wasOnGround.clear();
	}

	@Override
	protected void onDisable() {
		circles.clear();
		wasOnGround.clear();
	}

	@Override
	public void onWorldRender(WorldRenderer3D r) {
		float pt = r.partialTick();
		int life = lifetime.getInt();
		for (Circle c : circles) {
			float k = Math.min(1f, (c.age + pt) / life);
			float ease = 1f - (1f - k) * (1f - k) * (1f - k);
			float alpha = (1f - k) * brightness.getFloat();
			int a = Math.round(255 * alpha);
			if (a < 3) continue;
			double rad = radius.get() * (0.2 + 0.8 * ease);
			switch (mode.get()) {
				case "Волна" -> {
					for (int w = 0; w < 3; w++) {
						double wr = rad * (1 - w * 0.28);
						int wa = Math.round(a * (1 - w * 0.3f));
						if (wr > 0.05) r.horizontalRing(c.pos, wr, 0.05, 48, i -> ColorUtil.withAlpha(Theme.gradient(c.offset + i / 48.0), wa), true);
					}
				}
				case "Текстура" -> r.texturedQuad(EffectTexture.RING, c.pos, X, Z, (float) rad,
						ColorUtil.withAlpha(Theme.gradient(c.offset), a));
				default -> {
					r.horizontalRing(c.pos, rad, 0.08, 48, i -> ColorUtil.withAlpha(Theme.gradient(c.offset + i / 48.0), a), true);
					r.disc(c.pos, X, Z, rad, 48, i -> ColorUtil.withAlpha(Theme.gradient(c.offset + i / 48.0), Math.round(a * 0.35f)), 0.1f);
				}
			}
		}
	}
}
