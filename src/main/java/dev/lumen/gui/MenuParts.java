package dev.lumen.gui;

import com.mojang.authlib.GameProfile;
import dev.lumen.render.ui.Ui;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.NickManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.function.Supplier;

/** Общее для главного меню и экрана аккаунтов: головы игроков и масштаб «дизайна». */
final class MenuParts {
	/** Высота, под которую нарисованы экраны меню: меньше окно — уменьшаем, больше — увеличиваем. */
	static final float DESIGN_H = 360;

	private static User launcherUser;
	private static Supplier<PlayerSkin> launcherSkin;

	private MenuParts() {
	}

	static float scaleFor(int height) {
		return Math.max(0.7f, Math.min(1.6f, height / DESIGN_H));
	}

	/**
	 * Скин для головы в списке. Аккаунт лаунчера — его настоящий скин (как в игре);
	 * офлайн-ник — скин по умолчанию от офлайн-UUID: имена ников никуда не отправляем.
	 */
	static PlayerSkin skinOf(String name) {
		User orig = NickManager.original();
		if (name.equals(orig.getName())) {
			if (launcherSkin == null || launcherUser != orig) {
				launcherUser = orig;
				launcherSkin = Minecraft.getInstance().getSkinManager().createLookup(new GameProfile(orig.getProfileId(), orig.getName()), false);
			}
			return launcherSkin.get();
		}
		return DefaultPlayerSkin.get(NickManager.offlineId(name));
	}

	/** Голова игрока size×size в точке (x, y) с тонкой рамкой. */
	static void face(GuiGraphics g, String name, float x, float y, int size) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		PlayerFaceRenderer.draw(g, skinOf(name), 0, 0, size, ColorUtil.fade(0xFFFFFFFF, Ui.alpha()));
		g.pose().popMatrix();
		Ui.outline(g, x - 1, y - 1, size + 2, size + 2, 4, 1, 0x30FFFFFF);
	}

	/** «только что», «5 мин назад», «вчера», «3 дня назад»; 0 — «ещё не заходил». */
	static String ago(long when) {
		if (when <= 0) return "ещё не заходил";
		long sec = Math.max(0, (System.currentTimeMillis() - when) / 1000);
		if (sec < 60) return "заходил только что";
		long min = sec / 60;
		if (min < 60) return "заходил " + min + " мин назад";
		long h = min / 60;
		if (h < 24) return "заходил " + h + " ч назад";
		long d = h / 24;
		if (d == 1) return "заходил вчера";
		if (d < 30) return "заходил " + d + " " + ClickGuiScreen.plural((int) d, "день", "дня", "дней") + " назад";
		long mo = d / 30;
		if (mo < 12) return "заходил " + mo + " мес назад";
		return "заходил больше года назад";
	}
}
