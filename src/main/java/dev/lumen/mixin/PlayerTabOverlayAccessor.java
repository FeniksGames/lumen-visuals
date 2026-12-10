package dev.lumen.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PlayerTabOverlay.class)
public interface PlayerTabOverlayAccessor {
	/** Шапка таба: серверы пишут там имя режима/сервера (таймер ивентов узнаёт по нему Прайм HolyWorld). */
	@Accessor("header")
	Component lumen$header();

	@Accessor("footer")
	Component lumen$footer();
}
