package com.whysky17.nowplaying.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.whysky17.nowplaying.gui.PanelInput;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;

/** Consume panel clicks to avoid dropping a carried stack. PanelInput handles the controls. */
@Mixin({AbstractContainerScreen.class, AbstractRecipeBookScreen.class, CreativeModeInventoryScreen.class, InventoryScreen.class})
public abstract class ScreenInputMixin {
	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
	private void nowplaying$click(MouseButtonEvent e, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		if (PanelInput.click((Screen) (Object) this, e)) cir.setReturnValue(true);
	}

	@Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true, require = 0)
	private void nowplaying$drag(MouseButtonEvent e, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
		if (PanelInput.drag((Screen) (Object) this, e)) cir.setReturnValue(true);
	}

	@Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true, require = 0)
	private void nowplaying$release(MouseButtonEvent e, CallbackInfoReturnable<Boolean> cir) {
		if (PanelInput.release((Screen) (Object) this, e)) cir.setReturnValue(true);
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true, require = 0)
	private void nowplaying$scroll(double mx, double my, double sx, double sy, CallbackInfoReturnable<Boolean> cir) {
		if (PanelInput.scroll((Screen) (Object) this, mx, my, sy)) cir.setReturnValue(true);
	}
}
