package com.whysky17.nowplaying.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;

/** The track MusicManager is playing, and its countdown (ticks) to the next one. */
@Mixin(MusicManager.class)
public interface MusicManagerAccessor {
	@Accessor("currentMusic")
	SoundInstance nowplaying$current();

	@Accessor("currentMusic")
	void nowplaying$setCurrent(SoundInstance music);

	@Accessor("nextSongDelay")
	int nowplaying$nextDelay();

	@Accessor("nextSongDelay")
	void nowplaying$setNextDelay(int ticks);
}
