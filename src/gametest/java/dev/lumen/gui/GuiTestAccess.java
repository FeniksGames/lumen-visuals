package dev.lumen.gui;

import dev.lumen.module.Category;
import dev.lumen.module.Module;
import dev.lumen.setting.Bindable;

/** Доступ теста к состоянию меню (тот же пакет — package-private). */
public final class GuiTestAccess {
	private GuiTestAccess() {
	}

	public static void select(Category c) {
		ClickGuiScreen.selected = c;
		ClickGuiScreen.configsPage = false; // вкладка «Конфиги» запоминается между открытиями меню
	}

	public static void expand(Module m) {
		ClickGuiScreen.EXPANDED.add(m);
	}

	public static void collapse(Module m) {
		ClickGuiScreen.EXPANDED.remove(m);
	}

	/** Фокус на поле из последнего кадра (как клик по нему). */
	public static boolean focus(ClickGuiScreen s, Object owner, String field) {
		for (TextInput in : s.kit.fields) {
			if (in.owner == owner && in.field.equals(field)) {
				in.end();
				s.focus(in);
				return true;
			}
		}
		return false;
	}

	/** Точка окна меню → экранные GUI-координаты (окно полностью открыто). */
	public static float[] toScreen(ClickGuiScreen s, float wx, float wy) {
		return new float[]{s.originX + wx * s.scale, s.originY + wy * s.scale};
	}

	/** Заголовок подсказки под курсором (по зонам последнего кадра) или null. */
	public static String hoveredTip(ClickGuiScreen s) {
		GuiKit.Tip t = s.kit.hoveredTip();
		return t == null ? null : t.title();
	}

	public static void bind(ClickGuiScreen s, Bindable b) {
		s.startBinding(b);
	}

	/** Текст в поиске меню. */
	public static String search(ClickGuiScreen s) {
		return s.search;
	}

	// ------------------------------------------------------------------ главное меню и «Аккаунты»

	public static float[] titleButton(net.minecraft.client.gui.screens.Screen s, int i) {
		return ((LumenTitleScreen) s).buttonCenter(i);
	}

	public static float[] accountsDice(net.minecraft.client.gui.screens.Screen s) {
		return ((AccountsScreen) s).diceCenter();
	}

	public static float[] accountsSearch(net.minecraft.client.gui.screens.Screen s) {
		return ((AccountsScreen) s).searchCenter();
	}

	public static float[] accountsRow(net.minecraft.client.gui.screens.Screen s, int i) {
		return ((AccountsScreen) s).rowCenter(i);
	}

	public static float[] accountsTrash(net.minecraft.client.gui.screens.Screen s, int i) {
		return ((AccountsScreen) s).trashCenter(i);
	}

	public static java.util.List<String> accountsRows(net.minecraft.client.gui.screens.Screen s) {
		return ((AccountsScreen) s).rowNames();
	}

	public static String accountsNick(net.minecraft.client.gui.screens.Screen s) {
		return ((AccountsScreen) s).nickField();
	}

	public static String accountsSearchText(net.minecraft.client.gui.screens.Screen s) {
		return ((AccountsScreen) s).searchField();
	}

	public static float[] accountsReset(net.minecraft.client.gui.screens.Screen s) {
		return ((AccountsScreen) s).resetCenter();
	}
}
