package dev.lumen.test;

import dev.lumen.combat.TargetTracker;
import dev.lumen.config.ConfigManager;
import dev.lumen.gui.ClickGuiScreen;
import dev.lumen.gui.GuiTestAccess;
import dev.lumen.module.Category;
import dev.lumen.module.util.CommandBindsModule;
import dev.lumen.config.ConfigProfiles;
import dev.lumen.config.ConfigTestAccess;
import dev.lumen.module.util.EventServer;
import dev.lumen.module.util.EventTestAccess;
import dev.lumen.module.util.EventText;
import dev.lumen.module.util.EventTimerModule;
import dev.lumen.module.util.HolyWorldApi;
import dev.lumen.module.util.WaypointsModule;
import dev.lumen.setting.CommandBindsSetting;
import dev.lumen.setting.WaypointsSetting;
import dev.lumen.hud.HudElement;
import dev.lumen.hud.HudManager;
import dev.lumen.module.Module;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.client.ClickGuiModule;
import dev.lumen.module.combat.TargetMarkerModule;
import dev.lumen.module.view.CrosshairModule;
import dev.lumen.module.view.ViewModelModule;
import dev.lumen.module.world.FogModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Прогон всех модулей в настоящем клиенте: плоский мир, зомби перед игроком,
 * удары, переключение режимов, вид от 3-го лица, меню. Скриншоты — в
 * build/run/clientGameTest/screenshots. Тест падает, если какой-то модуль
 * выключился из-за исключения или удар не дошёл до TargetTracker.
 */
public class LumenClientGameTest implements FabricClientGameTest {
	private static final String[] ENABLE = {
			"HitRings", "HitParticles", "TargetMarker", "Fireflies", "JumpCircles", "Trails", "ChinaHat", "Ambience",
			"Watermark", "ModuleList", "TargetHUD", "Keystrokes", "Potions", "Armor", "Info", "Notifications",
			"Crosshair", "ViewModel", "NoHurtCam", "LowFire"
	};

	@Override
	public void runTest(ClientGameTestContext ctx) {
		// Под Xvfb всё рисует программный OpenGL (llvmpipe). Экран загрузки мира — панорама
		// с размытием, кадр дольше тика; в lockstep-режиме тестов сервер из-за этого
		// «не успевает» и не грузит чанки → «Timeout loading world». На время загрузки
		// размытие выключаем, после — возвращаем (меню тестируем с ним).
		int blur = ctx.computeOnClient(mc -> mc.options.menuBackgroundBlurriness().get());
		ctx.runOnClient(mc -> {
			mc.options.menuBackgroundBlurriness().set(0);
			mc.options.renderDistance().set(6);
			mc.options.simulationDistance().set(5);
		});
		// главное меню сразу после запуска игры — уже своё
		ctx.waitForScreen(TitleScreen.class);
		String startScreen = ctx.computeOnClient(mc -> mc.screen.getClass().getSimpleName());
		System.out.println("[LumenTest] start screen: " + startScreen);
		if (!startScreen.equals("LumenTitleScreen")) throw new AssertionError("При запуске не своё главное меню: " + startScreen);
		// тестовая игра на en_us: «Авто» дал бы английский — базовый прогон по-русски, EN/UK ниже отдельно
		ctx.runOnClient(mc -> ModuleManager.get(ClickGuiModule.class).language.set("Русский"));
		ctx.runOnClient(mc -> dev.lumen.i18n.Lang.startRecording()); // копим строки интерфейса без перевода
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			ctx.runOnClient(mc -> mc.options.menuBackgroundBlurriness().set(blur));
			sp.getClientWorld().waitForChunksRender();
			TestServerContext server = sp.getServer();
			server.runCommand("time set midnight");
			server.runCommand("weather clear");
			server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
			// живучий зомби: тест бьёт его много раз, он не должен умереть
			server.runCommand("execute as @p at @s run summon minecraft:zombie ~ ~ ~2.6 "
					+ "{NoAI:1b,PersistenceRequired:1b,Silent:1b,Health:1000f,attributes:[{id:\"minecraft:max_health\",base:1000d}]}");
			server.runCommand("effect give @p minecraft:speed 600 1 true"); // true — без ванильных частиц у камеры
			server.runCommand("item replace entity @p armor.chest with minecraft:diamond_chestplate");
			server.runCommand("item replace entity @p armor.head with minecraft:iron_helmet");
			server.runCommand("item replace entity @p weapon.mainhand with minecraft:diamond_sword");

			// --- стенд UI-примитивов (шейдеры скруглений и SDF-текста)
			ctx.setScreen(UiPreviewScreen::new);
			ctx.waitTicks(3);
			ctx.takeScreenshot("lumen_ui_primitives");
			ctx.setScreen(() -> null);

			// --- диагностика: чистая ванилла → по одному модулю → всё
			ctx.runOnClient(mc -> {
				for (Module m : ModuleManager.all()) if (m.isToggleable()) m.setEnabled(false);
			});
			ctx.waitTicks(40);
			clearToasts(ctx);
			ctx.takeScreenshot("lumen_diag_0_vanilla");

			ctx.runOnClient(mc -> ModuleManager.byName("Fireflies").setEnabled(true));
			ctx.waitTicks(40);
			clearToasts(ctx);
			ctx.takeScreenshot("lumen_diag_1_fireflies");
			ctx.runOnClient(mc -> ModuleManager.byName("Fireflies").setEnabled(false));

			ctx.runOnClient(mc -> {
				ModuleManager.byName("ViewModel").setEnabled(true);
				ModuleManager.get(ViewModelModule.class).swing.set("Плавная");
			});
			ctx.waitTicks(5);
			clearToasts(ctx);
			ctx.takeScreenshot("lumen_diag_2_hands");

			ctx.runOnClient(mc -> {
				for (String name : ENABLE) ModuleManager.byName(name).setEnabled(true);
			});
			ctx.waitTicks(40);
			clearToasts(ctx);
			ctx.takeScreenshot("lumen_00_idle");

			// --- удар: кольца + частицы + маркер + TargetHUD
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(3);
			boolean gotTarget = ctx.computeOnClient(mc -> TargetTracker.combatTarget() != null);
			ctx.takeScreenshot("lumen_01_hit");
			ctx.waitTicks(15);
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(6);
			ctx.takeScreenshot("lumen_02_hit_later");

			// --- режимы маркера
			for (String mode : new String[]{"Призраки", "Метка"}) {
				ctx.runOnClient(mc -> ModuleManager.get(TargetMarkerModule.class).mode.set(mode));
				ctx.waitTicks(14);
				ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
				ctx.waitTicks(16); // кольца от удара успеют погаснуть — виден сам маркер
				ctx.takeScreenshot("lumen_03_marker_" + (mode.equals("Призраки") ? "ghosts" : "mark"));
			}
			ctx.runOnClient(mc -> ModuleManager.get(TargetMarkerModule.class).mode.set("Круг"));
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(10);
			ctx.takeScreenshot("lumen_03_marker_circle");

			// --- вид от 3-го лица: шляпа, круги прыжка, шлейф
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			ctx.getInput().holdKeyFor(o -> o.keyLeft, 14);
			ctx.getInput().holdKeyFor(o -> o.keyJump, 2);
			ctx.waitTicks(3);
			boolean inAir = ctx.computeOnClient(mc -> !mc.player.onGround());
			ctx.takeScreenshot("lumen_04_third_person");
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			ctx.waitTicks(20);

			// --- меню: окно как у ноутбука 1366x768 с масштабом интерфейса 2 (GUI 683x384)
			ctx.runOnClient(mc -> mc.options.guiScale().set(2));
			ctx.getInput().resizeWindow(1366, 768);
			ctx.waitTicks(5);
			clearToasts(ctx);
			ctx.setScreen(ClickGuiScreen::new);
			ctx.waitTicks(15);
			ctx.takeScreenshot("lumen_05_clickgui");

			// координаты окна меню: 476x300, по центру, на 6px выше (см. ClickGuiScreen.layout)
			double gs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
			int gw = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
			int gh = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
			double ox = (gw - 476) / 2.0, oy = (gh - 300) / 2.0 - 6;
			// ПКМ по заголовку первой карточки (HitRings) — раскрыть настройки
			click(ctx, gs, ox + 190, oy + 46 + 17, GLFW.GLFW_MOUSE_BUTTON_RIGHT);
			ctx.waitTicks(15);
			ctx.takeScreenshot("lumen_06_clickgui_settings");

			// вкладка «Клиент» (5-я) → карточка ClickGUI: пресеты темы и цвета
			click(ctx, gs, ox + 65, oy + 62 + 4 * 22 + 10, GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(5);
			click(ctx, gs, ox + 190, oy + 46 + 17, GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(15);
			ctx.takeScreenshot("lumen_07_clickgui_theme");
			ctx.runOnClient(mc -> ModuleManager.get(ClickGuiModule.class).preset.set("Аврора"));
			ctx.waitTicks(5);
			ctx.takeScreenshot("lumen_08_clickgui_theme_aurora");
			ctx.runOnClient(mc -> ModuleManager.get(ClickGuiModule.class).preset.set("Лайм"));

			// поиск: без клика буквы не ловит; клик по полю → печатаем; Esc — сброс, меню остаётся
			ctx.getInput().typeChars("ring");
			ctx.waitTicks(2);
			boolean strayIgnored = ctx.computeOnClient(mc -> GuiTestAccess.search((ClickGuiScreen) mc.screen).isEmpty());
			click(ctx, gs, ox + 400, oy + 23, GLFW.GLFW_MOUSE_BUTTON_LEFT); // поле поиска
			ctx.getInput().typeChars("ring");
			ctx.waitTicks(10);
			ctx.takeScreenshot("lumen_09_clickgui_search");
			String typed = ctx.computeOnClient(mc -> GuiTestAccess.search((ClickGuiScreen) mc.screen));
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); // Esc сначала чистит поиск
			ctx.waitTicks(3);
			String searchAfterEsc = ctx.computeOnClient(mc -> mc.screen == null ? "closed" : "open");
			// закрыли и открыли меню — поиск снова ждёт клика
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(20);
			ctx.setScreen(ClickGuiScreen::new);
			ctx.waitTicks(15);
			ctx.getInput().typeChars("hud");
			ctx.waitTicks(2);
			boolean reopenIgnored = ctx.computeOnClient(mc -> GuiTestAccess.search((ClickGuiScreen) mc.screen).isEmpty());
			System.out.println("[LumenTest] search: stray keys ignored " + strayIgnored + ", typed after click '" + typed
					+ "', after reopen ignored " + reopenIgnored);
			if (!strayIgnored || !"ring".equals(typed) || !reopenIgnored) throw new AssertionError("Поиск ловит клавиши без клика или не печатает после клика");

			// редактор HUD
			click(ctx, gs, ox + 65, oy + 8 + 284 - 62 + 11, GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(15);
			ctx.takeScreenshot("lumen_10_hud_editor");
			// нетронутая броня после смены окна стоит у хотбара (по формуле по умолчанию)
			HudElement armor = hud(ctx, "armor");
			boolean armorAtHotbar = ctx.computeOnClient(mc -> !armor.isCustom() && Math.abs(armor.getX() - (gw / 2f + 96)) < 0.5f);
			// перетаскивание Info → «своя» позиция; СКМ по нему → обратно по умолчанию
			HudElement info = hud(ctx, "info");
			float ix = ctx.computeOnClient(mc -> info.getX()), iy = ctx.computeOnClient(mc -> info.getY());
			ctx.getInput().setCursorPos((ix + 10) * gs, (iy + 10) * gs);
			ctx.waitTick();
			ctx.getInput().holdMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTick();
			ctx.getInput().setCursorPos((ix + 70) * gs, (iy + 50) * gs);
			ctx.waitTick();
			ctx.getInput().releaseMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(2);
			boolean dragged = ctx.computeOnClient(mc -> info.isCustom() && Math.abs(info.getX() - (ix + 60)) < 1.5f);
			ctx.takeScreenshot("lumen_10b_hud_dragged");
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_MIDDLE);
			ctx.waitTicks(2);
			boolean reset = ctx.computeOnClient(mc -> !info.isCustom() && Math.abs(info.getX() - ix) < 0.5f);
			System.out.println("[LumenTest] armor at hotbar: " + armorAtHotbar + ", hud drag: " + dragged + ", MMB reset: " + reset);
			if (!armorAtHotbar || !dragged || !reset) throw new AssertionError("Позиции HUD: броня/перетаскивание/сброс не работают");
			click(ctx, gs, gw / 2.0, gh / 2.0, GLFW.GLFW_MOUSE_BUTTON_RIGHT); // назад в меню
			ctx.waitTicks(10);
			boolean menuBack = ctx.computeOnClient(mc -> mc.screen instanceof ClickGuiScreen && !ClickGuiScreen.isHudEditing());
			System.out.println("[LumenTest] menu open after Esc in search: " + searchAfterEsc + ", back from HUD editor: " + menuBack);

			// вкладка «Конфиги» (6-я): имя → «Сохранить» — настоящими кликами
			ctx.runOnClient(mc -> {
				for (ConfigProfiles.Profile p : ConfigProfiles.list()) ConfigProfiles.delete(p.name()); // хвосты прошлых прогонов
			});
			click(ctx, gs, ox + 65, oy + 8 + 54 + 5 * 22 + 10, GLFW.GLFW_MOUSE_BUTTON_LEFT); // «Конфиги» — 6-я, после 5 категорий
			ctx.waitTicks(5);
			click(ctx, gs, ox + 130 + 40, oy + 46 + 6, GLFW.GLFW_MOUSE_BUTTON_LEFT); // поле имени
			ctx.getInput().typeChars("PvP FT");
			ctx.waitTicks(2);
			click(ctx, gs, ox + 130 + 225, oy + 46 + 6, GLFW.GLFW_MOUSE_BUTTON_LEFT); // «Сохранить»
			ctx.getInput().setCursorPos((ox + 300) * gs, (oy + 250) * gs); // подсказка не закрывает строку
			ctx.waitTicks(10);
			ctx.takeScreenshot("lumen_30_configs");
			boolean cfgSavedByUi = ctx.computeOnClient(mc -> ConfigProfiles.exists("PvP FT"));
			System.out.println("[LumenTest] configs tab: saved by clicks " + cfgSavedByUi);
			if (!cfgSavedByUi) throw new AssertionError("Вкладка «Конфиги»: имя + «Сохранить» не сохранили конфиг");
			ctx.setScreen(() -> null);
			ctx.waitTicks(2);

			// --- HUD крупным планом (тот же 1366x768, GUI x2): эффекты, цель, клавиши, уведомления
			server.runCommand("effect give @p minecraft:strength 45 1 true");
			server.runCommand("effect give @p minecraft:regeneration 8 0 true");
			// после стрейфа в 3-м лице игрок сбоку — ставим обратно лицом к зомби
			server.runCommand("execute as @p at @e[type=minecraft:zombie,limit=1,sort=nearest] run tp @s ~ ~ ~-2.6 0 0");
			ctx.waitTicks(3);
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.runOnClient(mc -> {
				ModuleManager.byName("Ambience").setEnabled(false);
				ModuleManager.byName("Ambience").setEnabled(true);
				ModuleManager.byName("ChinaHat").setEnabled(false);
			});
			ctx.getInput().holdKey(o -> o.keyDown);
			ctx.waitTicks(8);
			clearToasts(ctx);
			ctx.takeScreenshot("lumen_11_hud");
			ctx.getInput().releaseKey(o -> o.keyDown);
			ctx.runOnClient(mc -> ModuleManager.byName("ChinaHat").setEnabled(true));
			ctx.waitTicks(2);

			// --- прицел: все виды, сразу после удара — виден индикатор атаки
			String[] styles = {"Крест", "Точка", "Круг", "Крест + точка"};
			for (int i = 0; i < styles.length; i++) {
				String st = styles[i];
				ctx.runOnClient(mc -> ModuleManager.get(CrosshairModule.class).style.set(st));
				ctx.waitTicks(14);
				ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
				ctx.waitTicks(3);
				ctx.takeScreenshot("lumen_12_crosshair_" + i);
			}
			ctx.runOnClient(mc -> ModuleManager.get(CrosshairModule.class).style.set("Крест"));

			// --- список модулей слева (как у Feniks: x=0, y=119), HUD-модули не прячем
			HudElement list = hud(ctx, "module_list");
			ctx.runOnClient(mc -> list.setPosition(0, 119));
			ctx.waitTicks(10);
			ctx.takeScreenshot("lumen_13_modulelist_left");
			ctx.runOnClient(mc -> list.resetPosition());

			// --- предмет в руке «на боку»: поворот Z 90, наклон X -30
			ctx.runOnClient(mc -> {
				ViewModelModule vm = ModuleManager.get(ViewModelModule.class);
				vm.rotZ.set(90.0);
				vm.rotX.set(-30.0);
			});
			ctx.waitTicks(15);
			ctx.takeScreenshot("lumen_14_item_rotated");
			ctx.runOnClient(mc -> {
				ViewModelModule vm = ModuleManager.get(ViewModelModule.class);
				vm.rotZ.set(0.0);
				vm.rotX.set(0.0);
			});

			// --- невидимка: удар по невидимому зомби не даёт ни TargetHUD, ни маркера
			ctx.waitTicks(30); // старая цель «остывает» не сразу — ждём, пока удар перезарядится
			server.runCommand("effect give @e[type=minecraft:zombie] minecraft:invisibility 60 0 true");
			ctx.waitTicks(5);
			ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
			ctx.waitTicks(3);
			boolean invisibleHidden = ctx.computeOnClient(mc -> TargetTracker.hudTarget() == null && TargetTracker.combatTarget() == null);
			ctx.takeScreenshot("lumen_15_invisible_target");
			System.out.println("[LumenTest] invisible target hidden: " + invisibleHidden);
			if (!invisibleHidden) throw new AssertionError("Невидимка палится в TargetHUD/маркере");
			server.runCommand("effect clear @e[type=minecraft:zombie] minecraft:invisibility");

			// --- шлейф-шторка без HUD: сбоку и «иду следом» (хвост тянется прямо к камере)
			server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 90 10");
			ctx.runOnClient(mc -> {
				mc.options.hideGui = true;
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			});
			ctx.waitTicks(3);
			ctx.getInput().holdKey(o -> o.keyLeft);
			ctx.waitTicks(12);
			ctx.takeScreenshot("lumen_16_trail_side");
			ctx.getInput().releaseKey(o -> o.keyLeft);
			ctx.getInput().holdKey(o -> o.keyUp);
			ctx.waitTicks(12);
			ctx.takeScreenshot("lumen_17_trail_behind");
			ctx.getInput().releaseKey(o -> o.keyUp);
			ctx.runOnClient(mc -> {
				mc.options.hideGui = false;
				mc.options.setCameraType(CameraType.FIRST_PERSON);
			});

			// --- 10 новых анимаций удара: смотрим в сторону от зомби, замах замедлен в 2 раза
			server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 180 0");
			// hideGui прячет и руку — снимаем с HUD
			ctx.runOnClient(mc -> ModuleManager.get(ViewModelModule.class).swingSpeed.set(0.5));
			String[] anims = {"Мельница", "Сверху", "Выпад", "Взмах вбок", "Обратный взмах", "Диагональ", "Пружина", "Бочка", "Апперкот", "Тычок",
					"Кувырок", "Двойной взмах", "Восьмёрка", "Маятник", "Крест", "Спираль", "Вонзить", "Тряска", "Волна", "Салют"};
			for (int i = 0; i < anims.length; i++) {
				String an = anims[i];
				ctx.runOnClient(mc -> ModuleManager.get(ViewModelModule.class).swing.set(an));
				ctx.waitTicks(14);
				ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
				ctx.waitTicks(4);
				ctx.takeScreenshot("lumen_18_anim_" + i + "a");
				ctx.waitTicks(3);
				ctx.takeScreenshot("lumen_18_anim_" + i + "b");
			}
			ctx.runOnClient(mc -> {
				ModuleManager.get(ViewModelModule.class).swing.set("Плавная");
				ModuleManager.get(ViewModelModule.class).swingSpeed.set(1.0);
			});

			// --- туман: днём, короткая дальность — видно, как горизонт тонет в цвете темы
			server.runCommand("time set noon");
			ctx.runOnClient(mc -> {
				ModuleManager.byName("Ambience").setEnabled(false);
				FogModule fog = ModuleManager.get(FogModule.class);
				fog.end.set(48.0);
				fog.setEnabled(true);
			});
			ctx.waitTicks(10);
			ctx.takeScreenshot("lumen_19_fog");
			ctx.runOnClient(mc -> {
				ModuleManager.get(FogModule.class).setEnabled(false);
				ModuleManager.byName("Ambience").setEnabled(true);
				mc.options.hideGui = false;
			});
			server.runCommand("time set midnight");

			// --- Mouse Tweaks: 3 стака булыжника в хотбаре → Shift+протяжка → в рюкзак; колесо → 1 обратно
			ctx.runOnClient(mc -> ModuleManager.byName("MouseTweaks").setEnabled(true)); // в начале теста всё выключено
			server.runCommand("clear @p minecraft:cobblestone");
			server.runCommand("give @p minecraft:cobblestone 192");
			ctx.waitTicks(5);
			ctx.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			ctx.waitTicks(5);
			int ix0 = (gw - 176) / 2, iy0 = (gh - 166) / 2;
			// тестовый ввод Fabric шлёт кнопки мыши без модификаторов, поэтому Shift+протяжку
			// гоним прямыми событиями — как их строит MouseHandler в игре (модификаторы с момента нажатия)
			ctx.runOnClient(mc -> {
				var scr = mc.screen;
				var lmb = new net.minecraft.client.input.MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, GLFW.GLFW_MOD_SHIFT);
				double hy = iy0 + 142 + 8;
				scr.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(ix0 + 8 + 18 + 8, hy, lmb), false);
				for (int c = 1; c <= 3; c++) {
					double hx = ix0 + 8 + c * 18 + 8;
					scr.mouseDragged(new net.minecraft.client.input.MouseButtonEvent(hx, hy, lmb), 18, 0);
				}
				scr.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(ix0 + 8 + 3 * 18 + 8, hy, lmb));
			});
			int[] afterDrag = ctx.computeOnClient(mc -> cobble(mc.player.getInventory()));
			ctx.takeScreenshot("lumen_20_mousetweaks");
			// колесо вниз над первым слотом рюкзака (там теперь булыжник) → 1 штука в хотбар
			ctx.getInput().setCursorPos((ix0 + 8 + 8) * gs, (iy0 + 84 + 8) * gs);
			ctx.waitTick();
			ctx.getInput().scroll(-1);
			ctx.waitTicks(3);
			int[] afterWheel = ctx.computeOnClient(mc -> cobble(mc.player.getInventory()));
			ctx.setScreen(() -> null);
			System.out.println("[LumenTest] mousetweaks hotbar/main after drag: " + afterDrag[0] + "/" + afterDrag[1]
					+ ", after wheel: " + afterWheel[0] + "/" + afterWheel[1]);
			if (afterDrag[0] != 0 || afterDrag[1] != 192) throw new AssertionError("Shift+протяжка не перекинула все слоты");
			if (afterWheel[0] != 1 || afterWheel[1] != 191) throw new AssertionError("Колесо не переложило 1 предмет");

			// --- бинды команд и метки: ввод в полях меню
			// /trigger не требует прав (op в одиночке нет) — по счёту видно, что команда дошла
			server.runCommand("scoreboard objectives add lumen_bind trigger");
			server.runCommand("scoreboard players enable @p lumen_bind");
			server.runCommand("execute as @p run tp @s 0 -60 0 180 0"); // смотрим на север (−Z)
			CommandBindsModule cbm = ctx.computeOnClient(mc -> ModuleManager.get(CommandBindsModule.class));
			WaypointsModule wpm = ctx.computeOnClient(mc -> ModuleManager.get(WaypointsModule.class));
			CommandBindsSetting.Bind bind = ctx.computeOnClient(mc -> {
				cbm.setEnabled(true);
				wpm.setEnabled(true);
				GuiTestAccess.select(Category.CLIENT); // бинды и метки теперь на вкладке «Клиент»
				GuiTestAccess.collapse(ModuleManager.get(ClickGuiModule.class)); // иначе высокая карточка ClickGUI столкнёт бинды вниз
				GuiTestAccess.expand(cbm);
				GuiTestAccess.expand(wpm);
				return cbm.binds.add();
			});
			WaypointsSetting.Waypoint wp1 = ctx.computeOnClient(mc -> wpm.create(false));
			WaypointsSetting.Waypoint wp2 = ctx.computeOnClient(mc -> wpm.create(false));
			ctx.setScreen(ClickGuiScreen::new);
			ctx.waitTicks(12);
			// команда: печатаем в поле, Enter
			boolean f1 = ctx.computeOnClient(mc -> GuiTestAccess.focus((ClickGuiScreen) mc.screen, bind, "cmd"));
			ctx.getInput().typeChars("/trigger lumen_bind set 7");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
			// клавиша для команды
			ctx.runOnClient(mc -> GuiTestAccess.bind((ClickGuiScreen) mc.screen, bind));
			ctx.getInput().pressKey(GLFW.GLFW_KEY_H);
			// метка 1: имя, Tab → X, «8 -60 -20» пробелами по полям
			boolean f2 = ctx.computeOnClient(mc -> GuiTestAccess.focus((ClickGuiScreen) mc.screen, wp1, "name"));
			ctx.getInput().typeChars("Ивент");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_TAB);
			ctx.getInput().typeChars("8 -60 -20");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
			// метка 2: вставка координат из буфера сразу в три поля
			boolean f3 = ctx.computeOnClient(mc -> {
				mc.keyboardHandler.setClipboard("X: -30.7 Y: -60 Z: 12.2");
				ClickGuiScreen scr = (ClickGuiScreen) mc.screen;
				boolean ok = GuiTestAccess.focus(scr, wp2, "x");
				scr.keyPressed(new net.minecraft.client.input.KeyEvent(GLFW.GLFW_KEY_V, 0, GLFW.GLFW_MOD_CONTROL));
				GuiTestAccess.focus(scr, wp2, "name");
				return ok;
			});
			ctx.getInput().typeChars("База");
			ctx.waitTicks(3);
			ctx.takeScreenshot("lumen_21_editor");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
			String fields = ctx.computeOnClient(mc -> bind.command + "|" + bind.getKey() + "|" + wp1.name + "|" + wp1.x + "," + wp1.y + "," + wp1.z
					+ "|" + wp2.name + "|" + wp2.x + "," + wp2.y + "," + wp2.z);
			ctx.setScreen(() -> null);
			ctx.waitTicks(25); // меню закрывается с анимацией
			System.out.println("[LumenTest] fields focused: " + f1 + "/" + f2 + "/" + f3 + ", values: " + fields);
			if (!fields.equals("/trigger lumen_bind set 7|" + GLFW.GLFW_KEY_H + "|Ивент|8,-60,-20|База|-31,-60,12"))
				throw new AssertionError("Поля меню заполнились не так: " + fields);

			// --- темы: сетка плиток (курсор на «Закат» — сверху его название) и подсказка на заголовке модуля
			ClickGuiModule guiCfg = ctx.computeOnClient(mc -> ModuleManager.get(ClickGuiModule.class));
			ctx.runOnClient(mc -> {
				GuiTestAccess.select(Category.CLIENT);
				GuiTestAccess.expand(guiCfg);
			});
			ctx.setScreen(ClickGuiScreen::new);
			ctx.waitTicks(15);
			double guiScale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
			// карточка ClickGUI — первая в левой колонке: окно x 130, y 46; плитки с y 46+34+6+13, шаг 21
			float[] swatch = ctx.computeOnClient(mc -> GuiTestAccess.toScreen((ClickGuiScreen) mc.screen, 140 + 2 * 21 + 8, 99 + 8));
			ctx.getInput().setCursorPos(swatch[0] * guiScale, swatch[1] * guiScale);
			ctx.waitTicks(4);
			ctx.takeScreenshot("lumen_25_themes");
			float[] header = ctx.computeOnClient(mc -> GuiTestAccess.toScreen((ClickGuiScreen) mc.screen, 130 + 50, 46 + 14));
			ctx.getInput().setCursorPos(header[0] * guiScale, header[1] * guiScale);
			ctx.waitTicks(16); // подсказка появляется через ~0.45 с
			String tipTitle = ctx.computeOnClient(mc -> GuiTestAccess.hoveredTip((ClickGuiScreen) mc.screen));
			ctx.takeScreenshot("lumen_26_tooltip");
			boolean themeOk = ctx.computeOnClient(mc -> {
				guiCfg.preset.set("Киберпанк");
				boolean ok = guiCfg.color1.getArgb() == 0xFFFF00C8 && guiCfg.color2.getArgb() == 0xFF00F0FF;
				guiCfg.preset.set("Лайм");
				return ok && guiCfg.preset.getModes().size() == 48;
			});
			ctx.setScreen(() -> null);
			System.out.println("[LumenTest] tooltip over ClickGUI header: " + tipTitle + ", theme preset applies: " + themeOk);
			if (!"ClickGUI".equals(tipTitle)) throw new AssertionError("Подсказка не нашлась под курсором: " + tipTitle);
			if (!themeOk) throw new AssertionError("Новая тема не применила цвета");

			// бинд в игре: H → /trigger lumen_bind set 7
			ctx.getInput().pressKey(GLFW.GLFW_KEY_H);
			ctx.waitTicks(10);
			int score = server.computeOnServer(s -> {
				var obj = s.getScoreboard().getObjective("lumen_bind");
				var si = obj == null ? null : s.getScoreboard().getPlayerScoreInfo(s.getPlayerList().getPlayers().get(0), obj);
				return si == null ? -1 : si.value();
			});
			System.out.println("[LumenTest] command bind: score after H = " + score);
			if (score != 7) throw new AssertionError("Бинд команды не сработал: " + score);

			// метки в мире: первая впереди (плашка), вторая сзади (стрелка у края)
			server.runCommand("time set midnight");
			ctx.waitTicks(5);
			boolean[] proj = ctx.computeOnClient(mc -> {
				float w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
				var a = dev.lumen.render.Projection.project(wp1.pos().add(0, 0.5, 0), w, h);
				var b = dev.lumen.render.Projection.project(wp2.pos().add(0, 0.5, 0), w, h);
				return new boolean[]{a != null && a.onScreen(w, h), b != null && !b.onScreen(w, h)};
			});
			ctx.takeScreenshot("lumen_22_waypoints");
			System.out.println("[LumenTest] waypoints: front on screen " + proj[0] + ", back off screen " + proj[1]);
			if (!proj[0] || !proj[1]) throw new AssertionError("Проекция меток неверная");

			// --- ивенты FT: ответ /event delay пачкой строк (как на сервере), рамки-объявления, ручной запрос
			checkEventParser();
			server.runCommand("scoreboard objectives add lumen_evq trigger");
			server.runCommand("scoreboard players enable @p lumen_evq");
			java.util.concurrent.atomic.AtomicInteger hidden = new java.util.concurrent.atomic.AtomicInteger();
			java.util.concurrent.atomic.AtomicInteger shown = new java.util.concurrent.atomic.AtomicInteger();
			ctx.runOnClient(mc -> {
				net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME_CANCELED.register((msg, overlay) -> hidden.incrementAndGet());
				net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
					String t = msg.getString().trim();
					if (t.startsWith("[") || t.startsWith("||") || t.startsWith("╔") || t.contains("Vasya")) shown.incrementAndGet();
				});
			});
			EventTimerModule evm = ctx.computeOnClient(mc -> ModuleManager.get(EventTimerModule.class));
			ctx.runOnClient(mc -> {
				EventTestAccess.setQueryCommand("trigger lumen_evq"); // вместо /event delay
				EventTestAccess.setApiOffline(true); // сайт HolyWorld не трогаем — его ответы подаёт тест
				evm.serverMode.set(EventServer.FUNTIME.label); // одиночка — по адресу сервер не узнать
				evm.marks.set("Ближайший");
				evm.setEnabled(true);
				wpm.setEnabled(true);
			});
			// модуль сам спрашивает сервер через ~3 с после входа
			int asked = -1;
			for (int i = 0; i < 400 && (asked = score(server, "lumen_evq")) < 1; i++) ctx.waitTick();
			String[] reply = {"[Ивенты]", "[1] Метеоритный дождь:", "|| Статус: » Заспавнится через 2 мин 42 сек",
					"[2] Аир-дроп:", "|| Статус: » Лутание (27 сек)", "|| Координаты: [12 -60 -25]",
					"[3] Алтарь нежити:", "|| Статус: » Призыв нежити (467 сек)", "|| Координаты: [-20 -60 -40]",
					"[4] Аир-дроп:", "|| Статус: » Air Drop 95 сек", "|| Координаты: [300 -60 -300]"};
			for (String r : reply) server.runCommand("tellraw @a " + json(r));
			ctx.waitTicks(5);
			List<String> ev1 = ctx.computeOnClient(mc -> evm.describeEvents());
			int hidden1 = hidden.get(), shown1 = shown.get();
			ctx.runOnClient(mc -> EventTestAccess.expireReplyWindow(evm)); // дальше — непрошеные сообщения, их не прячем
			// рамки: призвали аир-дроп рядом (в список), загадочный маяк (скрыт по умолчанию); фейк игрока
			server.runCommand("tellraw @a " + json(" ╔══════« Аирдроп »══════╗\n ║ Призван игроком Bob\n ║ на координатах [40 -60 -10]\n ╚══════════════════╝"));
			server.runCommand("tellraw @a " + json(" ╔═════« Загадочный маяк »═════╗\n ║ Призван игроком Eve\n ║ на координатах [5 -60 -5]\n ╚══════════════════════╝"));
			server.runCommand("tellraw @a " + json("Ⓛ [Игрок] Vasya_228 ⇨ [1] До следующего ивента: 5 сек"));
			// плановый ивент появился — рамка другого вида (как на FT): имя в [скобках], уровень лута
			server.runCommand("tellraw @a " + json(" ╔═══╦═╦══╦═╦══╦══╦══╦══╗\n ║\n ║     |||   [Вулкан]   |||\n ║   Уровень лута: Элитный\n"
					+ " ║   Появился на координатах 30 -60 20\n ║\n ╚═══╩═╩══╩═╩══╩══╩══╩══╝"));
			ctx.waitTicks(5);
			List<String> ev2 = ctx.computeOnClient(mc -> evm.describeEvents());
			String nearAlert = ctx.computeOnClient(mc -> EventTestAccess.lastAlert(evm));
			String arrowText = ctx.computeOnClient(mc -> EventTestAccess.arrowText(evm));
			String tempWp = "";
			for (int i = 0; i < 100 && tempWp.isEmpty(); i++) {
				ctx.waitTick();
				tempWp = ctx.computeOnClient(mc -> {
					StringBuilder b = new StringBuilder();
					for (WaypointsSetting.Waypoint w : wpm.points.list())
						if (w.isTemporary()) b.append(w.name).append('@').append(w.x).append(',').append(w.y).append(',').append(w.z).append(';');
					return b.toString();
				});
			}
			boolean tempNotSaved = ctx.computeOnClient(mc -> !wpm.points.toJson().toString().contains("Аир-дроп"));
			ctx.waitTicks(3);
			ctx.takeScreenshot("lumen_27_events");
			// /event delay вручную: видно в чате, список заменяется; объявленный аир-дроп подтвердился и не задвоился
			for (String r : new String[]{"[Ивенты]", "[1] До следующего ивента: 2 сек", "[2] Аир-дроп:", "|| Статус: » Лутание (50 сек)", "|| Координаты: [42 -60 -12]"})
				server.runCommand("tellraw @a " + json(r));
			List<String> ev3 = List.of();
			for (int i = 0; i < 300; i++) {
				ctx.waitTick();
				ev3 = ctx.computeOnClient(mc -> evm.describeEvents());
				if (ev3.contains("Следующий ивент||0|")) break;
			}
			System.out.println("[LumenTest] events: asked score " + asked + ", list " + ev1 + " (hidden " + hidden1 + ", shown " + shown1
					+ "), after announces " + ev2 + ", temp waypoints " + tempWp + ", not saved " + tempNotSaved
					+ ", manual " + ev3 + ", hidden total " + hidden.get() + ", shown total " + shown.get());
			if (asked < 1) throw new AssertionError("Таймер ивентов не спросил сервер сам");
			List<String> want1 = List.of("Метеоритный дождь|до спавна|162|", "Аир-дроп|лутание|27|12,-60,-25",
					"Алтарь нежити|призыв нежити|467|-20,-60,-40", "Аир-дроп|до старта|95|300,-60,-300");
			if (!sameEvents(ev1, want1)) throw new AssertionError("Список /event delay разобрался не так: " + ev1);
			if (hidden1 != reply.length || shown1 != 0) throw new AssertionError("Ответ не спрятался целиком: hidden " + hidden1 + ", shown " + shown1);
			List<String> want2 = new ArrayList<>(want1);
			want2.add("Аир-дроп|призван|-|40,-60,-10"); // маяк скрыт, фейк не принят
			want2.add("Вулкан|появился · элитный|-|30,-60,20");
			if (!sameEvents(ev2, want2)) throw new AssertionError("Объявления/фейк разобрались не так: " + ev2);
			if (!tempWp.equals("Аир-дроп@12,-60,-25;")) throw new AssertionError("Метка на ближайший ивент: " + tempWp);
			if (!tempNotSaved) throw new AssertionError("Временная метка попала в конфиг");
			System.out.println("[LumenTest] events: near alert «" + nearAlert + "», arrow «" + arrowText + "»");
			if (!nearAlert.matches("Вулкан рядом · \\d+ м · дойдёшь за \\d+:\\d\\d")) throw new AssertionError("Тревога рядом: " + nearAlert);
			if (!arrowText.matches("[^|]+\\|\\d+ м\\|\\d+:\\d\\d")) throw new AssertionError("Стрелка к ивенту: " + arrowText);
			// вулкан сервер ещё не подтвердил — остаётся из объявления
			if (!sameEvents(ev3, List.of("Вулкан|появился · элитный|-|30,-60,20", "Следующий ивент||0|", "Аир-дроп|лутание|50|42,-60,-12")))
				throw new AssertionError("Ручной /event delay: " + ev3);
			// спрятан только ответ на свою команду; рамки, фейк и ручной список — видны
			if (hidden.get() != reply.length || shown.get() != 9)
				throw new AssertionError("Непрошеные сообщения спрятались: hidden " + hidden.get() + ", shown " + shown.get());

			// смена мира (у FT лобби → анархия — другое измерение) — модуль сам переспрашивает сервер
			server.runCommand("scoreboard players enable @p lumen_evq"); // trigger срабатывает раз, потом его надо разрешить снова
			ctx.runOnClient(mc -> EventTestAccess.postponeQuery(evm)); // переспрашивать должна именно смена мира
			int before = score(server, "lumen_evq");
			server.runCommand("execute in minecraft:the_nether run tp @p 0 128 0");
			int afterPortal = before;
			for (int i = 0; i < 900 && (afterPortal = score(server, "lumen_evq")) <= before; i++) ctx.waitTick();
			server.runCommand("execute in minecraft:overworld run tp @p 0 -60 0 180 0");
			ctx.waitTicks(20);
			System.out.println("[LumenTest] events re-asked after world change: " + before + " → " + afterPortal);
			if (afterPortal <= before) throw new AssertionError("После смены мира сервер не переспросили");

			// --- HolyWorld: адрес — только «может быть Прайм», подтверждает табло; хаб/Лайт/Классик — молчим
			ctx.runOnClient(mc -> {
				EventTestAccess.setAddress("mc.holyworld.ru");
				evm.serverMode.set("Авто");
			});
			server.runCommand("scoreboard objectives add lumen_sb dummy " + json("-◆- СолоЛайт 1.21 #1 -◆-"));
			server.runCommand("scoreboard objectives setdisplay sidebar lumen_sb");
			ctx.waitTicks(60);
			EventServer onLite = ctx.computeOnClient(mc -> evm.server());
			server.runCommand("scoreboard objectives modify lumen_sb displayname " + json("⚔ Прайм #2 ⚔"));
			EventServer onPrime = null;
			for (int i = 0; i < 100 && (onPrime = ctx.computeOnClient(mc -> evm.server())) == null; i++) ctx.waitTick();
			server.runCommand("scoreboard objectives remove lumen_sb");
			ctx.runOnClient(mc -> EventTestAccess.setAddress(null));
			System.out.println("[LumenTest] HW board: lite → " + onLite + ", prime → " + onPrime);
			if (onLite != null) throw new AssertionError("HW: на Лайте модуль не должен работать: " + onLite);
			if (onPrime != EventServer.HW_PRIME) throw new AssertionError("HW: Прайм по табло не узнан: " + onPrime);

			// --- HolyWorld Прайм: в чат не пишем (там /event открывает иконку), всё — с сайта
			server.runCommand("scoreboard players enable @p lumen_evq");
			int primeBefore = score(server, "lumen_evq");
			long t0 = System.currentTimeMillis();
			java.util.function.LongFunction<String> iso = sec -> java.time.Instant.ofEpochMilli(t0 + sec * 1000).toString();
			String timetable = "{\"bosses\":\"" + iso.apply(3600) + "\",\"golden_bob\":\"" + iso.apply(5000) + "\",\"pandora_box\":\""
					+ iso.apply(120) + "\",\"ancient_city\":\"" + iso.apply(7200) + "\"}";
			String current = "[{\"id\":{\"uuid\":\"1\"},\"server\":\"1\",\"plugin\":\"golden_bob\",\"state\":\"RUNNING\"},"
					+ "{\"id\":{\"uuid\":\"2\"},\"server\":\"2\",\"plugin\":\"golden_bob\",\"state\":\"RUNNING\"},"
					+ "{\"id\":{\"uuid\":\"3\"},\"server\":\"1\",\"plugin\":\"bosses\",\"state\":\"PENDING\"}]";
			ctx.runOnClient(mc -> evm.serverMode.set(EventServer.HW_PRIME.label));
			ctx.waitTicks(3); // смена сервера сбрасывает список — данные сайта подаём после
			ctx.runOnClient(mc -> EventTestAccess.applyPrime(evm, timetable, current));
			ctx.waitTicks(120);
			List<String> prime = ctx.computeOnClient(mc -> evm.describeEvents());
			int primeAfter = score(server, "lumen_evq");
			ctx.takeScreenshot("lumen_29_events_hw_prime");
			System.out.println("[LumenTest] HW Прайм: " + prime + ", trigger " + primeBefore + " → " + primeAfter);
			long el = (System.currentTimeMillis() - t0) / 1000;
			if (!sameEvents(prime, List.of("Золотой БоБ||0|", "Ящик Пандоры||" + (120 - el) + "|", "Боссы||" + (3600 - el) + "|",
					"Древний город||" + (7200 - el) + "|")))
				throw new AssertionError("Расписание Прайма: " + prime);
			if (primeAfter != primeBefore) throw new AssertionError("На Прайме модуль написал команду в чат");

			// --- лобби без команды (ванилла «Unknown or incomplete command»): после «неизвестной команды»
			// молчим до смены мира, обе строки ошибки прячем; новый мир — спрашиваем снова
			int hiddenBeforeHub = hidden.get();
			ctx.runOnClient(mc -> {
				EventTestAccess.setQueryCommand("lumen_no_such_cmd"); // ванилла ответит «Unknown or incomplete command…»
				evm.serverMode.set(EventServer.FUNTIME.label);
			});
			boolean hubMissing = false;
			for (int i = 0; i < 900 && !(hubMissing = ctx.computeOnClient(mc -> EventTestAccess.commandMissing(evm))); i++) ctx.waitTick();
			ctx.waitTicks(5); // вторая строка ванильной ошибки «…<--[HERE]»
			int hubHidden = hidden.get() - hiddenBeforeHub;
			ctx.runOnClient(mc -> EventTestAccess.allowQueryNow(evm));
			ctx.waitTicks(40);
			long hubLastQuery = ctx.computeOnClient(mc -> EventTestAccess.lastQuery(evm));
			String hubStatus = ctx.computeOnClient(mc -> EventTestAccess.emptyStatus(evm));
			server.runCommand("execute in minecraft:the_nether run tp @p 0 128 0");
			long hubRequery = 0;
			for (int i = 0; i < 400 && (hubRequery = ctx.computeOnClient(mc -> EventTestAccess.lastQuery(evm))) == 0; i++) ctx.waitTick();
			server.runCommand("execute in minecraft:overworld run tp @p 0 -60 0 180 0");
			ctx.waitTicks(20);

			System.out.println("[LumenTest] hub: missing " + hubMissing + " (hidden " + hubHidden + "), after allow lastQuery " + hubLastQuery
					+ ", status «" + hubStatus + "», re-asked " + hubRequery);
			if (!hubMissing) throw new AssertionError("Хаб: «неизвестную команду» не узнали");
			if (hubHidden != 2) throw new AssertionError("Хаб: ошибка команды не спрятана (обе строки): " + hubHidden);
			if (hubLastQuery != 0) throw new AssertionError("Хаб: после «неизвестной команды» модуль снова спросил");
			if (!hubStatus.startsWith("Тут нет /")) throw new AssertionError("Хаб: статус " + hubStatus);
			if (hubRequery == 0) throw new AssertionError("Хаб: после смены мира не спросили снова");
			ctx.runOnClient(mc -> {
				EventTestAccess.setQueryCommand("trigger lumen_evq");
				evm.serverMode.set("Авто");
			});

			// --- Zoom: держим «клавишу» — приближение до силы из настройки, колесо добавляет, отпустили — назад
			var zoom = ctx.computeOnClient(mc -> ModuleManager.get(dev.lumen.module.view.ZoomModule.class));
			ctx.runOnClient(mc -> {
				zoom.setEnabled(true);
				zoom.strength.set(4.0);
				dev.lumen.module.view.ZoomModule.forceHeld = true;
			});
			ctx.waitTicks(40);
			float zoomIn = ctx.computeOnClient(mc -> zoom.factor());
			boolean wheelEaten = ctx.computeOnClient(mc -> zoom.onScroll(1));
			ctx.waitTicks(40);
			float zoomWheel = ctx.computeOnClient(mc -> zoom.factor());
			clearToasts(ctx);
			ctx.takeScreenshot("lumen_33_zoom");
			ctx.runOnClient(mc -> dev.lumen.module.view.ZoomModule.forceHeld = false);
			ctx.waitTicks(40);
			float zoomOut = ctx.computeOnClient(mc -> zoom.factor());
			boolean wheelFree = ctx.computeOnClient(mc -> !zoom.onScroll(1));
			System.out.println("[LumenTest] zoom: in " + zoomIn + ", wheel " + zoomWheel + " (eaten " + wheelEaten + "), out " + zoomOut + ", free " + wheelFree);
			if (Math.abs(zoomIn - 4) > 0.05 || Math.abs(zoomWheel - 5) > 0.05 || Math.abs(zoomOut - 1) > 0.01 || !wheelEaten || !wheelFree)
				throw new AssertionError("Zoom: " + zoomIn + " / " + zoomWheel + " / " + zoomOut);

			// --- метка смерти: умерли — метка на месте гибели; подошли к ней — пропала
			var death = ctx.computeOnClient(mc -> ModuleManager.get(dev.lumen.module.util.DeathMarkModule.class));
			server.runCommand("gamerule keep_inventory true");
			server.runCommand("execute in minecraft:overworld run tp @p 25 -60 25");
			ctx.runOnClient(mc -> {
				death.setEnabled(true);
				wpm.setEnabled(true);
			});
			ctx.waitTicks(10);
			server.runCommand("kill @p");
			String mark = "";
			for (int i = 0; i < 200 && (mark = ctx.computeOnClient(mc -> EventTestAccess.deathMark(death))).isEmpty(); i++) ctx.waitTick();
			ctx.waitTicks(10);
			ctx.runOnClient(mc -> {
				mc.player.respawn();
				mc.setScreen(null);
			});
			ctx.waitTicks(40);
			server.runCommand("execute in minecraft:overworld run tp @p 0 -60 0 -45 10"); // лицом к метке
			ctx.waitTicks(20);
			String markAfterRespawn = ctx.computeOnClient(mc -> EventTestAccess.deathMark(death));
			ctx.takeScreenshot("lumen_34_death_mark");
			ctx.runOnClient(mc -> EventTestAccess.expireDeathGrace(death));
			server.runCommand("execute in minecraft:overworld run tp @p 25 -60 26");
			ctx.waitTicks(20);
			String markReached = ctx.computeOnClient(mc -> EventTestAccess.deathMark(death));
			System.out.println("[LumenTest] death mark: " + mark + ", after respawn " + markAfterRespawn + ", reached " + markReached);
			if (!mark.matches("Смерть \\d\\d:\\d\\d@25,-60,25")) throw new AssertionError("Метка смерти: " + mark);
			if (!markAfterRespawn.equals(mark)) throw new AssertionError("Метка смерти пропала после возрождения: " + markAfterRespawn);
			if (!markReached.equals(mark + "!")) throw new AssertionError("Метка смерти не убралась, когда дошли: " + markReached);

			// --- счётчик предметов: весь инвентарь и вторая рука
			var counter = ctx.computeOnClient(mc -> ModuleManager.get(dev.lumen.module.hud.ItemCounterModule.class));
			server.runCommand("give @p minecraft:totem_of_undying 2");
			server.runCommand("give @p minecraft:ender_pearl 20");
			server.runCommand("item replace entity @p weapon.offhand with minecraft:golden_apple 5");
			ctx.runOnClient(mc -> counter.setEnabled(true));
			ctx.waitTicks(10);
			String counts = ctx.computeOnClient(mc -> counter.countsText());

			// --- обводка блока: смотрим на бревно в упор — рисуем свою рамку
			var outline = ctx.computeOnClient(mc -> ModuleManager.get(dev.lumen.module.world.BlockOutlineModule.class));
			server.runCommand("setblock 0 -59 2 minecraft:oak_log");
			server.runCommand("execute in minecraft:overworld run tp @p 0.5 -60 0.5 -15 10"); // бревно чуть правее прицела
			ctx.runOnClient(mc -> outline.setEnabled(true));
			ctx.waitTicks(20);
			int outlineFrames = ctx.computeOnClient(mc -> outline.frames);
			clearToasts(ctx);
			ctx.takeScreenshot("lumen_35_outline_counter");

			// --- FullBright: ночью в закрытой каменной коробке без света — с модулем заметно светлее
			var fullBright = ctx.computeOnClient(mc -> ModuleManager.get(dev.lumen.module.world.FullBrightModule.class));
			server.runCommand("time set midnight");
			server.runCommand("fill 60 -61 60 66 -55 66 minecraft:stone hollow");
			server.runCommand("execute in minecraft:overworld run tp @p 63.5 -60 63.5 0 30");
			ctx.runOnClient(mc -> {
				fullBright.setEnabled(false);
				mc.options.hideGui = true; // меряем только мир, без HUD
			});
			ctx.waitTicks(20);
			double darkLum = meanLuminance(ctx.takeScreenshot("lumen_35b_fullbright_off"));
			ctx.runOnClient(mc -> fullBright.setEnabled(true));
			ctx.waitTicks(10);
			double brightLum = meanLuminance(ctx.takeScreenshot("lumen_35c_fullbright_on"));
			ctx.runOnClient(mc -> {
				fullBright.setEnabled(false);
				mc.options.hideGui = false;
			});
			server.runCommand("fill 60 -61 60 66 -55 66 minecraft:air");
			server.runCommand("execute in minecraft:overworld run tp @p 0.5 -60 0.5 -15 10");
			ctx.waitTicks(10);
			System.out.println("[LumenTest] fullbright: luminance off " + String.format(java.util.Locale.ROOT, "%.1f", darkLum)
					+ ", on " + String.format(java.util.Locale.ROOT, "%.1f", brightLum));
			if (!(brightLum > darkLum * 2 && brightLum > 40))
				throw new AssertionError("FullBright не осветлил темноту: " + darkLum + " → " + brightLum);

			// --- язык: HUD и меню по-английски и по-украински; «Авто» берёт язык Minecraft
			var guiMod = ctx.computeOnClient(mc -> ModuleManager.get(ClickGuiModule.class));
			ctx.runOnClient(mc -> guiMod.language.set("English"));
			ctx.waitTicks(3);
			String enActive = ctx.computeOnClient(mc -> dev.lumen.i18n.Lang.active().name());
			ctx.takeScreenshot("lumen_36_hud_en");
			ctx.setScreen(ClickGuiScreen::new);
			ctx.waitTicks(15);
			ctx.takeScreenshot("lumen_37_clickgui_en");
			double lgs = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
			int lgw = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
			int lgh = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
			double lox = (lgw - 476) / 2.0, loy = (lgh - 300) / 2.0 - 6;
			click(ctx, lgs, lox + 190, loy + 46 + 17, GLFW.GLFW_MOUSE_BUTTON_RIGHT); // настройки первой карточки
			ctx.waitTicks(15);
			ctx.takeScreenshot("lumen_38_settings_en");
			ctx.runOnClient(mc -> guiMod.language.set("Українська"));
			ctx.waitTicks(3);
			String ukActive = ctx.computeOnClient(mc -> dev.lumen.i18n.Lang.active().name());
			ctx.takeScreenshot("lumen_39_settings_uk");
			ctx.setScreen(() -> null);
			ctx.waitTicks(3);
			ctx.takeScreenshot("lumen_40_hud_uk");
			ctx.runOnClient(mc -> guiMod.language.set(dev.lumen.i18n.Lang.AUTO));
			ctx.waitTicks(3);
			String autoActive = ctx.computeOnClient(mc -> dev.lumen.i18n.Lang.active().name()); // игра на en_us
			ctx.runOnClient(mc -> guiMod.language.set("Русский"));
			ctx.waitTicks(3);
			String ruActive = ctx.computeOnClient(mc -> dev.lumen.i18n.Lang.active().name());
			String trEn = ctx.computeOnClient(mc -> dev.lumen.i18n.Lang.to(dev.lumen.i18n.Lang.Code.EN, "Вулкан рядом · 36 м · дойдёшь за 0:06"));
			String trUk = ctx.computeOnClient(mc -> dev.lumen.i18n.Lang.to(dev.lumen.i18n.Lang.Code.UK, "5 конфигов"));
			String trEn1 = ctx.computeOnClient(mc -> dev.lumen.i18n.Lang.to(dev.lumen.i18n.Lang.Code.EN, "1 конфиг"));
			String resolved = ctx.computeOnClient(mc -> dev.lumen.i18n.Lang.resolve("Авто", "uk_ua") + "," + dev.lumen.i18n.Lang.resolve("Авто", "ru_ru")
					+ "," + dev.lumen.i18n.Lang.resolve("Авто", "de_de") + "," + dev.lumen.i18n.Lang.resolve("English", "uk_ua"));
			System.out.println("[LumenTest] lang: active " + enActive + "/" + ukActive + "/" + autoActive + "/" + ruActive + ", resolve " + resolved
					+ ", «" + trEn + "», «" + trUk + "», «" + trEn1 + "»");
			if (!(enActive + ukActive + autoActive + ruActive).equals("ENUKENRU")) throw new AssertionError("Переключение языка: " + enActive + ukActive + autoActive + ruActive);
			if (!resolved.equals("UK,RU,EN,EN")) throw new AssertionError("Язык по Minecraft: " + resolved);
			if (trEn.matches(".*[А-Яа-яЁё].*")) throw new AssertionError("Тревога не перевелась: " + trEn);
			if (!trUk.equals("5 конфігів")) throw new AssertionError("Множественное число UK: " + trUk);
			if (!trEn1.equals("1 config")) throw new AssertionError("Множественное число EN: " + trEn1);
			server.runCommand("setblock 0 -59 2 minecraft:air");
			System.out.println("[LumenTest] item counter: " + counts + ", outline frames " + outlineFrames);
			if (!counts.equals("Тотемы=2,Яблоки=5,Чарки=0,Перлы=20,Зелья=0")) throw new AssertionError("Счётчик предметов: " + counts);
			if (outlineFrames <= 0) throw new AssertionError("Обводка блока не рисуется");

			// --- конфиги: сохранить → поменять → загрузить; строка для друга; привязка к миру грузит сама
			String cfg = ctx.computeOnClient(mc -> {
				var ml = ModuleManager.get(dev.lumen.module.hud.ModuleListModule.class);
				int wps = wpm.points.list().size();
				ml.maxRows.set(12.0);
				boolean saved = ConfigProfiles.save("Тест A");
				ml.maxRows.set(25.0);
				ml.showCategory.set(false);
				boolean loaded = ConfigProfiles.load("Тест A");
				String back = ml.maxRows.get() + "|" + ml.showCategory.isOn();
				String exp = ConfigProfiles.export("Тест A");
				String json = ConfigTestAccess.decode(exp);
				boolean clean = json != null && json.contains("\"ModuleList\"") && !json.contains("\"nick\"") && !json.contains("\"Метки\"");
				String imp1 = ConfigProfiles.importText(exp, "Друг");
				String imp2 = ConfigProfiles.importText(exp, "Друг");
				String junk = ConfigProfiles.importText("привет", "x");
				boolean bound = ConfigProfiles.toggleBinding("Тест A");
				return saved + "|" + loaded + "|" + back + "|" + (exp != null && exp.startsWith("LUMEN-CFG:")) + "|" + clean + "|" + imp1 + "|" + imp2
						+ "|" + junk + "|" + bound + "|" + (wpm.points.list().size() == wps) + "|len " + (exp == null ? -1 : exp.length());
			});
			ctx.runOnClient(mc -> {
				ConfigProfiles.load("Друг"); // активный — другой, привязанный к миру должен загрузиться сам
				ModuleManager.get(dev.lumen.module.hud.ModuleListModule.class).maxRows.set(4.0);
				ConfigTestAccess.forgetServer(); // «перезашли»
			});
			ctx.waitTicks(3);
			String autoCfg = ctx.computeOnClient(mc -> ConfigProfiles.active() + "|"
					+ ModuleManager.get(dev.lumen.module.hud.ModuleListModule.class).maxRows.get());
			ctx.runOnClient(mc -> {
				ConfigProfiles.toggleBinding("Тест A");
				for (ConfigProfiles.Profile p : ConfigProfiles.list()) ConfigProfiles.delete(p.name());
			});
			System.out.println("[LumenTest] configs: " + cfg + ", auto on join " + autoCfg);
			if (!cfg.startsWith("true|true|12.0|true|true|true|Друг|Друг (2)|null|true|true|"))
				throw new AssertionError("Конфиги: сохранение/загрузка/обмен: " + cfg);
			if (!autoCfg.equals("Тест A|12.0")) throw new AssertionError("Конфиг, привязанный к серверу, не загрузился сам: " + autoCfg);

			// --- проверки
			List<String> crashed = ctx.computeOnClient(mc -> {
				List<String> off = new ArrayList<>();
				for (String name : ENABLE) {
					Module m = ModuleManager.byName(name);
					if (!m.isEnabled()) off.add(name);
				}
				return off;
			});
			ctx.runOnClient(mc -> ConfigManager.save());
			boolean configSaved = Files.exists(FabricLoader.getInstance().getConfigDir().resolve("lumen-visuals.json"));

			System.out.println("[LumenTest] target after hit: " + gotTarget);
			System.out.println("[LumenTest] in air after jump: " + inAir);
			System.out.println("[LumenTest] modules disabled by errors: " + crashed);
			System.out.println("[LumenTest] config saved: " + configSaved);
			if (!crashed.isEmpty()) throw new AssertionError("Модули упали и выключились: " + crashed);
			if (!evm.isEnabled()) throw new AssertionError("EventTimer упал и выключился");
			if (!gotTarget) throw new AssertionError("Удар не дошёл до TargetTracker");
			if (!configSaved) throw new AssertionError("Конфиг не сохранился");
		}

		// --- главное меню Lumen → «Аккаунты»: ник с клавиатуры, кубик, поиск, вход кликом по строке, удаление в два клика
		ctx.waitForScreen(TitleScreen.class);
		ctx.waitTicks(20); // панель и кнопки проявляются
		ctx.runOnClient(mc -> dev.lumen.i18n.Lang.startRecording()); // строки меню и аккаунтов — все в словаре?
		boolean lumenTitle = ctx.computeOnClient(mc -> mc.screen instanceof dev.lumen.gui.LumenTitleScreen);
		double ts = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
		String account = ctx.computeOnClient(mc -> mc.getUser().getName());
		ctx.takeScreenshot("lumen_23_title");
		float[] accBtn = ctx.computeOnClient(mc -> GuiTestAccess.titleButton(mc.screen, 2));
		click(ctx, ts, accBtn[0], accBtn[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(10);
		boolean accountsOpen = ctx.computeOnClient(mc -> mc.screen instanceof dev.lumen.gui.AccountsScreen);
		ctx.getInput().typeChars("Lumen_Test"); // без клика — буквы идут в поле нового ника
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
		ctx.waitTicks(3);
		String nick = ctx.computeOnClient(mc -> mc.getUser().getName());
		boolean offlineId = ctx.computeOnClient(mc -> mc.getUser().getProfileId()
				.equals(net.minecraft.core.UUIDUtil.createOfflinePlayerUUID("Lumen_Test")));
		// кубик: случайный ник в поле → Enter — добавлен и выбран
		float[] dice = ctx.computeOnClient(mc -> GuiTestAccess.accountsDice(mc.screen));
		click(ctx, ts, dice[0], dice[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(2);
		String rnd = ctx.computeOnClient(mc -> GuiTestAccess.accountsNick(mc.screen));
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
		ctx.waitTicks(3);
		String afterRnd = ctx.computeOnClient(mc -> mc.getUser().getName());
		boolean savedInConfig = ctx.computeOnClient(mc -> dev.lumen.util.NickManager.toJson().toString().contains("Lumen_Test"));
		ctx.waitTicks(15); // строка состояния «Вход под ником …»
		ctx.takeScreenshot("lumen_24_accounts");
		// поиск: клик по полю, «lumen» — остаётся только Lumen_Test
		float[] search = ctx.computeOnClient(mc -> GuiTestAccess.accountsSearch(mc.screen));
		click(ctx, ts, search[0], search[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.getInput().typeChars("lumen");
		ctx.waitTicks(3);
		List<String> found = ctx.computeOnClient(mc -> GuiTestAccess.accountsRows(mc.screen));
		ctx.takeScreenshot("lumen_24b_accounts_search");
		for (int i = 0; i < 5; i++) ctx.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); // снять фокус с поиска (экран не закрывается)
		ctx.waitTicks(2);
		boolean stillOpen = ctx.computeOnClient(mc -> mc.screen instanceof dev.lumen.gui.AccountsScreen);
		List<String> rowsAll = ctx.computeOnClient(mc -> GuiTestAccess.accountsRows(mc.screen));
		// клик по строке Lumen_Test → вход под ним; по первой (лаунчер) → свой аккаунт
		int testRow = rowsAll.indexOf("Lumen_Test");
		float[] rowTest = ctx.computeOnClient(mc -> GuiTestAccess.accountsRow(mc.screen, testRow));
		click(ctx, ts, rowTest[0], rowTest[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		String byRow = ctx.computeOnClient(mc -> mc.getUser().getName());
		// «Сбросить ник» в шапке → аккаунт лаунчера; потом снова Lumen_Test — и назад кликом по строке лаунчера
		ctx.waitTicks(2);
		ctx.takeScreenshot("lumen_24e_accounts_reset");
		float[] reset = ctx.computeOnClient(mc -> GuiTestAccess.accountsReset(mc.screen));
		click(ctx, ts, reset[0], reset[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		String afterReset = ctx.computeOnClient(mc -> mc.getUser().getName());
		click(ctx, ts, rowTest[0], rowTest[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		float[] row0 = ctx.computeOnClient(mc -> GuiTestAccess.accountsRow(mc.screen, 0));
		click(ctx, ts, row0[0], row0[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(3);
		String back = ctx.computeOnClient(mc -> mc.getUser().getName());
		// корзина у Lumen_Test: первый клик — «нажми ещё раз», второй — удаляет
		float[] trash = ctx.computeOnClient(mc -> GuiTestAccess.accountsTrash(mc.screen, testRow));
		click(ctx, ts, trash[0], trash[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(2);
		boolean keptAfterOne = ctx.computeOnClient(mc -> dev.lumen.util.NickManager.find("Lumen_Test") != null);
		click(ctx, ts, trash[0], trash[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(2);
		boolean removedAfterTwo = ctx.computeOnClient(mc -> dev.lumen.util.NickManager.find("Lumen_Test") == null);
		ctx.runOnClient(mc -> dev.lumen.util.NickManager.forget(rnd));
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(5);
		boolean titleAgain = ctx.computeOnClient(mc -> mc.screen instanceof dev.lumen.gui.LumenTitleScreen);
		List<String> menuMisses = ctx.computeOnClient(mc -> dev.lumen.i18n.Lang.misses());
		System.out.println("[LumenTest] title: lumen " + lumenTitle + ", accounts open " + accountsOpen + ", nick " + account + " → " + nick
				+ " (offline uuid " + offlineId + "), random " + rnd + " → " + afterRnd + ", saved " + savedInConfig + ", search " + found
				+ ", esc keeps " + stillOpen + ", by row " + byRow + ", reset " + afterReset + ", back " + back + ", delete " + keptAfterOne + "/" + removedAfterTwo
				+ ", title again " + titleAgain + ", misses " + menuMisses);
		if (!lumenTitle) throw new AssertionError("Главное меню не своё");
		if (!accountsOpen) throw new AssertionError("Кнопка «Аккаунты» не открыла экран");
		if (!nick.equals("Lumen_Test") || !offlineId) throw new AssertionError("Ник не сменился: " + nick);
		if (!dev.lumen.util.NickManager.valid(rnd) || !afterRnd.equals(rnd)) throw new AssertionError("Случайный ник: " + rnd + " → " + afterRnd);
		if (!savedInConfig) throw new AssertionError("Ник не попал в конфиг");
		if (!found.equals(List.of("Lumen_Test"))) throw new AssertionError("Поиск по никам: " + found);
		if (!stillOpen) throw new AssertionError("Esc в поиске закрыл экран");
		if (!byRow.equals("Lumen_Test")) throw new AssertionError("Клик по строке не сменил ник: " + byRow);
		if (!afterReset.equals(account)) throw new AssertionError("«Сбросить ник» не вернул аккаунт: " + afterReset);
		if (!back.equals(account)) throw new AssertionError("Аккаунт лаунчера не вернулся: " + back);
		if (!keptAfterOne || !removedAfterTwo) throw new AssertionError("Удаление в два клика: " + keptAfterOne + "/" + removedAfterTwo);
		if (!titleAgain) throw new AssertionError("Esc не вернул в главное меню");
		if (!menuMisses.isEmpty()) throw new AssertionError("Нет перевода в меню/аккаунтах: " + menuMisses);

		// главное меню и аккаунты по-английски — скрины для глаз
		ctx.runOnClient(mc -> ModuleManager.get(ClickGuiModule.class).language.set("English"));
		ctx.waitTicks(3);
		ctx.takeScreenshot("lumen_24c_title_en");
		ctx.runOnClient(mc -> ModuleManager.get(ClickGuiModule.class).language.set("Українська"));
		ctx.setScreen(() -> new dev.lumen.gui.AccountsScreen(net.minecraft.client.Minecraft.getInstance().screen));
		ctx.waitTicks(10);
		ctx.takeScreenshot("lumen_24d_accounts_uk");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.runOnClient(mc -> ModuleManager.get(ClickGuiModule.class).language.set("Русский"));
		ctx.waitTicks(3);

		// --- перенос старого конфига: SwingAnimation («Апперкот», включён) → настройки ViewModel
		String migrated = ctx.computeOnClient(mc -> {
			try {
				var cfgFile = FabricLoader.getInstance().getConfigDir().resolve("lumen-visuals.json");
				Files.writeString(cfgFile, "{\"modules\":{\"SwingAnimation\":{\"enabled\":true,\"settings\":{\"Анимация\":\"Апперкот\","
						+ "\"Скорость замаха\":1.3,\"Не опускать после удара\":true}},\"ViewModel\":{\"enabled\":false,\"settings\":{\"Размер предмета\":0.55}}}}");
				ConfigManager.load();
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			ViewModelModule vm = ModuleManager.get(ViewModelModule.class);
			return vm.isEnabled() + "|" + vm.swing.get() + "|" + vm.swingSpeed.get() + "|" + vm.noDip.isOn() + "|" + vm.scale.get();
		});
		System.out.println("[LumenTest] SwingAnimation config migrated: " + migrated);
		if (!migrated.equals("true|Апперкот|1.3|true|0.55")) throw new AssertionError("Перенос конфига SwingAnimation: " + migrated);

		// --- перевод: все тексты модулей и настроек есть в словаре на оба языка; что не перевелось — в файл
		List<String> untranslated = ctx.computeOnClient(mc -> {
			java.util.Set<String> all = new java.util.TreeSet<>();
			for (dev.lumen.module.Category c : dev.lumen.module.Category.values()) all.add(c.getTitle());
			for (Module m : ModuleManager.all()) {
				all.add(m.getDescription());
				all.add(m.getAbout());
				for (var st : m.getSettings()) {
					all.add(st.getName());
					if (st.getDescription() != null) all.add(st.getDescription());
					if (st instanceof dev.lumen.setting.ModeSetting ms) all.addAll(ms.getModes());
				}
			}
			List<String> bad = new ArrayList<>();
			for (String t : all) {
				if (t == null || !t.matches("(?s).*[А-Яа-яЁёІіЇїЄєҐґ].*") || t.equals("Русский") || t.equals("Українська")) continue;
				for (var code : new dev.lumen.i18n.Lang.Code[]{dev.lumen.i18n.Lang.Code.UK, dev.lumen.i18n.Lang.Code.EN}) {
					if (!dev.lumen.i18n.Lang.has(code, t)) bad.add(code + " " + t);
				}
			}
			java.util.Set<String> dump = new java.util.TreeSet<>(dev.lumen.i18n.Lang.misses());
			for (String b : bad) dump.add(b.substring(3));
			try {
				Files.writeString(FabricLoader.getInstance().getGameDir().resolve("lang_untranslated.txt"), String.join("\n", dump));
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			return bad;
		});
		System.out.println("[LumenTest] lang: static untranslated " + untranslated.size() + (untranslated.isEmpty() ? "" : " " + untranslated.subList(0, Math.min(10, untranslated.size()))));
		if (!untranslated.isEmpty()) throw new AssertionError("Нет перевода: " + untranslated.size() + " строк, см. lang_untranslated.txt");
	}

	/** Счёт игрока в trigger-цели, -1 — нет. */
	private static int score(TestServerContext server, String objective) {
		return server.computeOnServer(s -> {
			var obj = s.getScoreboard().getObjective(objective);
			var si = obj == null ? null : s.getScoreboard().getPlayerScoreInfo(s.getPlayerList().getPlayers().get(0), obj);
			return si == null ? -1 : si.value();
		});
	}

	/** Текст для tellraw: строка в кавычках, \\n внутри — перевод строки. */
	private static String json(String text) {
		return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
	}

	/** Списки ивентов «имя|фаза|секунд|xyz» совпадают; секунды — с допуском 3 (тики идут). */
	private static boolean sameEvents(List<String> got, List<String> want) {
		if (got.size() != want.size()) return false;
		for (int i = 0; i < got.size(); i++) {
			String[] a = got.get(i).split("\\|", -1), b = want.get(i).split("\\|", -1);
			if (a.length != 4 || !a[0].equals(b[0]) || !a[1].equals(b[1]) || !a[3].equals(b[3])) return false;
			if (b[2].equals("-") || a[2].equals("-")) {
				if (!a[2].equals(b[2])) return false;
			} else if (Math.abs(Long.parseLong(a[2]) - Long.parseLong(b[2])) > 3) return false;
		}
		return true;
	}

	/** Разбор текстов ивентов: время, имя, координаты, фейки. */
	private static void checkEventParser() {
		var msk = java.time.ZonedDateTime.of(2026, 12, 8, 17, 30, 0, 0, java.time.ZoneId.of("Europe/Moscow"));
		var late = msk.withHour(23);
		Object[][] secs = {
				{"До следующего ивента: 1393 секунд", 1393L},
				{"До следующего ивента: 23 минут 13 секунд", 1393L},
				{"До следующего ивента: 23:13", 1393L},
				{"До следующего ивента: 1:02:03", 3723L},
				{"[Ивенты] [1] Вулкан: || Статус: » Начнётся через 32 сек || Редкость", 32L},
				{"вулкан элитный до извержения 157 секунд", 157L},
				{"Ивент начнётся через 1 ч. 5 мин.", 3900L},
				{"Ивент через 2 часа", 7200L},
				{"Следующий ивент в 18:00", 1800L},
				{"Мистический сундук в 340 м от тебя", -1L},
				{"Мистический сундук появился на координатах X: 120 Y: 70 Z: -340", -1L},
				{"Маяк-убийца появится через 3 минуты: 40 -60 30", 180L},
		};
		List<String> bad = new ArrayList<>();
		for (Object[] c : secs) {
			long got = EventText.seconds(EventText.normalize((String) c[0]), msk);
			if (got != (Long) c[1]) bad.add(c[0] + " → " + got);
		}
		long overnight = EventText.seconds(EventText.normalize("Ивент в 01:00"), late.withMinute(30));
		if (overnight != 5400) bad.add("в 01:00 из 23:30 → " + overnight);
		String[][] names = {
				{"вулкан элитный до извержения 157 секунд", "Вулкан"},
				{"[1] Маяк убийца через 5 мин", "Маяк-убийца"},
				{"Сундук смерти откроется через 2 минуты", "Сундук смерти"},
				{"Ивент «Золотая лихорадка» через 10 мин", "Золотая лихорадка"},
				{"До следующего ивента: 1393 секунд", null},
		};
		for (String[] c : names) {
			String got = EventText.name(c[0]);
			if (!java.util.Objects.equals(got, c[1])) bad.add("имя " + c[0] + " → " + got);
		}
		Object[][] xyz = {
				{"Мистический сундук появился на координатах X: 120 Y: 70 Z: -340", "120,70,-340"},
				{"ивент: x120 y70 z-340", "120,70,-340"},
				{"Маяк-убийца появится через 3 минуты: 40 -60 30", "40,-60,30"},
				{"Вулкан на 1200, 70, -3400", "1200,70,-3400"},
				{"Вулкан на 100.5 64 -200.7", "100,64,-200"},
				{"До следующего ивента: 1393 секунд", "null"},
				{"Вулкан: 12 500 30", "null"}, // y вне мира — не координаты
		};
		for (Object[] c : xyz) {
			int[] got = EventText.coords(EventText.normalize((String) c[0]));
			String s = got == null ? "null" : got[0] + "," + got[1] + "," + got[2];
			if (!s.equals(c[1])) bad.add("коорд. " + c[0] + " → " + s);
		}
		Object[][] fake = {
				{"[G] Vasya_228 » До следующего ивента: 5 секунд", true},
				{"Steve: вулкан на 100 64 200", true},
				{"FunTime » До следующего ивента: 5 секунд", false},
				{"[Ивенты] Вулкан появился", false},
				{"[1] Вулкан: Начнётся через 32 сек", false},
		};
		for (Object[] c : fake) {
			boolean got = EventText.looksLikePlayerChat(EventText.normalize((String) c[0]));
			if (got != (Boolean) c[1]) bad.add("фейк " + c[0] + " → " + got);
		}
		// формат FunTime: заголовок, записи, поля, рамки
		if (!EventText.isListHeader(EventText.normalize("[Ивенты]"))) bad.add("заголовок [Ивенты]");
		var e1 = EventText.listEntry("[2] Аир-дроп:");
		if (e1 == null || e1.index() != 2 || !e1.name().equals("Аир-дроп") || !e1.rest().isEmpty()) bad.add("запись [2] Аир-дроп → " + e1);
		var e2 = EventText.listEntry("[1] До следующего ивента: 7 мин 10 сек");
		if (e2 == null || !e2.isNextUnknown() || EventText.seconds(EventText.normalize(e2.rest())) != 430) bad.add("запись «до следующего» → " + e2);
		if (EventText.listEntry("Ⓛ [Игрок] Vasya ⇨ [1] До следующего ивента: 5 сек") != null) bad.add("запись из чата игрока");
		var f1 = EventText.listField("|| Статус: » Лутание (27 сек)");
		if (f1 == null || !f1.key().equals("статус") || !f1.value().equals("Лутание (27 сек)")) bad.add("поле статус → " + f1);
		var f2 = EventText.listField("|| Координаты: [2343 108 -60]");
		int[] c2 = f2 == null ? null : EventText.coords(EventText.normalize(f2.value()));
		if (c2 == null || c2[0] != 2343 || c2[1] != 108 || c2[2] != -60) bad.add("поле координаты → " + f2);
		String[][] phases = {
				{"Заспавнится через 2 мин 42 сек", "Метеоритный дождь", "до спавна"},
				{"Лутание (27 сек)", "Аир-дроп", "лутание"},
				{"Air Drop 27 сек", "Аир-дроп", "до старта"},
				{"Алтарь нежити 57 сек", "Алтарь нежити", "до старта"},
				{"Призыв нежити (467 сек)", "Алтарь нежити", "призыв нежити"},
		};
		for (String[] c : phases) {
			String got = EventText.phase(c[0], c[1]);
			if (!got.equals(c[2])) bad.add("фаза " + c[0] + " → " + got);
		}
		if (!"Загадочный маяк".equals(EventText.boxTitle(" ╔═════« Загадочный маяк »═════╗\n ║ Призван игроком X\n ║ на координатах [1 64 3]")))
			bad.add("рамка маяка");
		if (EventText.boxTitle("Ⓛ X ⇨ « Аирдроп » [1 64 3]") != null) bad.add("рамка из чата игрока");
		if (!EventText.displayName("Аирдроп").equals("Аир-дроп") || !EventText.displayName("Загадочный маяк").equals("Загадочный маяк"))
			bad.add("канонические имена");
		if (!EventText.format(1393).equals("23:13") || !EventText.format(4000).equals("1:06:40")) bad.add("формат времени");
		// HolyWorld Прайм: имена, фейки в чате
		String[][] hwNames = {{"Боссы", "Боссы"}, {"Босс появился", "Босс"}, {"Ящик Пандоры через 2 мин", "Ящик Пандоры"},
				{"Боссы появятся через 5 минут", "Боссы"}};
		for (String[] c : hwNames) {
			String got = EventText.name(c[0]);
			if (!c[1].equals(got)) bad.add("имя HW " + c[0] + " → " + got);
		}
		Object[][] hwChat = {
				{"ɢ | Wertyozzzz сигма крипер: Таинственный корабль появится через минуту", true},
				{"ʟ | «ᴄᴏɴᴛʀᴀʙᴀɴᴅᴀ» Coka_CoJla Парень Нефора: lozer69 верни седло", true},
				{"▶ Таинственный корабль появится через минуту на рандомных координатах.", false},
				{"Лобби ▶ Команды не существует", false},
				{"|| Статус: » Лутание (27 сек)", false},
		};
		for (Object[] c : hwChat) {
			boolean got = EventText.looksLikePlayerChat(EventText.normalize((String) c[0]));
			if (got != (Boolean) c[1]) bad.add("чат HW " + c[0] + " → " + got);
		}
		// сайт HolyWorld: расписание и идущие на Прайме
		var plan = HolyWorldApi.timetable("{\"bosses\":\"2026-12-09T13:00:00Z\",\"pandora_box\":\"2026-12-09T08:00:00Z\",\"x\":\"не время\",\"test_chamber\":\"2026-12-09T09:00:00Z\"}");
		String planS = plan.stream().map(p -> p.name() + "@" + java.time.Instant.ofEpochMilli(p.at())).toList().toString();
		if (!planS.equals("[Ящик Пандоры@2026-12-09T08:00:00Z, Испытательное сумасшествие@2026-12-09T09:00:00Z, Боссы@2026-12-09T13:00:00Z]"))
			bad.add("расписание Прайма → " + planS);
		var run = HolyWorldApi.running("[{\"plugin\":\"bosses\",\"state\":\"RUNNING\"},{\"plugin\":\"bosses\",\"state\":\"RUNNING\"},{\"plugin\":\"new_thing\",\"state\":\"RUNNING\"},{\"plugin\":\"golden_bob\",\"state\":\"PENDING\"}]");
		if (!run.equals(List.of("Боссы", "New thing"))) bad.add("идущие на Прайме → " + run);
		if (EventServer.byAddress("mc.holyworld.ru") != EventServer.HW_PRIME || EventServer.byAddress("funtime.sh") != EventServer.FUNTIME
				|| EventServer.byAddress("mc.reallyworld.ru") != null || EventServer.byAddress("hypixel.net") != null)
			bad.add("сервер по адресу");
		// «неизвестная команда» (лобби FT, ванилла, хаб HW)
		if (!EventText.isUnknownCommand(EventText.normalize("Неизвестная или неполная команда. См. ниже, чтобы найти ошибку\nevent delay<--[ЗДЕСЬ]"))
				|| !EventText.isUnknownCommand(EventText.normalize("Лобби ▶ Команды не существует"))
				|| !EventText.isUnknownCommand(EventText.normalize("Unknown or incomplete command, see below for error"))
				|| EventText.isUnknownCommand(EventText.normalize("[1] До следующего ивента: 7 мин 10 сек")))
			bad.add("неизвестная команда");
		// стрелка к ивенту: 0 — прямо, плюс — вправо (смотришь на юг — запад справа)
		float[][] bear = {{0.5f, 0.5f, 0, 0, 100, 0}, {0.5f, 0.5f, 0, -100, 0, (float) (Math.PI / 2)}, {0.5f, 0.5f, 0, 100, 0, (float) (-Math.PI / 2)},
				{0.5f, 0.5f, 90, -100, 0, 0}, {0.5f, 0.5f, -90, -100, 0, (float) Math.PI}};
		for (float[] c : bear) {
			float got = EventTestAccess.bearing(c[0], c[1], c[2], (int) c[3], (int) c[4]);
			if (Math.abs(Math.abs(got) - Math.abs(c[5])) > 0.01 || Math.abs(c[5]) < 3 && Math.abs(got - c[5]) > 0.01)
				bad.add("стрелка yaw " + c[2] + " к " + (int) c[3] + "," + (int) c[4] + " → " + got);
		}
		System.out.println("[LumenTest] event parser: " + (bad.isEmpty() ? "ok" : bad));
		if (!bad.isEmpty()) throw new AssertionError("Разбор текстов ивентов: " + bad);
	}

	/** Клик настоящей мышью в точку GUI-координат. */
	private static void click(ClientGameTestContext ctx, double guiScale, double x, double y, int button) {
		ctx.getInput().setCursorPos(x * guiScale, y * guiScale);
		ctx.waitTick();
		ctx.getInput().pressMouse(button);
	}

	/** Булыжник: {в хотбаре, в рюкзаке}. */
	private static int[] cobble(net.minecraft.world.entity.player.Inventory inv) {
		int hot = 0, main = 0;
		for (int i = 0; i < 36; i++) {
			var st = inv.getItem(i);
			if (st.is(net.minecraft.world.item.Items.COBBLESTONE)) {
				if (i < 9) hot += st.getCount();
				else main += st.getCount();
			}
		}
		return new int[]{hot, main};
	}

	private static HudElement hud(ClientGameTestContext ctx, String id) {
		return ctx.computeOnClient(mc -> HudManager.all().stream().filter(e -> e.getId().equals(id)).findFirst().orElseThrow());
	}

	/** Ванильные тосты (ачивки) закрывают угол экрана на скриншотах. */
	private static void clearToasts(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> mc.getToastManager().clear());
	}

	/** Средняя яркость скриншота (0–255): для проверки FullBright. */
	private static double meanLuminance(java.nio.file.Path png) {
		try {
			java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(png.toFile());
			long sum = 0;
			int n = 0;
			for (int y = 0; y < img.getHeight(); y += 4) {
				for (int x = 0; x < img.getWidth(); x += 4) {
					int rgb = img.getRGB(x, y);
					sum += (((rgb >> 16) & 0xFF) * 299 + ((rgb >> 8) & 0xFF) * 587 + (rgb & 0xFF) * 114) / 1000;
					n++;
				}
			}
			return n == 0 ? 0 : (double) sum / n;
		} catch (java.io.IOException e) {
			throw new AssertionError("Не прочитал скриншот " + png, e);
		}
	}
}
