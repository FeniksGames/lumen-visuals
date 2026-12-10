package dev.lumen.mixin;

import dev.lumen.module.ModuleManager;
import dev.lumen.module.view.ViewModelModule;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	/**
	 * Длительность анимации замаха — только для своего игрока на клиенте.
	 * На урон и кулдаун атаки это не влияет: они считаются отдельно.
	 */
	@Inject(method = "getCurrentSwingDuration", at = @At("RETURN"), cancellable = true)
	private void lumen$swingSpeed(CallbackInfoReturnable<Integer> cir) {
		if (!((Object) this instanceof LocalPlayer)) return;
		ViewModelModule m = ModuleManager.get(ViewModelModule.class);
		if (!m.isEnabled()) return;
		int base = cir.getReturnValue();
		cir.setReturnValue(Math.max(1, Math.round(base / m.swingSpeed.getFloat())));
	}
}
