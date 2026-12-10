package dev.lumen.util;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class Visibility {
	private Visibility() {
	}

	/**
	 * Сущность от нас скрыта (зелье невидимости и т.п.). Шлейф, круги, TargetHUD и маркер
	 * на ней выдавали бы, где она стоит. Невидимых союзников по команде ванилла показывает —
	 * их считаем видимыми.
	 */
	public static boolean hidden(Entity e) {
		Player me = Minecraft.getInstance().player;
		return me != null && e != me && e.isInvisibleTo(me);
	}
}
