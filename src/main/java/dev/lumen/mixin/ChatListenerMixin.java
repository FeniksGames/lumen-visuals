package dev.lumen.mixin;

import dev.lumen.LumenClient;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatListener.class)
public abstract class ChatListenerMixin {
	/** Системные сообщения сервера (ответ /event delay и т.п.); съеденные таймером в чат не попадают. */
	@Inject(method = "handleSystemMessage", at = @At("HEAD"), cancellable = true)
	private void lumen$systemMessage(Component message, boolean overlay, CallbackInfo ci) {
		if (LumenClient.externalChatHook) return; // Fabric/Quilt: через ALLOW_GAME
		if (!LumenClient.onSystemMessage(message, overlay)) ci.cancel();
	}
}
