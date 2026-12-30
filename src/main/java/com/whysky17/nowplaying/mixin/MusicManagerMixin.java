package com.whysky17.nowplaying.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.whysky17.nowplaying.music.McMusic;

import net.minecraft.client.sounds.MusicManager;
import net.minecraft.sounds.Music;

/**
 * Every new track goes through startPlaying (vanilla's own countdown, and our skip). While a playlist is on, or a track
 * was picked by hand, play that one instead of vanilla's random pick.
 */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {
	@Inject(method = "startPlaying", at = @At("HEAD"), cancellable = true)
	private void nowplaying$pick(Music music, CallbackInfo ci) {
		if (McMusic.startInstead((MusicManager) (Object) this, music)) ci.cancel();
	}
}
