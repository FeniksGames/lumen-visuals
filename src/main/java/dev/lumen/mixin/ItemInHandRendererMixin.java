package dev.lumen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lumen.module.ModuleManager;
import dev.lumen.module.view.SwingAnimations;
import dev.lumen.module.view.ViewModelModule;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
	/** Сдвиг руки — сразу после pushPose, до всех ванильных трансформаций. */
	@Inject(method = "renderArmWithItem",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
	private void lumen$viewModelOffset(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand,
									   float swingProgress, ItemStack stack, float equipProgress, PoseStack pose,
									   SubmitNodeCollector collector, int light, CallbackInfo ci) {
		ViewModelModule m = ModuleManager.get(ViewModelModule.class);
		if (!m.isEnabled()) return;
		HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
		if (arm == HumanoidArm.RIGHT) {
			pose.translate(m.mainX.getFloat(), m.mainY.getFloat(), m.mainZ.getFloat());
		} else {
			pose.translate(m.offX.getFloat(), m.offY.getFloat(), m.offZ.getFloat());
		}
	}

	/** Размер и поворот предмета — прямо перед его отрисовкой. */
	@Inject(method = "renderArmWithItem",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
	private void lumen$viewModelScale(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand,
									  float swingProgress, ItemStack stack, float equipProgress, PoseStack pose,
									  SubmitNodeCollector collector, int light, CallbackInfo ci) {
		ViewModelModule m = ModuleManager.get(ViewModelModule.class);
		if (!m.isEnabled()) return;
		float s = m.scale.getFloat();
		pose.scale(s, s, s);
		// поворот вокруг точки хвата; у левой руки Y и Z зеркальны, чтобы руки были симметричны
		HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
		float mirror = arm == HumanoidArm.RIGHT ? 1f : -1f;
		float rx = m.rotX.getFloat(), ry = m.rotY.getFloat() * mirror, rz = m.rotZ.getFloat() * mirror;
		if (rx != 0) pose.mulPose(Axis.XP.rotationDegrees(rx));
		if (ry != 0) pose.mulPose(Axis.YP.rotationDegrees(ry));
		if (rz != 0) pose.mulPose(Axis.ZP.rotationDegrees(rz));
	}

	@Inject(method = "swingArm", at = @At("HEAD"), cancellable = true)
	private void lumen$swing(float progress, PoseStack pose, int side, HumanoidArm arm, CallbackInfo ci) {
		ViewModelModule m = ModuleManager.get(ViewModelModule.class);
		if (m.isEnabled() && SwingAnimations.apply(m.swing.get(), pose, progress, side)) ci.cancel();
	}

	/** После удара ванилла опускает предмет на весь кулдаун — со своими анимациями меч держим поднятым. */
	@WrapOperation(method = "tick",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getItemSwapScale(F)F"))
	private float lumen$noCooldownDip(LocalPlayer player, float partialTick, Operation<Float> original) {
		ViewModelModule m = ModuleManager.get(ViewModelModule.class);
		if (m.isEnabled() && m.noDip.isOn()) return 1f;
		return original.call(player, partialTick);
	}
}
