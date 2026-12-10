package dev.lumen.gui;

import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Текстовое поле в меню. Объект создаётся каждый кадр заново, а фокус
 * узнаёт «своё» поле по паре (владелец, имя поля) — см. {@link #same}.
 */
final class TextInput {
	/** Цифры и минус — для координат. */
	static final IntPredicate NUMBER = c -> c >= '0' && c <= '9' || c == '-';
	static final IntPredicate ANY = c -> c >= ' ' && c != 127;

	final Object owner;
	final String field;
	private final Supplier<String> getter;
	private final Consumer<String> setter;
	final int max;
	private final IntPredicate allow;

	int cursor;
	/** Сдвиг текста влево, когда он шире поля (в единицах шрифта). */
	float scroll;
	/** Время последней правки — каретка не мигает, пока печатаешь. */
	long lastEdit = System.currentTimeMillis();
	/** Своя обработка вставки (например, «x y z» сразу в три поля); true — вставка съедена. */
	private Predicate<String> pasteHook;
	/** Пробел переводит на следующее поле (координаты: «100 64 200» печатается подряд). */
	boolean spaceAdvances;

	TextInput(Object owner, String field, Supplier<String> getter, Consumer<String> setter, int max, IntPredicate allow) {
		this.owner = owner;
		this.field = field;
		this.getter = getter;
		this.setter = setter;
		this.max = max;
		this.allow = allow;
	}

	TextInput onPaste(Predicate<String> hook) {
		this.pasteHook = hook;
		return this;
	}

	TextInput spaceAdvances() {
		this.spaceAdvances = true;
		return this;
	}

	void paste(String s) {
		if (pasteHook != null && pasteHook.test(s)) {
			cursor = text().length();
			lastEdit = System.currentTimeMillis();
			return;
		}
		insert(s);
	}

	boolean same(TextInput o) {
		return o != null && o.owner == owner && o.field.equals(field);
	}

	String text() {
		String s = getter.get();
		return s == null ? "" : s;
	}

	private void set(String s, int newCursor) {
		setter.accept(s);
		cursor = Math.max(0, Math.min(s.length(), newCursor));
		lastEdit = System.currentTimeMillis();
	}

	void clampCursor() {
		cursor = Math.max(0, Math.min(text().length(), cursor));
	}

	void insert(String in) {
		clampCursor();
		String s = text();
		StringBuilder add = new StringBuilder();
		for (int i = 0; i < in.length(); ) {
			int cp = in.codePointAt(i);
			if (allow.test(cp)) add.appendCodePoint(cp);
			i += Character.charCount(cp);
		}
		int room = max - s.length();
		if (room <= 0 || add.isEmpty()) return;
		String a = add.length() > room ? add.substring(0, room) : add.toString();
		set(s.substring(0, cursor) + a + s.substring(cursor), cursor + a.length());
	}

	void backspace(boolean word) {
		clampCursor();
		if (cursor == 0) return;
		String s = text();
		int from = word ? wordStart(s, cursor) : cursor - 1;
		set(s.substring(0, from) + s.substring(cursor), from);
	}

	void delete(boolean word) {
		clampCursor();
		String s = text();
		if (cursor >= s.length()) return;
		int to = word ? wordEnd(s, cursor) : cursor + 1;
		set(s.substring(0, cursor) + s.substring(to), cursor);
	}

	void move(int delta, boolean word) {
		clampCursor();
		String s = text();
		if (word) cursor = delta < 0 ? wordStart(s, cursor) : wordEnd(s, cursor);
		else cursor = Math.max(0, Math.min(s.length(), cursor + delta));
		lastEdit = System.currentTimeMillis();
	}

	void home() {
		cursor = 0;
		lastEdit = System.currentTimeMillis();
	}

	void end() {
		cursor = text().length();
		lastEdit = System.currentTimeMillis();
	}

	void clear() {
		set("", 0);
	}

	private static int wordStart(String s, int from) {
		int i = from;
		while (i > 0 && s.charAt(i - 1) == ' ') i--;
		while (i > 0 && s.charAt(i - 1) != ' ') i--;
		return i;
	}

	private static int wordEnd(String s, int from) {
		int i = from;
		while (i < s.length() && s.charAt(i) == ' ') i++;
		while (i < s.length() && s.charAt(i) != ' ') i++;
		return i;
	}
}
