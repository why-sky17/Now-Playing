package com.whysky17.nowplaying.mixin;

import com.whysky17.nowplaying.music.McMusic;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class LevelMusicMixin {
	// Reconfiguration clears the level first. A dimension swap can replace it directly.
	@Inject(method = "clearClientLevel", at = @At("HEAD"))
	private void nowplaying$reconfigure(CallbackInfo ci) {
		McMusic.beforeTransfer();
	}

	@Inject(method = "setLevel", at = @At("HEAD"))
	private void nowplaying$changeLevel(CallbackInfo ci) {
		McMusic.beforeTransfer();
	}

	@Inject(method = "setLevel", at = @At("RETURN"))
	private void nowplaying$joined(CallbackInfo ci) {
		McMusic.afterTransfer();
	}
}
