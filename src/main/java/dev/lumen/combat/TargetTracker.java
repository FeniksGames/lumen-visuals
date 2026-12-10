package dev.lumen.combat;

import dev.lumen.util.Visibility;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Кто сейчас «цель». Цель — тот, кого ты ударил за последние несколько секунд,
 * иначе — тот, на кого смотришь прицелом. Оба источника не видят сквозь стены:
 * удар и прицел в ванилле работают только по видимым сущностям.
 */
public final class TargetTracker {
	private static final long KEEP_MS = 4000;
	private static final double MAX_DIST = 12;

	private static LivingEntity attacked;
	private static long lastAttack;
	private static final List<Consumer<Entity>> HIT_LISTENERS = new ArrayList<>();

	private TargetTracker() {
	}

	public static void onHit(Consumer<Entity> listener) {
		HIT_LISTENERS.add(listener);
	}

	/** Из AttackEntityCallback (клиентская сторона). */
	public static void handleAttack(Entity entity) {
		if (entity instanceof LivingEntity living && !(entity instanceof ArmorStand)) {
			attacked = living;
			lastAttack = System.currentTimeMillis();
		}
		for (Consumer<Entity> l : HIT_LISTENERS) l.accept(entity);
	}

	/** Цель, которую ты бьёшь (без фолбэка на прицел) — для маркера. */
	public static LivingEntity combatTarget() {
		if (attacked == null) return null;
		if (System.currentTimeMillis() - lastAttack > KEEP_MS || !valid(attacked)) {
			attacked = null;
			return null;
		}
		return attacked;
	}

	/** Цель для TargetHUD: та, кого бьёшь, иначе — та, на кого смотришь. */
	public static LivingEntity hudTarget() {
		LivingEntity t = combatTarget();
		if (t != null) return t;
		Entity looked = Minecraft.getInstance().crosshairPickEntity;
		if (looked instanceof LivingEntity l && !(looked instanceof ArmorStand) && valid(l)) return l;
		return null;
	}

	private static boolean valid(LivingEntity e) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || e.isRemoved() || !e.isAlive() || e == mc.player) return false;
		// невидимку не показываем: ни ХП в TargetHUD, ни маркер на нём
		if (Visibility.hidden(e)) return false;
		return e.distanceTo(mc.player) <= MAX_DIST;
	}

	public static void reset() {
		attacked = null;
	}
}
