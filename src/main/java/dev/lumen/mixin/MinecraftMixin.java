package dev.lumen.mixin;

import dev.lumen.LumenClient;
import dev.lumen.gui.LumenTitleScreen;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.client.ClickGuiModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	/** Minecraft создан — модулям (на NeoForge/Forge они грузятся раньше него). */
	@Inject(method = "<init>", at = @At("RETURN"))
	private void lumen$created(CallbackInfo ci) {
		dev.lumen.module.Module.bindMinecraft((Minecraft) (Object) this);
	}

	/** Конец клиентского тика — тик модулей, клавиши, автосохранение конфига. */
	@Inject(method = "tick", at = @At("TAIL"))
	private void lumen$tick(CallbackInfo ci) {
		LumenClient.onTick((Minecraft) (Object) this);
	}

	/** Игра закрывается (destroy пишет «Stopping!») — сохраняем конфиг, пока всё живо. */
	@Inject(method = "destroy", at = @At("HEAD"))
	private void lumen$stop(CallbackInfo ci) {
		LumenClient.onStop();
	}

	/** Главное меню Lumen вместо ванильного: {@code setScreen(new TitleScreen())} снаружи. */
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen lumen$titleScreenArg(Screen screen) {
		return lumen$swap(screen);
	}

	/**
	 * …и {@code screen = new TitleScreen()} внутри setScreen (setScreen(null) без мира — например, выход из мира).
	 * STORE — сразу после записи в параметр, до {@code this.screen = screen} и {@code screen.init(...)}.
	 */
	@ModifyVariable(method = "setScreen", at = @At("STORE"), argsOnly = true)
	private Screen lumen$titleScreenStore(Screen screen) {
		return lumen$swap(screen);
	}

	private static Screen lumen$swap(Screen screen) {
		if (screen != null && screen.getClass() == TitleScreen.class) {
			try {
				if (ModuleManager.get(ClickGuiModule.class).customMenu.isOn()) return new LumenTitleScreen();
			} catch (IllegalStateException notYet) {
				// модули ещё не зарегистрированы — пусть будет ванильное
			}
		}
		return screen;
	}
}
