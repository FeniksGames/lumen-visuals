package dev.lumen.test;

import dev.lumen.render.ui.Icons;
import dev.lumen.render.ui.SdfFont;
import dev.lumen.render.ui.Ui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Стенд примитивов UI: скругления, тени, обводки, градиенты, SDF-текст, иконки, scissor, порядок слоёв. */
public class UiPreviewScreen extends Screen {
	public UiPreviewScreen() {
		super(Component.literal("UI preview"));
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		super.render(g, mouseX, mouseY, partial);
		Ui.rect(g, 0, 0, width, height, 0, 0xFF1B1D26);

		// тень + карточка + обводка
		Ui.shadow(g, 20, 24, 160, 90, 10, 14, 0xC0000000);
		Ui.rect(g, 20, 20, 160, 90, 10, 0xFF0E0F14);
		Ui.outline(g, 20, 20, 160, 90, 10, 1, 0x30FFFFFF);
		Ui.text(g, SdfFont.BOLD, "Карточка модуля", 32, 30, 10, 0xFFFFFFFF);
		Ui.text(g, SdfFont.MEDIUM, "Описание мелким текстом, 6.5px", 32, 44, 6.5f, 0xFF8A8D99);
		// переключатель
		Ui.gradientH(g, 140, 30, 26, 13, 6.5f, 0xFF7C5CFF, 0xFF22D3EE);
		Ui.circle(g, 159.5f, 36.5f, 5, 0xFFFFFFFF);
		// слайдер
		Ui.rect(g, 32, 70, 136, 3, 1.5f, 0xFF262833);
		Ui.gradientH(g, 32, 70, 90, 3, 1.5f, 0xFF7C5CFF, 0xFF22D3EE);
		Ui.shadow(g, 118, 67.5f, 8, 8, 4, 3, 0x80000000);
		Ui.circle(g, 122, 71.5f, 4, 0xFFFFFFFF);
		Ui.text(g, SdfFont.MEDIUM, "Яркость", 32, 58, 7, 0xFFB8BBC6);
		Ui.textRight(g, SdfFont.MEDIUM, "0.85", 168, 58, 7, 0xFF22D3EE);
		// разные углы
		Ui.rect(g, 32, 84, 40, 18, 8, 0, 8, 0, 0xFF3A3D4C);
		Ui.gradientV(g, 80, 84, 40, 18, 4, 0xFFFF5F6D, 0xFFFFC371);
		Ui.outlineGradientH(g, 128, 84, 40, 18, 9, 1.5f, 0xFF7C5CFF, 0xFF22D3EE);

		// размеры текста
		float y = 125;
		for (float s : new float[]{6, 7, 8, 9, 11, 14, 20}) {
			Ui.text(g, SdfFont.MEDIUM, "Lumen Visuals — Привет, мир! " + s + "px", 20, y, s, 0xFFF0F0F5);
			y += s + 4;
		}
		Ui.text(g, SdfFont.BOLD, "Градиентный жирный заголовок", 20, y + 2, 14,
				Ui.Paint.gradient(0xFF7C5CFF, 0xFF22D3EE));
		Ui.textShadow(g, SdfFont.BOLD, "Текст с тенью для HUD", 20, y + 22, 10, Ui.Paint.solid(0xFFFFFFFF));

		// иконки
		int[] icons = {Icons.CROSSHAIRS, Icons.GLOBE, Icons.DESKTOP, Icons.EYE, Icons.COG, Icons.SEARCH,
				Icons.CHEVRON_DOWN, Icons.CHECK, Icons.TIMES, Icons.KEYBOARD, Icons.ARROWS, Icons.BOLT, Icons.HEART};
		float ix = 210;
		for (int ic : icons) {
			Ui.icon(g, ic, ix, 30, 10, 0xFFE0E2EA);
			ix += 16;
		}
		// scissor: текст обрезается краем
		Ui.rect(g, 210, 50, 100, 30, 6, 0xFF2A2D3A);
		Ui.pushClip(g, 210, 50, 100, 30);
		Ui.text(g, SdfFont.BOLD, "Обрезанный длинный текст", 200, 58, 12, 0xFFFFFFFF);
		Ui.popClip(g);
		// порядок слоёв: плашка поверх текста, потом текст поверх плашки
		Ui.text(g, SdfFont.MEDIUM, "под плашкой", 212, 92, 8, 0xFFFF5555);
		Ui.rect(g, 210, 88, 100, 30, 6, 0xE0303446);
		Ui.text(g, SdfFont.MEDIUM, "над плашкой", 240, 104, 8, 0xFF55FF88);
		// масштабирование матрицей
		g.pose().pushMatrix();
		g.pose().translate(330, 40);
		g.pose().scale(2.5f, 2.5f);
		Ui.rect(g, 0, 0, 40, 16, 5, 0xFF7C5CFF);
		Ui.text(g, SdfFont.BOLD, "x2.5", 6, 4, 8, 0xFFFFFFFF);
		g.pose().popMatrix();
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
	}
}
