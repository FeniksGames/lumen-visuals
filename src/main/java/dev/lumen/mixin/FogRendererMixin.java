package dev.lumen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.world.FogModule;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.ByteBuffer;

@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	/** Цвет тумана (он же цвет неба у горизонта). */
	@Inject(method = "computeFogColor", at = @At("RETURN"), cancellable = true)
	private void lumen$fogColor(Camera camera, float partialTick, ClientLevel level, int renderDistance, float darken,
								CallbackInfoReturnable<Vector4f> cir) {
		FogModule m = ModuleManager.get(FogModule.class);
		if (!m.isEnabled() || camera.getFluidInCamera() != FogType.NONE) return;
		cir.setReturnValue(m.tint(cir.getReturnValue()));
	}

	/** Дальность: подменяем «погодный» туман перед записью в буфер шейдера. */
	@WrapOperation(method = "setupFog", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"))
	private void lumen$fogDistance(FogRenderer self, ByteBuffer buffer, int offset, Vector4f color,
								   float envStart, float envEnd, float rdStart, float rdEnd, float skyEnd, float cloudEnd,
								   Operation<Void> original, Camera camera, int renderDistance, DeltaTracker delta,
								   float darken, ClientLevel level) {
		FogModule m = ModuleManager.get(FogModule.class);
		if (m.isEnabled() && camera.getFluidInCamera() == FogType.NONE) {
			envStart = m.fogStart();
			envEnd = m.fogEnd();
			skyEnd = Math.min(skyEnd, m.fogEnd());
			cloudEnd = Math.min(cloudEnd, m.fogEnd());
		}
		original.call(self, buffer, offset, color, envStart, envEnd, rdStart, rdEnd, skyEnd, cloudEnd);
	}
}
