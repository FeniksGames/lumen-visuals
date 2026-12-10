package dev.lumen.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.view.NoHurtCamModule;
import dev.lumen.module.view.ZoomModule;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
	private void lumen$noHurtCam(PoseStack poseStack, float partialTick, CallbackInfo ci) {
		if (ModuleManager.get(NoHurtCamModule.class).isEnabled()) ci.cancel();
	}

	/** Zoom: уменьшаем FOV мира (руку — нет: у неё useFovSetting = false). */
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void lumen$zoom(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
		if (!useFovSetting) return;
		float k = ModuleManager.get(ZoomModule.class).fovMultiplier();
		if (k != 1f) cir.setReturnValue(cir.getReturnValue() * k);
	}
}
