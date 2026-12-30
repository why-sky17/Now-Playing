package com.whysky17.nowplaying.gui;

/**
 * A scroll position that glides: the wheel or a scrollbar moves the target, and the shown value eases towards it
 * (exponential ease-out, frame-rate independent), fast at first and slowing into place. Drawn with its fraction, so
 * the list moves by fractions of a GUI unit instead of 3-pixel steps.
 */
final class Smooth {
	private double target, value;
	private long last;

	/** Higher is snappier: at 14 a move is 90% done in about 165 ms. */
	private static final double SPEED = 14;

	double value() {
		return value;
	}

	double target() {
		return target;
	}

	void by(double d) {
		target += d;
	}

	void to(double t) {
		target = t;
	}

	/** Jumps with no glide (a new filter, a new playlist). */
	void reset() {
		target = value = 0;
	}

	/** Advances the glide to now and keeps both ends in [0, max]. Call once a frame. */
	double tick(double max) {
		long now = System.nanoTime();
		double dt = last == 0 ? 0 : Math.min(0.1, (now - last) / 1e9);
		last = now;
		max = Math.max(0, max);
		target = Math.max(0, Math.min(max, target));
		value += (target - value) * (1 - Math.exp(-dt * SPEED));
		if (Math.abs(target - value) < 0.02) value = target;
		value = Math.max(0, Math.min(max, value));
		return value;
	}
}
