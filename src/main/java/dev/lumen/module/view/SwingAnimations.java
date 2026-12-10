package dev.lumen.module.view;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;

/**
 * Анимации удара от первого лица (только визуал). Подменяют ванильный swingArm
 * в ItemInHandRendererMixin, выбираются в ViewModel. Все новые — в начале и в
 * конце удара дают обычную позу, чтобы между ударами не дёргалось; видимость
 * клинка по ходу удара проверена расчётом (не уходит за экран).
 */
public final class SwingAnimations {
	public static final String[] MODES = {"Ванилла", "Плавная", "Рубка", "Вращение",
			"Мельница", "Сверху", "Выпад", "Взмах вбок", "Обратный взмах", "Диагональ", "Пружина", "Бочка", "Апперкот", "Тычок",
			"Кувырок", "Двойной взмах", "Восьмёрка", "Маятник", "Крест", "Спираль", "Вонзить", "Тряска", "Волна", "Салют",
			"Без замаха"};

	private SwingAnimations() {
	}

	/**
	 * @param progress прогресс удара 0..1
	 * @param side     1 — правая рука, -1 — левая
	 * @return true — анимацию применили сами, ванильную надо пропустить
	 */
	public static boolean apply(String mode, PoseStack pose, float progress, int side) {
		float s = Mth.sin(Mth.sqrt(progress) * Mth.PI);
		float s2 = Mth.sin(progress * progress * Mth.PI);
		switch (mode) {
			case "Плавная" -> {
				pose.translate(side * -0.12f * s, 0.05f * s, -0.15f * s);
				pose.mulPose(Axis.YP.rotationDegrees(side * (45f - 25f * s2)));
				pose.mulPose(Axis.XP.rotationDegrees(-55f * s));
				pose.mulPose(Axis.YP.rotationDegrees(side * -45f));
				return true;
			}
			case "Рубка" -> {
				pose.translate(0, 0.12f * s, -0.1f * s);
				pose.mulPose(Axis.XP.rotationDegrees(-110f * s));
				pose.mulPose(Axis.ZP.rotationDegrees(side * -15f * s));
				return true;
			}
			case "Вращение" -> {
				pose.translate(side * -0.05f * s, 0.1f * s, -0.1f * s);
				pose.mulPose(Axis.YP.rotationDegrees(side * -360f * progress));
				return true;
			}
			// --- все ниже: в начале и в конце удара поза = обычная, чтобы между ударами не дёргалось
			case "Мельница" -> { // полный оборот вперёд вокруг рукояти
				pose.translate(0, 0.08f * s, -0.1f * s);
				pose.mulPose(Axis.XP.rotationDegrees(-360f * easeInOut(progress)));
				return true;
			}
			case "Сверху" -> { // замах вверх-назад и тяжёлый удар вниз
				float up = Mth.sin(Math.min(1f, progress / 0.35f) * Mth.HALF_PI) * (1f - smooth(0.35f, 1f, progress));
				float down = Mth.sin(smooth(0.3f, 1f, progress) * Mth.PI);
				pose.translate(0, 0.18f * up - 0.12f * down, -0.15f * down);
				pose.mulPose(Axis.XP.rotationDegrees(40f * up - 120f * down));
				return true;
			}
			case "Выпад" -> { // колющий удар вперёд
				pose.translate(side * -0.08f * s, 0.06f * s, -0.45f * s);
				pose.mulPose(Axis.YP.rotationDegrees(side * 25f * s));
				pose.mulPose(Axis.XP.rotationDegrees(-35f * s));
				return true;
			}
			case "Взмах вбок" -> {
				return slash(pose, progress, side, 1f);
			}
			case "Обратный взмах" -> {
				return slash(pose, progress, side, -1f);
			}
			case "Диагональ" -> { // рубящий сверху-справа вниз-влево
				float k = Mth.sin(progress * Mth.PI);
				pose.translate(side * -0.15f * k, 0.05f * k, -0.12f * k);
				pose.mulPose(Axis.ZP.rotationDegrees(side * -50f * k));
				pose.mulPose(Axis.XP.rotationDegrees(-75f * s));
				pose.mulPose(Axis.YP.rotationDegrees(side * 30f * Mth.sin(progress * Mth.TWO_PI)));
				return true;
			}
			case "Пружина" -> { // меч подпрыгивает и чуть раздувается
				float k = Mth.sin(progress * Mth.PI);
				float b = 1f + 0.22f * k * (1f - progress);
				pose.translate(0, 0.12f * k, -0.08f * k);
				pose.scale(b, b, b);
				pose.mulPose(Axis.XP.rotationDegrees(-40f * s));
				return true;
			}
			case "Бочка" -> { // кручение вокруг своей оси
				pose.translate(side * -0.05f * s, 0.05f * s, -0.12f * s);
				pose.mulPose(Axis.ZP.rotationDegrees(side * -360f * easeInOut(progress)));
				return true;
			}
			case "Апперкот" -> { // снизу вверх: сначала клинок уходит вниз, потом резко вверх
				float k = Mth.sin(progress * Mth.PI);
				float a = Mth.sin(progress * Mth.TWO_PI); // + первая половина, − вторая
				pose.translate(0, -0.1f * a + 0.05f * k, -0.15f * k);
				pose.mulPose(Axis.XP.rotationDegrees(45f * a - 30f * k));
				return true;
			}
			case "Тычок" -> { // короткий быстрый толчок
				float k = Mth.sin(Math.min(1f, progress * 1.6f) * Mth.PI);
				pose.translate(0, -0.04f * k, -0.25f * k);
				pose.mulPose(Axis.XP.rotationDegrees(-15f * k));
				return true;
			}
			case "Кувырок" -> { // полный оборот назад
				pose.translate(0, 0.1f * s, -0.1f * s);
				pose.mulPose(Axis.XP.rotationDegrees(360f * easeInOut(progress)));
				return true;
			}
			case "Двойной взмах" -> { // два быстрых взмаха: туда и обратно
				float q = progress < 0.5f ? progress * 2f : (progress - 0.5f) * 2f;
				return slash(pose, q, side, progress < 0.5f ? 1f : -1f);
			}
			case "Восьмёрка" -> { // кончик рисует восьмёрку
				float k = Mth.sin(progress * Mth.PI);
				pose.translate(side * -0.06f * k, 0.06f * k, -0.12f * k);
				pose.mulPose(Axis.YP.rotationDegrees(side * 35f * Mth.sin(Mth.TWO_PI * progress)));
				pose.mulPose(Axis.XP.rotationDegrees(-35f * Mth.sin(2f * Mth.TWO_PI * progress) * k - 20f * k));
				return true;
			}
			case "Маятник" -> { // качается и затухает
				float k = Mth.sin(progress * Mth.PI);
				pose.translate(side * -0.05f * k, 0.05f * k, -0.1f * k);
				pose.mulPose(Axis.ZP.rotationDegrees(side * 55f * Mth.sin(3f * Mth.PI * progress) * (1f - progress)));
				pose.mulPose(Axis.XP.rotationDegrees(-25f * k));
				return true;
			}
			case "Крест" -> { // наискось в одну сторону, потом в другую
				float k = Mth.sin(progress * Mth.PI);
				pose.translate(side * -0.08f * k, 0.06f * k, -0.15f * k);
				pose.mulPose(Axis.ZP.rotationDegrees(side * 45f * Mth.sin(Mth.TWO_PI * progress)));
				pose.mulPose(Axis.XP.rotationDegrees(-60f * k));
				return true;
			}
			case "Спираль" -> { // выпад вперёд с оборотом
				float k = Mth.sin(progress * Mth.PI);
				pose.translate(side * -0.05f * k, 0.05f * k, -0.3f * k);
				pose.mulPose(Axis.YP.rotationDegrees(side * -360f * easeInOut(progress)));
				pose.mulPose(Axis.XP.rotationDegrees(-20f * k));
				return true;
			}
			case "Вонзить" -> { // остриём вниз и вперёд
				pose.translate(0, -0.08f * s, -0.25f * s);
				pose.mulPose(Axis.XP.rotationDegrees(-95f * s));
				return true;
			}
			case "Тряска" -> { // мелкая дрожь
				float k = Mth.sin(progress * Mth.PI);
				pose.translate(0, 0.03f * k, -0.05f * k);
				pose.mulPose(Axis.ZP.rotationDegrees(side * 10f * Mth.sin(3f * Mth.TWO_PI * progress) * k));
				pose.mulPose(Axis.XP.rotationDegrees(-8f * Mth.sin(4f * Mth.TWO_PI * progress) * k - 15f * k));
				return true;
			}
			case "Волна" -> { // быстрое покачивание из стороны в сторону
				float k = Mth.sin(progress * Mth.PI);
				float w = Mth.sin(2f * Mth.TWO_PI * progress);
				pose.translate(side * -0.05f * k, 0.05f * k + 0.04f * w * k, -0.12f * k);
				pose.mulPose(Axis.YP.rotationDegrees(side * 25f * w));
				pose.mulPose(Axis.XP.rotationDegrees(-25f * k));
				return true;
			}
			case "Салют" -> { // меч вскидывается вверх
				pose.translate(side * -0.1f * s, 0.22f * s, -0.05f * s);
				pose.mulPose(Axis.XP.rotationDegrees(25f * s));
				pose.mulPose(Axis.ZP.rotationDegrees(side * -20f * s));
				return true;
			}
			case "Без замаха" -> {
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	/** Горизонтальный взмах: dir 1 — справа налево, -1 — слева направо. */
	private static boolean slash(PoseStack pose, float progress, int side, float dir) {
		float k = Mth.sin(progress * Mth.PI);
		pose.translate(side * -0.1f * k, 0.08f * k, -0.15f * k);
		pose.mulPose(Axis.ZP.rotationDegrees(side * -65f * k)); // клинок плашмя
		pose.mulPose(Axis.YP.rotationDegrees(side * dir * -70f * Mth.sin(progress * Mth.TWO_PI)));
		pose.mulPose(Axis.XP.rotationDegrees(-25f * k));
		return true;
	}

	private static float easeInOut(float t) {
		return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
	}

	/** 0 до a, 1 после b, плавно между. */
	private static float smooth(float a, float b, float t) {
		float k = Mth.clamp((t - a) / (b - a), 0f, 1f);
		return k * k * (3f - 2f * k);
	}
}
