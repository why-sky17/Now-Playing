package com.whysky17.nowplaying.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.whysky17.nowplaying.music.McAudio;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

/**
 * Marks which sound {@code SoundEngine.play} is busy with, so {@link SoundBufferLibraryMixin} knows whose stream it is
 * opening. (Not a redirect of the getStream call here: Fabric's sound API already redirects it.)
 */
@Mixin(SoundEngine.class)
public abstract class SoundEngineStreamMixin {
	@Inject(method = "play", at = @At("HEAD"))
	private void nowplaying$enter(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		McAudio.enter(sound);
	}

	@Inject(method = "play", at = @At("RETURN"))
	private void nowplaying$exit(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		McAudio.exit();
	}
}
