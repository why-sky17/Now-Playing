package com.whysky17.nowplaying.music;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

/**
 * Music exactly like {@code SimpleSoundInstance.forMusic}, except the file is chosen, not random. It keeps the
 * situational music's event id, so MusicManager's "should this be replaced" test sees the music it expects and leaves
 * the track alone. {@code SoundEngine.play} resolves first and reads {@code getSound()} after, so swapping the sound in
 * {@code resolve} is all it takes.
 */
public final class PlaylistSound extends SimpleSoundInstance {
	private final Sound track;
	/** Where in the file to start, in ms (a seek); 0 from the top. */
	public final long startMs;

	public PlaylistSound(Identifier eventId, Sound track) {
		this(eventId, track, 0);
	}

	public PlaylistSound(Identifier eventId, Sound track, long startMs) {
		super(eventId, SoundSource.MUSIC, 1f, 1f, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
		this.track = track;
		this.startMs = Math.max(0, startMs);
	}

	@Override
	public WeighedSoundEvents resolve(SoundManager manager) {
		WeighedSoundEvents ev = super.resolve(manager);
		if (ev != null) this.sound = track;
		return ev;
	}
}
