package dev.lumen.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface MinecraftAccessor {
	/** Смена ника: поле final, поэтому @Mutable. */
	@Mutable
	@Accessor("user")
	void lumen$setUser(User user);
}
