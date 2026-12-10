package dev.lumen.mixin;

import dev.lumen.module.ModuleManager;
import dev.lumen.module.world.AmbienceModule;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Только для ClientLevel: серверный мир (в одиночке) не трогаем.
 * Реальное время продолжает тикать в ClientLevelData — после выключения
 * модуля сразу вернётся настоящее время.
 */
@Mixin(Level.class)
public abstract class LevelMixin {
	@Inject(method = "getDayTime", at = @At("HEAD"), cancellable = true)
	private void lumen$time(CallbackInfoReturnable<Long> cir) {
		if (!((Object) this instanceof ClientLevel)) return;
		AmbienceModule m = ModuleManager.get(AmbienceModule.class);
		if (m.overridesTime()) cir.setReturnValue((long) m.time.getInt());
	}

	@Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
	private void lumen$rain(float partialTick, CallbackInfoReturnable<Float> cir) {
		if (!((Object) this instanceof ClientLevel)) return;
		if (ModuleManager.get(AmbienceModule.class).removesRain()) cir.setReturnValue(0f);
	}
}
