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
	// Do not let a temporary menu or an empty channel consume the next song.
	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void nowplaying$waitForLevel(CallbackInfo ci) {
		if (McMusic.transferring()) ci.cancel();
	}

	@Inject(method = "startPlaying", at = @At("HEAD"), cancellable = true)
	private void nowplaying$pick(Music music, CallbackInfo ci) {
		if (McMusic.transferring() || McMusic.startInstead((MusicManager) (Object) this, music)) ci.cancel();
	}
}
