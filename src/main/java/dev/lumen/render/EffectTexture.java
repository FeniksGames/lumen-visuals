package dev.lumen.render;

import net.minecraft.resources.Identifier;

/** Белые текстуры эффектов, красятся цветом вершин. */
public enum EffectTexture {
	GLOW("glow"),
	RING("ring"),
	STAR("star"),
	HEART("heart");

	private final Identifier id;

	EffectTexture(String name) {
		this.id = Identifier.fromNamespaceAndPath("lumen", "textures/effect/" + name + ".png");
	}

	public Identifier id() {
		return id;
	}
}
