package dev.lumen.mixin;

import dev.lumen.module.ModuleManager;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
	/** Бинды модулей: срабатывают только в игре (не в чате, не в меню). */
	@Inject(method = "keyPress", at = @At("HEAD"))
	private void lumen$binds(long window, int action, KeyEvent event, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (action != GLFW.GLFW_PRESS || mc.screen != null || window != mc.getWindow().handle()) return;
		ModuleManager.onKey(event.key());
	}
}
