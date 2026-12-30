package com.whysky17.nowplaying.logic;

/** A single interrupted track. Several dimension changes can belong to one proxy switch. */
public final class TransferResume {
	public record Track(String id, long position, boolean paused) {}
	private Track saved;
	private long deadline;
	private boolean joined;

	public void leave(String id, long position, boolean paused, long now) {
		if (saved == null && id != null) {
			saved = new Track(id, Math.max(0, position), paused);
			deadline = now + 60_000_000_000L;
		}
		joined = false;
	}

	public void join() {
		joined = saved != null;
	}

	public boolean pending() {
		return saved != null;
	}

	public void cancel() {
		saved = null;
		joined = false;
	}

	public Track poll(long now, boolean cancelled, boolean ready) {
		if (cancelled || now - deadline >= 0) cancel();
		if (!joined || !ready) return null;
		Track result = saved;
		cancel();
		return result;
	}
}
