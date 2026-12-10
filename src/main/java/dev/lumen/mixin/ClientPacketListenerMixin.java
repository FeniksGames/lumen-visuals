package dev.lumen.mixin;

import dev.lumen.LumenClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	/** Зашли в мир/на сервер. Пакет приходит в сетевом потоке и перекидывается в главный — ловим уже там. */
	@Inject(method = "handleLogin", at = @At("TAIL"))
	private void lumen$login(ClientboundLoginPacket packet, CallbackInfo ci) {
		LumenClient.onJoin();
	}
}
