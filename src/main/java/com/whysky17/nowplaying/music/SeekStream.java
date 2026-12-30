package com.whysky17.nowplaying.music;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import javax.sound.sampled.AudioFormat;

import com.whysky17.nowplaying.logic.PcmScan;

import net.minecraft.client.sounds.AudioStream;

/**
 * A decoded stream that starts later than its file: at a chosen time (seek), and/or past a silent intro. The skipping is
 * done up front, in {@link #open}, on a worker thread (decoding a minute of Vorbis takes a few hundred ms), so the sound
 * engine's thread is never held up; the engine then reads from where the music starts.
 */
public final class SeekStream implements AudioStream {
	/** The longest intro searched for sound before giving up and playing from the start (or the seek point). */
	static final int MAX_SCAN_SECONDS = 100;

	private final AudioStream in;
	private final ArrayDeque<ByteBuffer> pending;
	/** Milliseconds of the file skipped before the first frame played. */
	public final long skippedMs;

	private SeekStream(AudioStream in, ArrayDeque<ByteBuffer> pending, long skippedMs) {
		this.in = in;
		this.pending = pending;
		this.skippedMs = skippedMs;
	}

	/** Reads and drops {@code startMs} of audio, then (if {@code skipSilence}) a silent intro of at least 2 s. */
	public static SeekStream open(AudioStream in, long startMs, boolean skipSilence) throws IOException {
		AudioFormat f = in.getFormat();
		int channels = Math.max(1, f.getChannels()), frame = channels * 2;
		float rate = f.getSampleRate();
		boolean pcm16 = f.getSampleSizeInBits() == 16;
		long toDrop = PcmScan.frames(Math.max(0, startMs), rate);
		long dropped = 0;
		ArrayDeque<ByteBuffer> out = new ArrayDeque<>();
		// 1. the seek: whole chunks go, the chunk that straddles the point is cut
		while (dropped < toDrop) {
			byte[] b = chunk(in);
			if (b == null) return new SeekStream(in, out, (long) (dropped * 1000 / rate));
			int frames = b.length / frame;
			if (dropped + frames <= toDrop) {
				dropped += frames;
				continue;
			}
			int keep = (int) (toDrop - dropped);
			dropped = toDrop;
			add(out, b, keep * frame, b.length - keep * frame);
		}
		if (!skipSilence || !pcm16 || toDrop > 0) return new SeekStream(in, out, (long) (dropped * 1000 / rate));
		// 2. a silent intro: buffer until sound, then keep it only if the silence was short
		List<byte[]> held = new ArrayList<>();
		long silent = 0, limit = (long) (MAX_SCAN_SECONDS * rate);
		int loudChunk = -1, loudAt = 0;
		while (silent < limit) {
			byte[] b = chunk(in);
			if (b == null) break;
			held.add(b);
			int frames = b.length / frame;
			// the game fills its buffers in native order (BufferUtils), whatever the AudioFormat says
			int at = PcmScan.firstLoudFrame(b, frames, channels, java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.BIG_ENDIAN);
			if (at >= 0) {
				loudChunk = held.size() - 1;
				loudAt = at;
				silent += at;
				break;
			}
			silent += frames;
		}
		long skip = loudChunk < 0 ? 0 : PcmScan.skippable(silent, rate);
		if (skip == 0) {
			for (byte[] b : held) add(out, b, 0, b.length);
			return new SeekStream(in, out, 0);
		}
		// back off a few hundredths so a soft attack keeps its start
		long backOff = (long) (0.08 * rate);
		long start = Math.max(0, silent - backOff), seen = 0;
		for (byte[] b : held) {
			int frames = b.length / frame;
			if (seen + frames <= start) {
				seen += frames;
				continue;
			}
			int from = (int) Math.max(0, start - seen);
			add(out, b, from * frame, b.length - from * frame);
			seen += frames;
		}
		return new SeekStream(in, out, (long) (start * 1000 / rate));
	}

	private static byte[] chunk(AudioStream in) throws IOException {
		ByteBuffer b = in.read(1 << 15);
		if (b == null || !b.hasRemaining()) return null;
		byte[] a = new byte[b.remaining()];
		b.get(a);
		return a;
	}

	/** Queues a copy in a direct buffer (OpenAL reads it natively); never an empty one, which would read as the end. */
	private static void add(ArrayDeque<ByteBuffer> out, byte[] a, int off, int len) {
		if (len <= 0) return;
		ByteBuffer d = ByteBuffer.allocateDirect(len).order(java.nio.ByteOrder.nativeOrder());
		d.put(a, off, len).flip();
		out.add(d);
	}

	@Override
	public AudioFormat getFormat() {
		return in.getFormat();
	}

	@Override
	public ByteBuffer read(int size) throws IOException {
		ByteBuffer p = pending.poll();
		return p != null ? p : in.read(size);
	}

	@Override
	public void close() throws IOException {
		in.close();
	}
}
