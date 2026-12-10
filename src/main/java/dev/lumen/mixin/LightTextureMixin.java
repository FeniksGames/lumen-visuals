package dev.lumen.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.lumen.module.world.FullBrightModule;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * FullBright: для лайтмапы игрок «под ночным зрением» силы {@link FullBrightModule#level()}.
 * Шейдер лайтмапы при NightVisionFactor = 1 дотягивает любой свет до максимума. Оборачиваем сами
 * вызовы (а не порядковые номера переменных), чтобы не зависеть от патчей NeoForge/Forge.
 */
@Mixin(LightTexture.class)
public abstract class LightTextureMixin {
	@WrapOperation(method = "updateLightTexture",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z"))
	private boolean lumen$fullBrightNightVision(LocalPlayer player, Holder<MobEffect> effect, Operation<Boolean> original) {
		boolean has = original.call(player, effect);
		return has || (effect == MobEffects.NIGHT_VISION && FullBrightModule.level() > 0);
	}

	@WrapOperation(method = "updateLightTexture",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
	private float lumen$fullBrightScale(LivingEntity entity, float partialTick, Operation<Float> original) {
		float level = FullBrightModule.level();
		if (level <= 0) return original.call(entity, partialTick);
		// своё зелье ночного зрения не ослабляем; без эффекта ванильный метод звать нельзя (его там нет)
		float vanilla = entity.hasEffect(MobEffects.NIGHT_VISION) ? original.call(entity, partialTick) : 0f;
		return Math.max(vanilla, level);
	}
}
