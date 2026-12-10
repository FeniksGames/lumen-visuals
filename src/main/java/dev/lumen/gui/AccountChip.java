package dev.lumen.gui;

import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.NickManager;
import dev.lumen.util.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Карточка ника в ванильном главном меню (когда своё меню Lumen выключено):
 * голова, ник, клик — экран «Аккаунты».
 */
public final class AccountChip extends net.minecraft.client.gui.components.AbstractWidget {
	private static final int W = 140, H = 30;

	public AccountChip(int x, int y) {
		super(x, y, W, H, Component.literal("Accounts"));
	}

	@Override
	protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		float x = getX(), y = getY();
		boolean hover = isHovered();
		Ui.shadow(g, x, y + 2, W, H, 9, 10, 0x50000000);
		Ui.rect(g, x, y, W, H, 9, 0xEA0E0F15);
		Ui.outline(g, x, y, W, H, 9, 1, hover ? Theme.first(0x80) : Theme.BORDER);
		String nick = NickManager.current();
		MenuParts.face(g, nick, x + 7, y + 7, 16);
		Ui.textRaw(g, SdfFont.BOLD, SdfFont.BOLD.ellipsizeRaw(nick, 7, W - 46), x + 29, y + 6, 7, Theme.TEXT);
		Ui.text(g, SdfFont.MEDIUM, NickManager.isChanged() ? "офлайн-ник" : "аккаунт лаунчера", x + 29, y + 16.5f, 6, Theme.TEXT_DIM);
		Ui.icon(g, Icons.USERS, x + W - 12, y + H / 2f, 7, ColorUtil.lerp(Theme.TEXT_DIM, Theme.first(), hover ? 1 : 0));
	}

	@Override
	public void onClick(MouseButtonEvent event, boolean doubleClick) {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new AccountsScreen(mc.screen));
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput out) {
		out.add(NarratedElementType.TITLE, Component.literal(NickManager.current()));
	}
}
