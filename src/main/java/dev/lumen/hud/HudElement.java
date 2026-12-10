package dev.lumen.hud;

import dev.lumen.module.Module;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Элемент HUD, который можно таскать мышкой при открытом ClickGUI.
 * Позиция хранится в GUI-пикселях от левого верхнего угла.
 * Размер элемент сообщает сам через {@link #setSize} во время отрисовки.
 */
public abstract class HudElement {
	/** Позиция по умолчанию считается от размера экрана при первой отрисовке. */
	@FunctionalInterface
	public interface DefaultPosition {
		float[] compute(int screenW, int screenH);
	}

	private final String id;
	private final Module owner;
	private final DefaultPosition defaultPosition;
	/** NaN — позиция ещё не задана (ни конфигом, ни мышкой). */
	private float x = Float.NaN;
	private float y = Float.NaN;
	private int width = 20;
	private int height = 10;

	protected HudElement(String id, Module owner, DefaultPosition defaultPosition) {
		this.id = id;
		this.owner = owner;
		this.defaultPosition = defaultPosition;
	}

	public boolean hasPosition() {
		return !Float.isNaN(x) && !Float.isNaN(y);
	}

	/** Рисует содержимое в точке (0,0) — сдвиг уже применён. editor=true — открыт ClickGUI. */
	public abstract void render(GuiGraphics g, DeltaTracker delta, boolean editor);

	public boolean isActive() {
		return owner.isEnabled();
	}

	/** Рисовать ли превью в редакторе, даже если показывать нечего (нет цели и т.п.). */
	public boolean hasContent() {
		return true;
	}

	public String getId() {
		return id;
	}

	public Module getOwner() {
		return owner;
	}

	public float getX() {
		return x;
	}

	public float getY() {
		return y;
	}

	/** Позицию задал пользователь (перетащил в редакторе или она из конфига). */
	public void setPosition(float x, float y) {
		this.x = x;
		this.y = y;
		custom = true;
	}

	/** Вернуть на место по умолчанию. */
	public void resetPosition() {
		custom = false;
	}

	/** false — элемент ни разу не двигали: он всегда стоит там, где велит позиция по умолчанию. */
	public boolean isCustom() {
		return custom;
	}

	private boolean custom;

	public int getWidth() {
		return width;
	}

	public int getHeight() {
		return height;
	}

	protected void setSize(int width, int height) {
		// элемент, прижатый к правому/нижнему краю, при смене размера держит этот край,
		// иначе список модулей и т.п. «прыгает». Первый замер размера не двигаем —
		// до него размер был заглушкой.
		if (sized && lastScreenW > 0 && x + this.width >= lastScreenW - 1) x += this.width - width;
		if (sized && lastScreenH > 0 && y + this.height >= lastScreenH - 1) y += this.height - height;
		this.width = width;
		this.height = height;
		sized = true;
	}

	private boolean sized;

	private int lastScreenW;
	private int lastScreenH;

	public int getRefWidth() {
		return lastScreenW;
	}

	public int getRefHeight() {
		return lastScreenH;
	}

	/** Размер экрана, для которого записана позиция (из конфига). */
	public void setReference(int screenW, int screenH) {
		lastScreenW = screenW;
		lastScreenH = screenH;
	}

	/**
	 * Подгоняет позицию под текущий экран. Если экран сменился (окно, масштаб GUI),
	 * передвинутый пользователем элемент держится за ближайшую опору: левый край, правый край или центр
	 * (броня у хотбара держится за центр, список модулей — за правый край).
	 * Иначе всё, что было справа/снизу, съезжает в кучу.
	 */
	public void clampTo(int screenW, int screenH) {
		if (!custom) {
			// нетронутый элемент считаем от экрана каждый раз: броня остаётся у хотбара
			// при любом окне и масштабе GUI
			float[] p = defaultPosition.compute(screenW, screenH);
			x = p[0];
			y = p[1];
		} else if (lastScreenW > 0 && lastScreenH > 0 && (lastScreenW != screenW || lastScreenH != screenH)) {
			x += anchorShift(x, width, lastScreenW, screenW);
			y += anchorShift(y, height, lastScreenH, screenH);
		}
		lastScreenW = screenW;
		lastScreenH = screenH;
		x = Math.max(0, Math.min(screenW - width, x));
		y = Math.max(0, Math.min(screenH - height, y));
	}

	private static float anchorShift(float pos, int size, int oldScreen, int newScreen) {
		float toStart = pos;
		float toEnd = oldScreen - (pos + size);
		float toCenter = Math.abs(pos + size / 2f - oldScreen / 2f);
		if (toStart <= toEnd && toStart <= toCenter) return 0;
		if (toEnd <= toCenter) return newScreen - oldScreen;
		return (newScreen - oldScreen) / 2f;
	}

	/** Элемент прижат к правому краю — тогда текст внутри выравниваем вправо. */
	public boolean isOnRightSide(int screenW) {
		return x + width / 2f > screenW / 2f;
	}
}
