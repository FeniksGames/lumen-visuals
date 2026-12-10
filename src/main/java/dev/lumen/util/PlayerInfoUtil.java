package dev.lumen.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

public final class PlayerInfoUtil {
	private PlayerInfoUtil() {
	}

	/** Пинг до сервера из таб-листа; в одиночке — 0. */
	public static int ping() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.getConnection() == null) return 0;
		PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
		return info == null ? 0 : info.getLatency();
	}
}
