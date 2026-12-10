package dev.lumen.mixin;

import dev.lumen.module.ModuleManager;
import dev.lumen.module.view.ZoomModule;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Shadow
	private double accumulatedDX;
	@Shadow
	private double accumulatedDY;

	/** Зум: мышь медленнее во столько же раз, во сколько приблизили. */
	@Inject(method = "turnPlayer", at = @At("HEAD"))
	private void lumen$zoomSensitivity(double movementTime, CallbackInfo ci) {
		double k = ModuleManager.get(ZoomModule.class).mouseScale();
		if (k != 1.0) {
			accumulatedDX *= k;
			accumulatedDY *= k;
		}
	}

	/** Зум: колесо меняет силу приближения вместо слота. */
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void lumen$zoomWheel(long window, double xOffset, double yOffset, CallbackInfo ci) {
		if (ModuleManager.get(ZoomModule.class).onScroll(yOffset)) ci.cancel();
	}
}
