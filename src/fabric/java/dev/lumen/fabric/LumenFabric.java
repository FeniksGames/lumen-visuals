package dev.lumen.fabric;

import dev.lumen.LumenClient;
import dev.lumen.platform.Platform;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;

/** Точка входа для Fabric и Quilt (Quilt грузит Fabric-моды и даёт тот же FabricLoader API). */
public final class LumenFabric implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		FabricLoader fl = FabricLoader.getInstance();
		String loader = fl.isModLoaded("quilt_loader") ? "Quilt" : "Fabric";
		String version = fl.getModContainer("lumen").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
		Platform.init(loader, fl.getConfigDir(), version);
		LumenClient.init(KeyMapping.Category::register);

		for (KeyMapping key : LumenClient.keyMappings()) KeyBindingHelper.registerKeyBinding(key);
		LumenClient.externalChatHook = true;
		ClientReceiveMessageEvents.ALLOW_GAME.register(LumenClient::onSystemMessage);
		WorldRenderEvents.AFTER_ENTITIES.register(ctx -> LumenClient.renderWorld(ctx.matrices(), ctx.consumers()));
	}
}
