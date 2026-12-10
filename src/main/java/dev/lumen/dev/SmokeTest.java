package dev.lumen.dev;

import dev.lumen.LumenClient;
import dev.lumen.gui.AccountsScreen;
import dev.lumen.gui.ClickGuiScreen;
import dev.lumen.gui.LumenTitleScreen;
import dev.lumen.i18n.Lang;
import dev.lumen.module.Module;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.client.ClickGuiModule;
import dev.lumen.module.world.BlockOutlineModule;
import dev.lumen.module.world.FirefliesModule;
import dev.lumen.module.world.FullBrightModule;
import dev.lumen.module.world.JumpCirclesModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Дымовой тест для загрузчиков без своего тестового фреймворка (NeoForge, Forge, Quilt).
 * Включается только флагом {@code -Dlumen.smoke=true}: без него — ни одного действия.
 *
 * <p>Главное меню → «Аккаунты» → новый плоский мир → удар по свинье, системное сообщение →
 * ClickGUI → выход. По дороге снимает скриншоты (screenshots/smoke_*.png) и отмечает, какие
 * хуки сработали; в конце пишет в лог строку {@code [LumenSmoke] RESULT ...} и закрывает игру.
 */
public final class SmokeTest {
	public static final boolean ON = Boolean.getBoolean("lumen.smoke");
	/** Хуки, которые обязаны сработать на любом загрузчике. */
	private static final List<String> EXPECTED = List.of("tick", "crosshair", "hudBeforeChat", "hudAfterChat", "world",
			"attack", "systemMessage", "join", "outline");
	private static final int TIMEOUT_TICKS = 20 * 240;

	private static final Set<String> FIRED = new TreeSet<>();
	private static int step, wait, total, idle;
	private static boolean titleOk, accountsOk, clickGuiOk;

	private SmokeTest() {
	}

	public static void mark(String hook) {
		if (ON) FIRED.add(hook);
	}

	public static void tick(Minecraft mc) {
		if (!ON) return;
		total++;
		if (total > TIMEOUT_TICKS && step < 100) {
			finish(mc, "timeout on step " + step);
			return;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		switch (step) {
			case 0 -> { // ждём главное меню после загрузки ресурсов
				if (!mc.isGameLoadFinished() || mc.getOverlay() != null) return;
				if (mc.screen instanceof TitleScreen) {
					titleOk = mc.screen instanceof LumenTitleScreen;
					log("title screen: " + mc.screen.getClass().getName());
					next(60);
				} else if (++idle > 40) {
					// чистая папка игры: сначала онбординг доступности — пропускаем, как сделал бы игрок
					log("skip first screen: " + (mc.screen == null ? "null" : mc.screen.getClass().getName()));
					mc.options.onboardAccessibility = false;
					mc.options.save();
					mc.setScreen(new TitleScreen());
					idle = 0;
				}
			}
			case 1 -> {
				shot(mc, "smoke_01_title");
				mc.setScreen(new AccountsScreen(mc.screen));
				next(40);
			}
			case 2 -> {
				accountsOk = mc.screen instanceof AccountsScreen;
				shot(mc, "smoke_02_accounts");
				mc.setScreen(new TitleScreen());
				next(20);
			}
			case 3 -> {
				log("back to title: " + (mc.screen == null ? "null" : mc.screen.getClass().getSimpleName()));
				for (Class<? extends Module> m : List.of(FirefliesModule.class, JumpCirclesModule.class, BlockOutlineModule.class,
						FullBrightModule.class))
					ModuleManager.get(m).setEnabled(true);
				WorldDataConfiguration data = WorldDataConfiguration.DEFAULT;
				LevelSettings settings = new LevelSettings("LumenSmoke", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
						new GameRules(data.enabledFeatures()), data);
				mc.createWorldOpenFlows().createFreshLevel("LumenSmoke", settings, WorldOptions.defaultWithRandomSeed(),
						WorldPresets::createFlatWorldDimensions, mc.screen);
				next(0);
			}
			case 4 -> { // мир загрузился
				if (mc.player != null && mc.level != null && mc.screen == null) {
					log("in world");
					mc.player.setXRot(70); // смотрим в землю — чтобы была обводка блока (хук outline)
					mc.player.connection.sendCommand("summon minecraft:pig ~ ~ ~3");
					mc.player.connection.sendCommand("tellraw @s \"lumen smoke\"");
					next(100);
				}
			}
			case 5 -> {
				Entity pig = null;
				for (Entity e : mc.level.entitiesForRendering()) if (e != mc.player && e.getType().toShortString().equals("pig")) pig = e;
				if (pig != null) {
					mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, pig.getEyePosition());
					mc.gameMode.attack(mc.player, pig);
				}
				log("pig found: " + (pig != null));
				next(30);
			}
			case 6 -> {
				shot(mc, "smoke_03_world");
				mc.setScreen(new ClickGuiScreen());
				next(40);
			}
			case 7 -> {
				clickGuiOk = mc.screen instanceof ClickGuiScreen;
				shot(mc, "smoke_04_clickgui");
				mc.setScreen(null);
				next(10);
			}
			case 8 -> finish(mc, null);
			default -> {
			}
		}
	}

	private static void next(int ticks) {
		step++;
		wait = ticks;
	}

	private static void finish(Minecraft mc, String error) {
		step = 100;
		List<String> missing = EXPECTED.stream().filter(h -> !FIRED.contains(h)).toList();
		boolean ok = error == null && missing.isEmpty() && titleOk && accountsOk && clickGuiOk;
		log("hooks fired " + FIRED + ", missing " + missing);
		log("lang " + Lang.active() + ", language setting " + ModuleManager.get(ClickGuiModule.class).language.get());
		log("RESULT " + (ok ? "OK" : "FAIL") + " title=" + titleOk + " accounts=" + accountsOk + " clickgui=" + clickGuiOk
				+ (error == null ? "" : " error=" + error));
		mc.stop();
	}

	private static void shot(Minecraft mc, String name) {
		Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), 1, msg -> log("screenshot " + name));
	}

	private static void log(String s) {
		LumenClient.LOGGER.info("[LumenSmoke] {}", s);
	}
}
