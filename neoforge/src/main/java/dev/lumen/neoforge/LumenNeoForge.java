package dev.lumen.neoforge;

import dev.lumen.LumenClient;
import dev.lumen.platform.Platform;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Точка входа NeoForge: только клиент. Всё остальное — общие миксины ядра. */
@Mod(value = "lumen", dist = Dist.CLIENT)
public final class LumenNeoForge {
	public LumenNeoForge(IEventBus modBus, ModContainer container) {
		Platform.init("NeoForge", FMLPaths.CONFIGDIR.get(), container.getModInfo().getVersion().toString());
		LumenClient.init(KeyMapping.Category::new);

		modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
			event.registerCategory(LumenClient.keyCategory());
			for (KeyMapping key : LumenClient.keyMappings()) event.register(key);
		});
		NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.AfterEntities.class, event -> {
			MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
			LumenClient.renderWorld(event.getPoseStack(), buffers);
			buffers.endBatch(); // событие может прийти после сброса буфера ванилой — дорисовываем сами
		});
	}
}
