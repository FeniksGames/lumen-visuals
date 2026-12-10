package dev.lumen.hud;

import dev.lumen.gui.ClickGuiScreen;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class HudManager {
	private static final List<HudElement> ELEMENTS = new ArrayList<>();

	private HudManager() {
	}

	public static void register(HudElement element) {
		ELEMENTS.add(element);
	}

	public static List<HudElement> all() {
		return Collections.unmodifiableList(ELEMENTS);
	}

	/**
	 * Все HUD-элементы. Зовётся сразу после ванильного чата (GuiMixin) — HUD поверх ванильных
	 * полосок, но под меню паузы; одинаково на всех загрузчиках.
	 */
	public static void renderAll(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options.hideGui) return;
		// В редакторе HUD элементы рисует сам экран — с рамками и перетаскиванием.
		// При открытом меню HUD рисуется как обычно и уходит под размытие.
		if (ClickGuiScreen.isHudEditing()) return;
		for (HudElement e : ELEMENTS) {
			if (!e.isActive()) continue;
			renderElement(g, delta, e, false);
		}
		Notifications.render(g);
	}

	public static void renderElement(GuiGraphics g, DeltaTracker delta, HudElement e, boolean editor) {
		e.clampTo(g.guiWidth(), g.guiHeight());
		g.pose().pushMatrix();
		g.pose().translate(Math.round(e.getX()), Math.round(e.getY()));
		e.render(g, delta, editor);
		g.pose().popMatrix();
	}
}
