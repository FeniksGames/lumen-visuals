package dev.lumen.module.view;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.ModeSetting;
import dev.lumen.setting.SliderSetting;

/**
 * Предметы в руках от первого лица: положение, размер, поворот и анимация удара.
 * Применяется в ItemInHandRendererMixin (поза) и LivingEntityMixin (скорость замаха).
 */
public class ViewModelModule extends Module {
	public final SliderSetting mainX = add(new SliderSetting("Правая рука X", 0.0, -1.0, 1.0, 0.02).describe("Сдвиг правой руки влево/вправо."));
	public final SliderSetting mainY = add(new SliderSetting("Правая рука Y", 0.0, -1.0, 1.0, 0.02).describe("Сдвиг правой руки вверх/вниз."));
	public final SliderSetting mainZ = add(new SliderSetting("Правая рука Z", 0.0, -1.0, 1.0, 0.02).describe("Сдвиг правой руки ближе/дальше."));
	public final SliderSetting offX = add(new SliderSetting("Левая рука X", 0.0, -1.0, 1.0, 0.02).describe("Сдвиг левой руки влево/вправо."));
	public final SliderSetting offY = add(new SliderSetting("Левая рука Y", 0.0, -1.0, 1.0, 0.02).describe("Сдвиг левой руки вверх/вниз."));
	public final SliderSetting offZ = add(new SliderSetting("Левая рука Z", 0.0, -1.0, 1.0, 0.02).describe("Сдвиг левой руки ближе/дальше."));
	public final SliderSetting scale = add(new SliderSetting("Размер предмета", 1.0, 0.3, 1.5, 0.05).describe("Размер предметов в руках. 1 — как в ванилле."));
	// поворот предмета в руке, в градусах; у левой руки зеркально
	public final SliderSetting rotX = add(new SliderSetting("Поворот X (наклон)", 0, -180, 180, 5).describe("Наклон предмета вперёд/назад, в градусах."));
	public final SliderSetting rotY = add(new SliderSetting("Поворот Y", 0, -180, 180, 5).describe("Поворот предмета вокруг вертикали, в градусах."));
	public final SliderSetting rotZ = add(new SliderSetting("Поворот Z (на бок)", 0, -180, 180, 5).describe("Положить предмет на бок, в градусах. У левой руки зеркально."));
	// анимация удара (раньше — отдельный модуль SwingAnimation, конфиг переносится сам)
	public final ModeSetting swing = add(new ModeSetting("Анимация удара", "Ванилла", SwingAnimations.MODES).describe("Как меч движется при ударе. Только картинка: на урон и перезарядку не влияет."));
	public final SliderSetting swingSpeed = add(new SliderSetting("Скорость замаха", 1.0, 0.4, 2.0, 0.05).describe("Скорость анимации удара: больше 1 — быстрее. Реальную скорость атаки не меняет."));
	public final BoolSetting noDip = add(new BoolSetting("Не опускать после удара", true).describe("Ванилла после удара опускает предмет на всю перезарядку. Включи — меч останется на месте и анимацию будет видно."));

	public ViewModelModule() {
		super("ViewModel", "Положение, поворот и анимация удара предметов в руках", Category.VIEW);
		about("Предмет в руке: сдвиг, размер, поворот и анимация удара. Видишь только ты, другим игрокам ничего не меняется.");
	}
}
