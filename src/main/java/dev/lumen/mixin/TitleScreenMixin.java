package dev.lumen.mixin;

import dev.lumen.gui.AccountChip;
import dev.lumen.gui.LumenTitleScreen;
import dev.lumen.util.NickManager;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	protected TitleScreenMixin(Component title) {
		super(title);
	}

	/** Ванильное меню (своё Lumen выключено): карточка ника в левом верхнем углу → «Аккаунты». */
	@Inject(method = "init", at = @At("TAIL"))
	private void lumen$accountChip(CallbackInfo ci) {
		if ((Object) this instanceof LumenTitleScreen) return; // у своего меню init свой, но на всякий случай
		NickManager.applySaved();
		this.addRenderableWidget(new AccountChip(6, 6));
	}
}
