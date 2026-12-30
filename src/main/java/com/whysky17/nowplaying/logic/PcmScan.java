package com.whysky17.nowplaying.logic;

/**
 * Finds where a track's sound really starts. Pure: works on 16-bit PCM frames, so the check can run it on synthetic data
 * and on real decoded music files. Some of Minecraft's tracks open with a minute of near-silence (Warmth, for one).
 */
public final class PcmScan {
	private PcmScan() {}

	/**
	 * Peak below this (of 32768) counts as silence: about -60 dBFS, inaudible at any game volume. Deliberately strict: a
	 * rule loose enough to call Warmth's quiet first minute (-35 to -48 dB RMS) "nothing" also cuts Sweden's piano
	 * opening (-55 dB RMS) and dozens of other soft C418 openings, measured on every music file.
	 */
	public static final int SILENCE_PEAK = 33;
	/** A silent stretch shorter than this is kept: the music's own breath, not an empty intro. */
	public static final double MIN_SKIP_SECONDS = 2.0;

	/**
	 * The index (in frames) of the first frame in {@code pcm[0..frames)} whose loudest channel reaches
	 * {@link #SILENCE_PEAK}, or -1 if every frame is silent. Little-endian signed 16-bit, {@code channels} interleaved.
	 */
	public static int firstLoudFrame(byte[] pcm, int frames, int channels, boolean bigEndian) {
		int stride = channels * 2;
		for (int f = 0; f < frames; f++) {
			int base = f * stride;
			for (int c = 0; c < channels; c++) {
				int i = base + c * 2;
				int lo = bigEndian ? pcm[i + 1] : pcm[i], hi = bigEndian ? pcm[i] : pcm[i + 1];
				int s = (short) ((hi << 8) | (lo & 0xFF));
				if (s >= SILENCE_PEAK || s <= -SILENCE_PEAK) return f;
			}
		}
		return -1;
	}

	/** Frames of silence worth skipping: the silent lead-in if it is long enough, else 0 (play from the start). */
	public static long skippable(long silentFrames, float sampleRate) {
		return silentFrames >= MIN_SKIP_SECONDS * sampleRate ? silentFrames : 0;
	}

	/** Frames for a time, rounded down. */
	public static long frames(long ms, float sampleRate) {
		return (long) Math.floor(ms / 1000.0 * sampleRate);
	}
}
