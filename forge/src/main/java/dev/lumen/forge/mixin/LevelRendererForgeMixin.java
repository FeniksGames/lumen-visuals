package dev.lumen.forge.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.lumen.LumenClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Рендер мира после сущностей — то же место, что WorldRenderEvents.AFTER_ENTITIES у Fabric:
 * сразу после {@code endOutlineBatch()} в лямбде основного прохода. PoseStack там свежий (единичный),
 * буфер — общий renderBuffers().bufferSource(), его ванила сбрасывает дальше сама.
 * require = 0: если Forge переименует лямбду, эффекты в мире пропадут, но игра не упадёт.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererForgeMixin {
	@Inject(method = "lambda$addMainPass$1", require = 0,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/OutlineBufferSource;endOutlineBatch()V", shift = At.Shift.AFTER))
	private void lumen$afterEntities(CallbackInfo ci) {
		LumenClient.renderWorld(new PoseStack(), Minecraft.getInstance().renderBuffers().bufferSource());
	}
}
