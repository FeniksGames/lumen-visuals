package dev.lumen.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.lumen.LumenClient;
import dev.lumen.render.Projection;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.state.LevelRenderState;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	/** Матрицы кадра — для меток на HUD (мир → экран). */
	@Inject(method = "renderLevel", at = @At("HEAD"))
	private void lumen$captureMatrices(GraphicsResourceAllocator allocator, DeltaTracker delta, boolean outline, Camera camera,
									   Matrix4f view, Matrix4f projection, Matrix4f cullProjection, GpuBufferSlice fog,
									   Vector4f fogColor, boolean sky, CallbackInfo ci) {
		Projection.capture(view, projection, camera.position());
	}

	/** Ванильная обводка блока не нужна, когда свою рисует BlockOutline. */
	@Inject(method = "renderBlockOutline", at = @At("HEAD"), cancellable = true)
	private void lumen$blockOutline(MultiBufferSource.BufferSource buffers, PoseStack poses, boolean translucent,
									LevelRenderState state, CallbackInfo ci) {
		if (LumenClient.hideVanillaBlockOutline()) ci.cancel();
	}
}
