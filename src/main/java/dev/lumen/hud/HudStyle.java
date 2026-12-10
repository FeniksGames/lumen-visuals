package dev.lumen.hud;

import dev.lumen.render.ui.Ui;
import dev.lumen.util.ColorUtil;
import dev.lumen.util.Theme;
import net.minecraft.client.gui.GuiGraphics;

/** Общий вид HUD: полупрозрачные карточки с мягкой тенью — одинаковые у всех элементов. */
public final class HudStyle {
	public static final float RADIUS = 6;
	/** Основной кегль текста HUD. */
	public static final float TEXT = 7f;
	public static final float SMALL = 6f;

	private HudStyle() {
	}

	public static void card(GuiGraphics g, float x, float y, float w, float h) {
		card(g, x, y, w, h, 1f);
	}

	/** alpha — для появления/исчезновения. */
	public static void card(GuiGraphics g, float x, float y, float w, float h, float alpha) {
		if (alpha <= 0.01f) return;
		Ui.shadow(g, x, y + 1, w, h, RADIUS, 6, ColorUtil.fade(0x50000000, alpha));
		Ui.rect(g, x, y, w, h, RADIUS, ColorUtil.fade(Theme.HUD_BG, alpha));
		Ui.outline(g, x, y, w, h, RADIUS, 1, ColorUtil.fade(Theme.HUD_BORDER, alpha));
	}

	/** Карточка с тонкой полоской темы сверху. */
	public static void accentCard(GuiGraphics g, float x, float y, float w, float h, float alpha) {
		card(g, x, y, w, h, alpha);
		if (alpha <= 0.01f) return;
		Ui.gradientH(g, x + RADIUS, y, w - RADIUS * 2, 1.25f, 0.6f,
				ColorUtil.fade(Theme.gradient(0), alpha), ColorUtil.fade(Theme.gradient(0.5), alpha));
	}
}
