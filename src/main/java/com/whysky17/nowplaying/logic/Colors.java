package com.whysky17.nowplaying.logic;

/** ARGB helpers and the album-art accent colour. No game classes. */
public final class Colors {
	private Colors() {}

	public static int alpha(int argb, float a) {
		int al = Math.round(((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, a)));
		return (al << 24) | (argb & 0xFFFFFF);
	}

	public static int lerp(int a, int b, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int r = 0;
		for (int sh = 0; sh <= 24; sh += 8) {
			int ca = (a >>> sh) & 0xFF, cb = (b >>> sh) & 0xFF;
			r |= (Math.round(ca + (cb - ca) * t) & 0xFF) << sh;
		}
		return r;
	}

	/**
	 * A vivid accent from an image's pixels (RGBA bytes): the saturation-weighted mean hue, lifted to a readable
	 * brightness. A grey picture gives {@code fallback}.
	 */
	public static int accentFrom(byte[] rgba, int fallback) {
		double sr = 0, sg = 0, sb = 0, sw = 0;
		for (int i = 0; i + 3 < rgba.length; i += 16) { // every 4th pixel is plenty
			int r = rgba[i] & 0xFF, g = rgba[i + 1] & 0xFF, b = rgba[i + 2] & 0xFF, a = rgba[i + 3] & 0xFF;
			if (a < 128) continue;
			int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
			if (max < 40) continue; // near-black says nothing about colour
			double sat = max == 0 ? 0 : (max - min) / (double) max;
			double w = sat * sat * (max / 255.0);
			sr += r * w;
			sg += g * w;
			sb += b * w;
			sw += w;
		}
		if (sw < 1e-3) return fallback;
		float[] hsv = rgbToHsv((int) (sr / sw), (int) (sg / sw), (int) (sb / sw));
		if (hsv[1] < 0.12f) return fallback;
		return 0xFF000000 | hsvToRgb(hsv[0], Math.max(0.55f, Math.min(0.85f, hsv[1] * 1.3f)), Math.max(0.85f, hsv[2]));
	}

	/**
	 * The picture (RGBA bytes, {@code w x h}) averaged into {@code gw x gh} cells, ARGB, row by row: the colours a
	 * heavy blur would leave. Transparent pixels count as dark.
	 */
	public static int[] grid(byte[] rgba, int w, int h, int gw, int gh) {
		long[] r = new long[gw * gh], g = new long[gw * gh], b = new long[gw * gh], n = new long[gw * gh];
		for (int y = 0; y < h; y++) {
			int cy = Math.min(gh - 1, y * gh / Math.max(1, h));
			for (int x = 0; x < w; x++) {
				int i = (y * w + x) * 4;
				if (i + 3 >= rgba.length) break;
				int c = cy * gw + Math.min(gw - 1, x * gw / Math.max(1, w));
				int al = rgba[i + 3] & 0xFF;
				r[c] += (rgba[i] & 0xFF) * al / 255;
				g[c] += (rgba[i + 1] & 0xFF) * al / 255;
				b[c] += (rgba[i + 2] & 0xFF) * al / 255;
				n[c]++;
			}
		}
		int[] out = new int[gw * gh];
		for (int c = 0; c < out.length; c++) {
			long k = Math.max(1, n[c]);
			out[c] = 0xFF000000 | (int) (r[c] / k) << 16 | (int) (g[c] / k) << 8 | (int) (b[c] / k);
		}
		return out;
	}

	/**
	 * A music disc's label in another colour: every clearly coloured pixel (saturation over 0.25; the disc body is grey)
	 * takes the accent's hue and saturation and keeps its own brightness, so the pixel shading stays vanilla. ARGB.
	 */
	public static int[] recolorLabel(int[] argb, int accent) {
		float[] a = rgbToHsv((accent >> 16) & 255, (accent >> 8) & 255, accent & 255);
		int[] out = new int[argb.length];
		for (int i = 0; i < argb.length; i++) {
			int c = argb[i];
			int al = c >>> 24;
			float[] h = rgbToHsv((c >> 16) & 255, (c >> 8) & 255, c & 255);
			if (al == 0 || h[1] < 0.25f) {
				out[i] = c;
				continue;
			}
			out[i] = (al << 24) | hsvToRgb(a[0], Math.max(0.35f, a[1] * 0.95f), h[2]);
		}
		return out;
	}

	/**
	 * A disc label in another colour, for any colour: coloured label pixels take the tint's hue and saturation and keep
	 * their own brightness; a grey or black tint (white, light grey, grey, black dye) makes the label grey, lighter or darker.
	 */
	public static int[] tintLabel(int[] argb, int tint) {
		float[] t = rgbToHsv((tint >> 16) & 255, (tint >> 8) & 255, tint & 255);
		if (t[1] >= 0.15f) return recolorLabel(argb, tint);
		int[] out = new int[argb.length];
		for (int i = 0; i < argb.length; i++) {
			int c = argb[i];
			int al = c >>> 24;
			float[] h = rgbToHsv((c >> 16) & 255, (c >> 8) & 255, c & 255);
			if (al == 0 || h[1] < 0.25f) {
				out[i] = c;
				continue;
			}
			out[i] = (al << 24) | hsvToRgb(0f, 0f, Math.min(1f, h[2] * (0.25f + 0.85f * t[2])));
		}
		return out;
	}

	public static float[] rgbToHsv(int r, int g, int b) {
		float rf = r / 255f, gf = g / 255f, bf = b / 255f;
		float max = Math.max(rf, Math.max(gf, bf)), min = Math.min(rf, Math.min(gf, bf)), d = max - min;
		float h = 0;
		if (d > 0) {
			if (max == rf) h = ((gf - bf) / d) % 6f;
			else if (max == gf) h = (bf - rf) / d + 2f;
			else h = (rf - gf) / d + 4f;
			h /= 6f;
			if (h < 0) h += 1f;
		}
		return new float[] {h, max == 0 ? 0 : d / max, max};
	}

	public static int hsvToRgb(float h, float s, float v) {
		float c = v * s, x = c * (1 - Math.abs((h * 6f) % 2f - 1)), m = v - c;
		float r, g, b;
		int seg = (int) Math.floor(h * 6f) % 6;
		switch (seg) {
			case 0 -> { r = c; g = x; b = 0; }
			case 1 -> { r = x; g = c; b = 0; }
			case 2 -> { r = 0; g = c; b = x; }
			case 3 -> { r = 0; g = x; b = c; }
			case 4 -> { r = x; g = 0; b = c; }
			default -> { r = c; g = 0; b = x; }
		}
		return (Math.round((r + m) * 255) << 16) | (Math.round((g + m) * 255) << 8) | Math.round((b + m) * 255);
	}
}
