package com.whysky17.nowplaying.gui;

import com.whysky17.nowplaying.music.McMusic;

/**
 * Dragging the Minecraft track's seek line: the knob follows the mouse, and the track jumps there on release (each jump
 * restarts the stream, so it happens once, not on every move).
 */
final class SeekDrag {
	private SeekDrag() {}

	private static boolean active;
	private static int x, w;
	private static double frac;
	private static long dur;

	static void begin(int barX, int barW, long durationMs, double mx) {
		active = durationMs > 0 && barW > 0;
		x = barX;
		w = barW;
		dur = durationMs;
		move(mx);
	}

	static boolean active() {
		return active;
	}

	static void move(double mx) {
		if (active) frac = Math.max(0, Math.min(1, (mx - x) / w));
	}

	/** The fraction to draw: the dragged one while held. */
	static float shown(float actual) {
		return active ? (float) frac : actual;
	}

	static long shownMs(long actual) {
		return active ? Math.round(frac * dur) : actual;
	}

	static boolean release() {
		if (!active) return false;
		active = false;
		McMusic.seekTo(Math.round(frac * dur));
		return true;
	}
}
