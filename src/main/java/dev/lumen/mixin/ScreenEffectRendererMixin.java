package dev.lumen.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.view.LowFireModule;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
	@Inject(method = "renderFire", at = @At("HEAD"), cancellable = true)
	private static void lumen$lowFireStart(PoseStack poseStack, MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
		LowFireModule m = ModuleManager.get(LowFireModule.class);
		if (!m.isEnabled()) return;
		if (m.hide.isOn()) {
			ci.cancel();
			return;
		}
		// свой уровень стека, чтобы сдвиг не протёк в то, что рисуется после огня
		poseStack.pushPose();
		poseStack.translate(0, -m.offset.getFloat(), 0);
	}

	@Inject(method = "renderFire", at = @At("RETURN"))
	private static void lumen$lowFireEnd(PoseStack poseStack, MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
		LowFireModule m = ModuleManager.get(LowFireModule.class);
		if (m.isEnabled() && !m.hide.isOn()) poseStack.popPose();
	}
}
