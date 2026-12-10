package dev.lumen;

import dev.lumen.combat.TargetTracker;
import dev.lumen.config.ConfigManager;
import dev.lumen.config.ConfigProfiles;
import dev.lumen.dev.SmokeTest;
import dev.lumen.gui.ClickGuiScreen;
import dev.lumen.hud.HudManager;
import dev.lumen.i18n.Lang;
import dev.lumen.module.Module;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.client.ClickGuiModule;
import dev.lumen.module.combat.HitParticlesModule;
import dev.lumen.module.combat.HitRingsModule;
import dev.lumen.module.combat.TargetMarkerModule;
import dev.lumen.module.hud.ArmorModule;
import dev.lumen.module.hud.InfoModule;
import dev.lumen.module.hud.ItemCounterModule;
import dev.lumen.module.hud.KeystrokesModule;
import dev.lumen.module.hud.ModuleListModule;
import dev.lumen.module.hud.NotificationsModule;
import dev.lumen.module.hud.PotionsModule;
import dev.lumen.module.hud.TargetHudModule;
import dev.lumen.module.hud.WatermarkModule;
import dev.lumen.module.view.CrosshairModule;
import dev.lumen.module.view.LowFireModule;
import dev.lumen.module.view.NoHurtCamModule;
import dev.lumen.module.view.ViewModelModule;
import dev.lumen.module.view.ZoomModule;
import dev.lumen.module.util.CommandBindsModule;
import dev.lumen.module.util.DeathMarkModule;
import dev.lumen.module.util.EventTimerModule;
import dev.lumen.module.util.MouseTweaksModule;
import dev.lumen.module.util.WaypointsModule;
import dev.lumen.util.NickManager;
import dev.lumen.module.world.AmbienceModule;
import dev.lumen.module.world.BlockOutlineModule;
import dev.lumen.module.world.FogModule;
import dev.lumen.module.world.FullBrightModule;
import dev.lumen.module.world.ChinaHatModule;
import dev.lumen.module.world.FirefliesModule;
import dev.lumen.module.world.JumpCirclesModule;
import dev.lumen.module.world.TrailsModule;
import dev.lumen.render.WorldRenderer3D;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.function.Function;

/**
 * Ядро мода, одинаковое для всех загрузчиков. Точка входа загрузчика (Fabric/Quilt, NeoForge, Forge)
 * заполняет {@link dev.lumen.platform.Platform}, зовёт {@link #init()}, регистрирует {@link #keyMappings()}
 * и шлёт рендер мира в {@link #renderWorld}. Остальные события приходят из своих миксинов в ванильные
 * методы (тик, HUD, удар, чат, вход в мир, выход из игры) — их не надо повторять под каждый загрузчик.
 */
public final class LumenClient {
	public static final Logger LOGGER = LoggerFactory.getLogger("Lumen");

	private static KeyMapping openGui;
	private static List<KeyMapping> keys = List.of();
	private static KeyMapping.Category category;
	private static boolean initialized, inWorld;
	/**
	 * Системные сообщения приходят через API загрузчика (Fabric ClientReceiveMessageEvents.ALLOW_GAME),
	 * а не через общий ChatListenerMixin: так другие моды видят честное «сообщение отменено».
	 */
	public static boolean externalChatHook;

	private LumenClient() {
	}

	/**
	 * @param categoryFactory как загрузчик заводит категорию клавиш: Fabric — {@code KeyMapping.Category::register}
	 *                        (ванильный реестр), NeoForge — {@code KeyMapping.Category::new} и потом своё событие.
	 */
	public static void init(Function<Identifier, KeyMapping.Category> categoryFactory) {
		if (initialized) return;
		initialized = true;
		Lang.load();
		registerModules();
		ConfigManager.load();

		category = categoryFactory.apply(Identifier.fromNamespaceAndPath("lumen", "main"));
		openGui = new KeyMapping("key.lumen.clickgui", GLFW.GLFW_KEY_RIGHT_SHIFT, category);
		ZoomModule.key = new KeyMapping("key.lumen.zoom", GLFW.GLFW_KEY_C, category);
		keys = List.of(openGui, ZoomModule.key);

		LOGGER.info("Lumen Visuals {} ({}) загружен: {} модулей", dev.lumen.platform.Platform.version(),
				dev.lumen.platform.Platform.loader(), ModuleManager.all().size());
	}

	public static boolean isInitialized() {
		return initialized;
	}

	public static KeyMapping.Category keyCategory() {
		return category;
	}

	/** Клавиши мода — загрузчик регистрирует их своим способом. */
	public static List<KeyMapping> keyMappings() {
		return keys;
	}

	// ------------------------------------------------------------------ события (зовут миксины и загрузчики)

	/** Удар по сущности (клиентская сторона) — источник для HitRings/HitParticles/TargetMarker. */
	public static void onAttack(Entity target) {
		if (!initialized) return;
		SmokeTest.mark("attack");
		TargetTracker.handleAttack(target);
	}

	/** Рендер мира после сущностей: эффекты пишут в общий буфер, ванилла сама сбрасывает его дальше. */
	public static void renderWorld(PoseStack poses, MultiBufferSource buffers) {
		Minecraft mc = Minecraft.getInstance();
		if (!initialized || mc.player == null || mc.level == null) return;
		SmokeTest.mark("world");
		WorldRenderer3D r = new WorldRenderer3D(poses, buffers, mc.gameRenderer.getMainCamera(),
				mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
		for (Module m : ModuleManager.all()) {
			if (!m.isEnabled()) continue;
			try {
				m.onWorldRender(r);
			} catch (RuntimeException e) {
				// один сломанный модуль не должен ронять игру — выключаем его и пишем в лог
				LOGGER.error("Модуль {} упал при рендере, выключаю", m.getName(), e);
				m.setEnabled(false);
			}
		}
	}

	/** Ванильную обводку блока не рисуем: свою рисует BlockOutlineModule. */
	public static boolean hideVanillaBlockOutline() {
		if (!initialized) return false;
		SmokeTest.mark("outline");
		return ModuleManager.get(BlockOutlineModule.class).isEnabled();
	}

	/** Свой прицел вместо ванильного; true — нарисовали свой, ванильный не нужен. */
	public static boolean renderCrosshair(GuiGraphics g) {
		if (!initialized) return false;
		SmokeTest.mark("crosshair");
		CrosshairModule c = ModuleManager.get(CrosshairModule.class);
		if (!c.isEnabled()) return false;
		c.render(g);
		return true;
	}

	/** Ванильные иконки эффектов прячем, если включён свой HUD эффектов. */
	public static boolean hideVanillaEffects() {
		if (!initialized) return false;
		PotionsModule p = ModuleManager.get(PotionsModule.class);
		return p.isEnabled() && p.hideVanilla.isOn();
	}

	/** Перед чатом: метки — под чатом и HUD-модулями, но поверх мира. */
	public static void renderBeforeChat(GuiGraphics g) {
		if (!initialized) return;
		SmokeTest.mark("hudBeforeChat");
		WaypointsModule w = ModuleManager.get(WaypointsModule.class);
		if (w.isEnabled() && !Minecraft.getInstance().options.hideGui) w.renderHud(g);
	}

	/** После чата: HUD-модули. */
	public static void renderAfterChat(GuiGraphics g, DeltaTracker delta) {
		if (!initialized) return;
		SmokeTest.mark("hudAfterChat");
		HudManager.renderAll(g, delta);
	}

	/** Системное сообщение сервера; false — спрятать (таймер ивентов съел ответ /event delay). */
	public static boolean onSystemMessage(Component message, boolean overlay) {
		if (!initialized) return true;
		SmokeTest.mark("systemMessage");
		try {
			return ModuleManager.get(EventTimerModule.class).onGameMessage(message, overlay);
		} catch (RuntimeException e) {
			LOGGER.error("EventTimer не разобрал сообщение", e);
			return true; // чат важнее — сообщение показываем
		}
	}

	/** Зашли в мир/на сервер — «когда заходил» на экране аккаунтов. */
	public static void onJoin() {
		if (!initialized) return;
		SmokeTest.mark("join");
		NickManager.touch();
	}

	/** Игра закрывается — сохраняем конфиг. */
	public static void onStop() {
		if (initialized) ConfigManager.save();
	}

	private static void registerModules() {
		// клиент
		ModuleManager.register(new ClickGuiModule());
		// бой
		ModuleManager.register(new HitRingsModule());
		ModuleManager.register(new HitParticlesModule());
		ModuleManager.register(new TargetMarkerModule());
		// мир
		ModuleManager.register(new FirefliesModule());
		ModuleManager.register(new JumpCirclesModule());
		ModuleManager.register(new TrailsModule());
		ModuleManager.register(new ChinaHatModule());
		ModuleManager.register(new AmbienceModule());
		ModuleManager.register(new FogModule());
		ModuleManager.register(new BlockOutlineModule());
		ModuleManager.register(new FullBrightModule());
		// HUD
		ModuleManager.register(new WatermarkModule());
		ModuleManager.register(new ModuleListModule());
		ModuleManager.register(new TargetHudModule());
		ModuleManager.register(new KeystrokesModule());
		ModuleManager.register(new PotionsModule());
		ModuleManager.register(new ArmorModule());
		ModuleManager.register(new InfoModule());
		ModuleManager.register(new NotificationsModule());
		ModuleManager.register(new ItemCounterModule());
		// вид
		ModuleManager.register(new ViewModelModule());
		ModuleManager.register(new CrosshairModule());
		ModuleManager.register(new NoHurtCamModule());
		ModuleManager.register(new LowFireModule());
		ModuleManager.register(new ZoomModule());

		ModuleManager.register(new MouseTweaksModule());
		ModuleManager.register(new CommandBindsModule());
		ModuleManager.register(new WaypointsModule());
		ModuleManager.register(new EventTimerModule());
		ModuleManager.register(new DeathMarkModule());
	}

	/** Конец клиентского тика (MinecraftMixin). */
	public static void onTick(Minecraft mc) {
		if (!initialized) return;
		Lang.update(ModuleManager.get(ClickGuiModule.class).language.get());
		boolean nowInWorld = mc.player != null && mc.level != null;
		if (inWorld && !nowInWorld) TargetTracker.reset(); // вышли из мира
		inWorld = nowInWorld;
		SmokeTest.mark("tick");
		SmokeTest.tick(mc);
		ConfigManager.tick();
		NickManager.applySaved(); // до входа на сервер (в т.ч. quick play)
		while (openGui.consumeClick()) {
			if (mc.screen == null) mc.setScreen(new ClickGuiScreen());
		}
		ConfigProfiles.tick(mc.player != null && mc.level != null);
		if (mc.player == null || mc.level == null) return;
		for (Module m : ModuleManager.all()) {
			if (!m.isEnabled()) continue;
			try {
				m.onTick();
			} catch (RuntimeException e) {
				LOGGER.error("Модуль {} упал в тике, выключаю", m.getName(), e);
				m.setEnabled(false);
			}
		}
	}
}
