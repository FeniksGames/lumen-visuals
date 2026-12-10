package dev.lumen.mixin;

import dev.lumen.LumenClient;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	/** Игрок ударил сущность — для эффектов удара и маркера цели. */
	@Inject(method = "attack", at = @At("HEAD"))
	private void lumen$attack(Player player, Entity target, CallbackInfo ci) {
		LumenClient.onAttack(target);
	}
}
