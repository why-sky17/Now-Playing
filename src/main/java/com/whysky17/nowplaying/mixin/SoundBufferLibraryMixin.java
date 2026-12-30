package com.whysky17.nowplaying.mixin;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.whysky17.nowplaying.music.McAudio;

import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;

/** Our own songs, and music started part way in, get their stream from {@link McAudio}; everything else is untouched. */
@Mixin(SoundBufferLibrary.class)
public abstract class SoundBufferLibraryMixin {
	@Inject(method = "getStream", at = @At("HEAD"), cancellable = true)
	private void nowplaying$stream(Identifier path, boolean looping, CallbackInfoReturnable<CompletableFuture<AudioStream>> cir) {
		CompletableFuture<AudioStream> ours = McAudio.intercept((SoundBufferLibrary) (Object) this, path, looping);
		if (ours != null) cir.setReturnValue(ours);
	}
}
