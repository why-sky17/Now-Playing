package com.whysky17.nowplaying.logic;

/** Track times as players show them: 0:07, 3:35, 1:02:09. No game classes. */
public final class TimeFmt {
	private TimeFmt() {}

	/** Milliseconds to m:ss, or h:mm:ss from an hour on. Negative or unknown reads as 0:00. */
	public static String clock(long ms) {
		if (ms < 0) ms = 0;
		long s = ms / 1000;
		long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
		if (h > 0) return h + ":" + two(m) + ":" + two(sec);
		return m + ":" + two(sec);
	}

	/** Game ticks until something, rounded up to whole seconds: "~2:13", "~0:05". */
	public static String ticksApprox(int ticks) {
		if (ticks < 0) ticks = 0;
		long ms = ((ticks + 19L) / 20L) * 1000L;
		return "~" + clock(ms);
	}

	/** 0..1 of the way through; 0 when the length is unknown. */
	public static float fraction(long posMs, long durMs) {
		if (durMs <= 0) return 0f;
		return (float) Math.max(0.0, Math.min(1.0, (double) posMs / durMs));
	}

	private static String two(long v) {
		return v < 10 ? "0" + v : Long.toString(v);
	}
}
