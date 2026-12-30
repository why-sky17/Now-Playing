package com.whysky17.nowplaying.logic;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

/**
 * A Vorbis file's length from its Ogg pages: the sample rate from the identification header, the total sample count
 * from the granule position of the last page. Walks page headers and skips bodies, so it never decodes audio.
 */
public final class OggLength {
	private OggLength() {}

	/** Milliseconds, or -1 when the stream isn't a readable Ogg Vorbis file. */
	public static long millis(InputStream in) throws IOException {
		long rate = -1, lastGranule = -1;
		byte[] head = new byte[27];
		byte[] segs = new byte[255];
		while (true) {
			if (!readFully(in, head, 27)) break;
			if (head[0] != 'O' || head[1] != 'g' || head[2] != 'g' || head[3] != 'S') return -1;
			long granule = le(head, 6, 8);
			int n = head[26] & 0xFF;
			if (!readFully(in, segs, n)) return -1;
			int body = 0;
			for (int i = 0; i < n; i++) body += segs[i] & 0xFF;
			if (rate < 0) {
				byte[] b = new byte[body];
				if (!readFully(in, b, body)) return -1;
				// identification header: 0x01 "vorbis" version(4) channels(1) rate(4)
				if (body >= 16 && b[0] == 1 && b[1] == 'v' && b[2] == 'o' && b[3] == 'r' && b[4] == 'b' && b[5] == 'i' && b[6] == 's') {
					rate = le(b, 12, 4);
				} else {
					return -1;
				}
			} else {
				skipFully(in, body);
			}
			if (granule != -1L) lastGranule = granule; // -1: no packet ends on this page
		}
		if (rate <= 0 || lastGranule < 0) return -1;
		return lastGranule * 1000L / rate;
	}

	static long le(byte[] b, int off, int len) {
		long v = 0;
		for (int i = len - 1; i >= 0; i--) v = (v << 8) | (b[off + i] & 0xFF);
		return v;
	}

	private static boolean readFully(InputStream in, byte[] b, int len) throws IOException {
		int got = 0;
		while (got < len) {
			int r = in.read(b, got, len - got);
			if (r < 0) {
				if (got == 0) return false;
				throw new EOFException("truncated Ogg page");
			}
			got += r;
		}
		return true;
	}

	private static void skipFully(InputStream in, long n) throws IOException {
		while (n > 0) {
			long s = in.skip(n);
			if (s <= 0) {
				if (in.read() < 0) throw new EOFException("truncated Ogg page");
				s = 1;
			}
			n -= s;
		}
	}
}
