package dev.lumen.setting;

/** То, на что можно повесить клавишу из меню: модуль или строка бинда команды. */
public interface Bindable {
	/** GLFW-код клавиши, -1 — без бинда. */
	int getKey();

	void setKey(int key);

	/** Подпись в подсказке «Нажми клавишу для …». */
	String getName();
}
