package dev.lumen.forge;

import dev.lumen.LumenClient;
import dev.lumen.platform.Platform;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

/**
 * Точка входа Forge (mods.toml: clientSideOnly — на сервере мод не грузится). Рендер мира — через
 * {@link dev.lumen.forge.mixin.LevelRendererForgeMixin}: своего события «после сущностей» у Forge 1.21.11 нет.
 */
@Mod("lumen")
public final class LumenForge {
	public LumenForge(FMLJavaModLoadingContext context) {
		Platform.init("Forge", FMLPaths.CONFIGDIR.get(), context.getContainer().getModInfo().getVersion().toString());
		LumenClient.init(KeyMapping.Category::register);

		RegisterKeyMappingsEvent.BUS.addListener(event -> {
			for (KeyMapping key : LumenClient.keyMappings()) event.register(key);
		});
	}
}
