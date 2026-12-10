package dev.lumen.module.view;

import dev.lumen.module.Category;
import dev.lumen.module.Module;

/** Без тряски камеры при получении урона. Реализация — GameRendererMixin. */
public class NoHurtCamModule extends Module {
	public NoHurtCamModule() {
		super("NoHurtCam", "Камера не трясётся при уроне", Category.VIEW);
		about("Убирает тряску камеры при получении урона — легче целиться в бою.");
	}
}
