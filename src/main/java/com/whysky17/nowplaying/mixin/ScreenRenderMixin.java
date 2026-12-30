package com.whysky17.nowplaying.mixin;

import com.whysky17.nowplaying.gui.Panel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class ScreenRenderMixin {
	// Leave deferred item and control tooltips above the cards.
	@Inject(method = "renderWithTooltipAndSubtitles", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphics;renderDeferredElements()V"))
	private void nowplaying$beforeTooltips(GuiGraphics g, int mx, int my, float delta, CallbackInfo ci) {
		Screen screen = (Screen) (Object) this;
		if (Panel.applies(screen)) Panel.render(screen, g, mx, my);
	}
}
