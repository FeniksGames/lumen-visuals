package dev.lumen.mixin;

import dev.lumen.LumenClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * HUD без API загрузчика: врезаемся в сами ванильные методы слоёв. NeoForge/Forge зовут их через свои
 * менеджеры слоёв, Fabric — через HudElementRegistry, но тело метода везде одно и то же.
 */
@Mixin(Gui.class)
public abstract class GuiMixin {
	@Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
	private void lumen$crosshair(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
		if (LumenClient.renderCrosshair(g)) ci.cancel();
	}

	@Inject(method = "renderEffects", at = @At("HEAD"), cancellable = true)
	private void lumen$effects(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
		if (LumenClient.hideVanillaEffects()) ci.cancel();
	}

	@Inject(method = "renderChat", at = @At("HEAD"))
	private void lumen$beforeChat(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
		LumenClient.renderBeforeChat(g);
	}

	@Inject(method = "renderChat", at = @At("TAIL"))
	private void lumen$afterChat(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
		LumenClient.renderAfterChat(g, delta);
	}
}
