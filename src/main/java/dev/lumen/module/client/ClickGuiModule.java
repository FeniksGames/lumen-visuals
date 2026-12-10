package dev.lumen.module.client;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.setting.BoolSetting;
import dev.lumen.setting.ColorSetting;
import dev.lumen.setting.ModeSetting;
import dev.lumen.setting.SliderSetting;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Не «включается» как обычный модуль: открывает меню по Right Shift
 * и хранит общую тему (два цвета градиента), которую берут все эффекты.
 */
public class ClickGuiModule extends Module {
	/** Пресеты темы: пара цветов градиента. «Своя» — цвета задаются вручную. */
	private static final Map<String, int[]> PRESETS = new LinkedHashMap<>();

	static {
		PRESETS.put("Лайм", new int[]{0xFF3DFF8A, 0xFFFFE14D});
		PRESETS.put("Аврора", new int[]{0xFF8B6CFF, 0xFF22D3EE});
		PRESETS.put("Закат", new int[]{0xFFFF5F6D, 0xFFFFC371});
		PRESETS.put("Сакура", new int[]{0xFFFF7EB3, 0xFFB57BFF});
		PRESETS.put("Океан", new int[]{0xFF00C6FF, 0xFF3D7BFF});
		PRESETS.put("Мята", new int[]{0xFF43E97B, 0xFF38F9D7});
		PRESETS.put("Лёд", new int[]{0xFFE0EAFC, 0xFF8EC5FC});
		// 40 тем, добавленных позже
		PRESETS.put("Неон", new int[]{0xFF00F5A0, 0xFF00D9F5});
		PRESETS.put("Малина", new int[]{0xFFF72585, 0xFFFF8FB1});
		PRESETS.put("Персик", new int[]{0xFFFF9A8B, 0xFFFFD3A5});
		PRESETS.put("Лаванда", new int[]{0xFFB79CFF, 0xFFE6C9FF});
		PRESETS.put("Изумруд", new int[]{0xFF11998E, 0xFF38EF7D});
		PRESETS.put("Рубин", new int[]{0xFFE0115F, 0xFFFF4D6D});
		PRESETS.put("Сапфир", new int[]{0xFF2E5BFF, 0xFF7AA2FF});
		PRESETS.put("Аметист", new int[]{0xFF9D50BB, 0xFFD38CFF});
		PRESETS.put("Янтарь", new int[]{0xFFFF8008, 0xFFFFC837});
		PRESETS.put("Бирюза", new int[]{0xFF00C9B7, 0xFF7DF9FF});
		PRESETS.put("Индиго", new int[]{0xFF6A82FB, 0xFFFC5C7D});
		PRESETS.put("Лес", new int[]{0xFF5A9E3A, 0xFFA8E063});
		PRESETS.put("Космос", new int[]{0xFF7F5AF0, 0xFF2CB1BC});
		PRESETS.put("Пламя", new int[]{0xFFF12711, 0xFFF5AF19});
		PRESETS.put("Полночь", new int[]{0xFF4776E6, 0xFF8E54E9});
		PRESETS.put("Арбуз", new int[]{0xFFFF4E50, 0xFF7BE495});
		PRESETS.put("Черника", new int[]{0xFF4E54C8, 0xFF8F94FB});
		PRESETS.put("Лимонад", new int[]{0xFFFDFC47, 0xFF24FE41});
		PRESETS.put("Фламинго", new int[]{0xFFFF6FD8, 0xFFFFB199});
		PRESETS.put("Сияние", new int[]{0xFF00F260, 0xFF0575E6});
		PRESETS.put("Мандарин", new int[]{0xFFFF6A00, 0xFFEE0979});
		PRESETS.put("Слива", new int[]{0xFFB24BF3, 0xFFFF61D2});
		PRESETS.put("Графит", new int[]{0xFF9AA5B1, 0xFFE4E7EB});
		PRESETS.put("Золото", new int[]{0xFFFFD700, 0xFFFFF4B0});
		PRESETS.put("Гранат", new int[]{0xFFFF2E63, 0xFF9B5DE5});
		PRESETS.put("Электро", new int[]{0xFF00C3FF, 0xFFFFFF1C});
		PRESETS.put("Коралл", new int[]{0xFFFF6B6B, 0xFF4ECDC4});
		PRESETS.put("Джунгли", new int[]{0xFF00B09B, 0xFF96C93D});
		PRESETS.put("Жвачка", new int[]{0xFFFF9ACB, 0xFFA0E9FF});
		PRESETS.put("Мираж", new int[]{0xFFFF6A88, 0xFF6DD5FA});
		PRESETS.put("Токсик", new int[]{0xFFB4FF00, 0xFF00FF87});
		PRESETS.put("Киберпанк", new int[]{0xFFFF00C8, 0xFF00F0FF});
		PRESETS.put("Ваниль", new int[]{0xFFFCE38A, 0xFFF38181});
		PRESETS.put("Сирень", new int[]{0xFFC471F5, 0xFFFA71CD});
		PRESETS.put("Гроза", new int[]{0xFF5B86E5, 0xFF36D1DC});
		PRESETS.put("Снег", new int[]{0xFFFFFFFF, 0xFFC9D6FF});
		PRESETS.put("Вулкан", new int[]{0xFFFF416C, 0xFFFF4B2B});
		PRESETS.put("Матча", new int[]{0xFF9BE15D, 0xFF00E3AE});
		PRESETS.put("Ежевика", new int[]{0xFF7F00FF, 0xFFE100FF});
		PRESETS.put("Ретро", new int[]{0xFFFC466B, 0xFF3F5EFB});
	}

	/** Все пресеты + «Своя» — список для настройки. */
	private static String[] presetNames() {
		String[] names = PRESETS.keySet().toArray(new String[PRESETS.size() + 1]);
		names[names.length - 1] = "Своя";
		return names;
	}

	private boolean applyingPreset;

	public final ModeSetting language = add(new ModeSetting("Язык", dev.lumen.i18n.Lang.AUTO, dev.lumen.i18n.Lang.CHOICES)
			.describe("Язык меню и HUD. «Авто» — как язык Minecraft: украинский, русский, для остальных — английский."));
	public final BoolSetting customMenu = add(new BoolSetting("Своё главное меню", true)
			.describe("Главное меню Lumen вместо ванильного: панель слева, анимированный фон, аккаунты. Выключи — вернётся обычное меню с карточкой ника."));
	public final ModeSetting preset = add(new ModeSetting("Тема", "Лайм", presetNames()).describe("Готовые цветовые темы. Наведи на плитку — сверху появится название. «Своя» — цвета задаёшь ниже вручную."));
	public final ColorSetting color1 = add(new ColorSetting("Цвет 1", 0xFF3DFF8A).describe("Первый цвет градиента темы. Поменяешь — тема станет «Своя»."));
	public final ColorSetting color2 = add(new ColorSetting("Цвет 2", 0xFFFFE14D).describe("Второй цвет градиента темы."));
	public final SliderSetting gradientSpeed = add(new SliderSetting("Скорость градиента", 1.0, 0.0, 5.0, 0.1).describe("Как быстро цвета бегут по HUD и эффектам. 0 — градиент стоит на месте."));
	public final BoolSetting blur = add(new BoolSetting("Размытие фона", true).describe("Размывать игру за открытым меню."));
	public final SliderSetting guiScale = add(new SliderSetting("Масштаб меню", 1.0, 0.6, 1.6, 0.05).describe("Размер окна меню. Уменьши, если не влезает в экран."));
	public final BoolSetting tooltips = add(new BoolSetting("Подсказки при наведении", true).describe("Показывать вот такие подсказки, когда задерживаешь курсор на модуле или настройке."));

	public ClickGuiModule() {
		super("ClickGUI", "Меню мода и цвета темы. Открывается на Right Shift", Category.CLIENT);
		about("Само меню и общая тема клиента: цвета градиента, скорость его бега, размытие и масштаб окна. Цвета темы берут все эффекты и HUD.");
		preset.onChange(this::applyPreset);
		// ручная правка цвета — это уже своя тема
		color1.onChange(this::markCustom);
		color2.onChange(this::markCustom);
	}

	private void applyPreset() {
		int[] c = PRESETS.get(preset.get());
		if (c == null) return;
		applyingPreset = true;
		color1.set(c[0]);
		color2.set(c[1]);
		applyingPreset = false;
	}

	private void markCustom() {
		if (!applyingPreset && !preset.is("Своя")) preset.set("Своя");
	}

	/** Конфиг мог сохранить цвета, не совпадающие с пресетом (старые версии) — тогда это «Своя». */
	public void syncPreset() {
		int[] c = PRESETS.get(preset.get());
		if (c != null && (c[0] != color1.getArgb() || c[1] != color2.getArgb())) preset.set("Своя");
	}

	/** Цвета пресета для превью в меню. null — для «Своя». */
	public static int[] presetColors(String name) {
		return PRESETS.get(name);
	}

	@Override
	public boolean isToggleable() {
		return false;
	}

	@Override
	public boolean isShownInModuleList() {
		return false;
	}
}
