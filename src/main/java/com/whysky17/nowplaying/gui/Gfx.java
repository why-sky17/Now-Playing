package com.whysky17.nowplaying.gui;

import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Smooth shapes for the GUI. Minecraft's GUI only fills whole GUI units (3 screen pixels each at GUI scale 3), which is
 * what made rounded corners and icons look chopped. Here every shape is rendered once, on the CPU, from a signed
 * distance field at the window's real pixel size, anti-aliased, into a small white texture; drawing it is one blit
 * tinted with the wanted colour. Textures are cached by shape and size (a layout reuses the same few dozen).
 */
public final class Gfx {
	private Gfx() {}

	/** A coverage field over a {@code pw x ph} pixel box: returns ARGB for the pixel centre at (px, py). */
	interface Pixels {
		int argb(float px, float py, int pw, int ph, int scale);
	}

	record Tex(Identifier id, int pw, int ph) {}

	private static final int MAX = 320;
	private static final Map<String, Tex> CACHE = new LinkedHashMap<>(64, 0.75f, true);
	private static int counter;
	private static int lastScale = -1;

	public static int scale() {
		return Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
	}

	/** The texture for {@code key} at {@code w x h} GUI units, rendered at the current GUI scale. */
	static Tex tex(String key, int w, int h, Pixels fn) {
		int s = scale();
		if (s != lastScale) { // GUI scale changed: every cached size is wrong now
			clear();
			lastScale = s;
		}
		String k = key + "@" + w + "x" + h;
		Tex t = CACHE.get(k);
		if (t != null) return t;
		int pw = Math.max(1, w * s), ph = Math.max(1, h * s);
		NativeImage img = new NativeImage(pw, ph, false);
		for (int y = 0; y < ph; y++)
			for (int x = 0; x < pw; x++) img.setPixel(x, y, fn.argb(x + 0.5f, y + 0.5f, pw, ph, s));
		Identifier id = Identifier.fromNamespaceAndPath("nowplaying", "gfx/" + (counter++));
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "nowplaying " + k, img));
		t = new Tex(id, pw, ph);
		CACHE.put(k, t);
		while (CACHE.size() > MAX) {
			String oldest = CACHE.keySet().iterator().next();
			Minecraft.getInstance().getTextureManager().release(CACHE.remove(oldest).id());
		}
		return t;
	}

	static void clear() {
		for (Tex t : CACHE.values()) Minecraft.getInstance().getTextureManager().release(t.id());
		CACHE.clear();
	}

	static void draw(GuiGraphics g, Tex t, int x, int y, int w, int h, int argb) {
		g.blit(RenderPipelines.GUI_TEXTURED, t.id(), x, y, 0f, 0f, w, h, t.pw(), t.ph(), t.pw(), t.ph(), argb);
	}

	// ------------------------------------------------------------------ distance fields (pixel units)

	static float clamp01(float v) {
		return v < 0 ? 0 : v > 1 ? 1 : v;
	}

	/** Anti-aliased coverage of a distance (negative inside). */
	static float cover(float d) {
		return clamp01(0.5f - d);
	}

	static int white(float a) {
		return ((int) (clamp01(a) * 255f + 0.5f) << 24) | 0xFFFFFF;
	}

	static int shaded(float a, float shade) {
		int c = (int) (clamp01(shade) * 255f + 0.5f);
		return ((int) (clamp01(a) * 255f + 0.5f) << 24) | (c << 16) | (c << 8) | c;
	}

	/** Rounded box centred in the pixel box, radius {@code r} pixels. */
	static float roundBox(float px, float py, float bw, float bh, float r) {
		float qx = Math.abs(px - bw / 2f) - (bw / 2f - r);
		float qy = Math.abs(py - bh / 2f) - (bh / 2f - r);
		float ox = Math.max(qx, 0), oy = Math.max(qy, 0);
		return (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0) - r;
	}

	static float segment(float px, float py, float ax, float ay, float bx, float by) {
		float pax = px - ax, pay = py - ay, bax = bx - ax, bay = by - ay;
		float h = clamp01((pax * bax + pay * bay) / (bax * bax + bay * bay));
		float dx = pax - bax * h, dy = pay - bay * h;
		return (float) Math.sqrt(dx * dx + dy * dy);
	}

	static float triangle(float px, float py, float ax, float ay, float bx, float by, float cx, float cy) {
		float d = Math.min(segment(px, py, ax, ay, bx, by), Math.min(segment(px, py, bx, by, cx, cy), segment(px, py, cx, cy, ax, ay)));
		float s1 = (bx - ax) * (py - ay) - (by - ay) * (px - ax);
		float s2 = (cx - bx) * (py - by) - (cy - by) * (px - bx);
		float s3 = (ax - cx) * (py - cy) - (ay - cy) * (px - cx);
		boolean inside = (s1 >= 0 && s2 >= 0 && s3 >= 0) || (s1 <= 0 && s2 <= 0 && s3 <= 0);
		return inside ? -d : d;
	}

	// ------------------------------------------------------------------ shapes

	/** Filled rounded rectangle; {@code r} in GUI units (may be fractional). */
	static Tex roundRect(int w, int h, float r) {
		return tex("rr" + r, w, h, (px, py, pw, ph, s) -> white(cover(roundBox(px, py, pw, ph, Math.min(r * s, Math.min(pw, ph) / 2f)))));
	}

	/** Rounded rectangle, lighter at the top: tinted, it gives a soft vertical sheen. */
	static Tex roundRectShade(int w, int h, float r, float top, float bottom) {
		return tex("rs" + r + "/" + top + "/" + bottom, w, h, (px, py, pw, ph, s) -> shaded(
				cover(roundBox(px, py, pw, ph, Math.min(r * s, Math.min(pw, ph) / 2f))), top + (bottom - top) * (py / ph)));
	}

	/** A rounded box whose alpha runs from {@code top} to {@code bottom} (eased): tinted dark, it is a fade for text over a picture. */
	static Tex fade(int w, int h, float r, float top, float bottom) {
		return tex("fd" + r + "/" + top + "/" + bottom, w, h, (px, py, pw, ph, s) -> {
			float t = py / ph;
			t = t * t * (3 - 2 * t);
			return white(cover(roundBox(px, py, pw, ph, Math.min(r * s, Math.min(pw, ph) / 2f))) * (top + (bottom - top) * t));
		});
	}

	/** A one-screen-pixel rim just inside a rounded rectangle. */
	static Tex roundRim(int w, int h, float r) {
		return tex("rim" + r, w, h, (px, py, pw, ph, s) -> {
			float d = roundBox(px, py, pw, ph, Math.min(r * s, Math.min(pw, ph) / 2f));
			return white(Math.min(cover(d), cover(-(d + 1f))));
		});
	}

	/** A soft drop shadow around a {@code w x h} box, with {@code blur} GUI units of spread on every side. */
	static Tex shadow(int w, int h, float r, int blur) {
		return tex("sh" + r + "/" + blur, w + 2 * blur, h + 2 * blur, (px, py, pw, ph, s) -> {
			float b = blur * s;
			float d = roundBox(px, py, pw, ph, Math.min(r * s + b, Math.min(pw, ph) / 2f)) + b;
			float t = clamp01(1f - (d + b) / (2f * b));
			return white(t * t * t);
		});
	}

	static Tex circle(int d) {
		return tex("ci", d, d, (px, py, pw, ph, s) -> {
			float dx = px - pw / 2f, dy = py - ph / 2f;
			return white(cover((float) Math.sqrt(dx * dx + dy * dy) - pw / 2f));
		});
	}

	static Tex ring(int d, float thickness) {
		return tex("ring" + thickness, d, d, (px, py, pw, ph, s) -> {
			float dx = px - pw / 2f, dy = py - ph / 2f;
			float dist = Math.abs((float) Math.sqrt(dx * dx + dy * dy) - (pw / 2f - thickness * s / 2f)) - thickness * s / 2f;
			return white(cover(dist));
		});
	}

	/**
	 * A blurred picture inside a rounded card: a small grid of colours (from the album art, or an accent) spread
	 * bilinearly over the whole card, darkened towards the bottom so text stays readable, with a hairline rim.
	 */
	static Tex backdrop(String key, int w, int h, float r, int[] grid, int gw, int gh, float dim) {
		return tex("bd" + key + "/" + r + "/" + dim, w, h, (px, py, pw, ph, s) -> {
			float d = roundBox(px, py, pw, ph, Math.min(r * s, Math.min(pw, ph) / 2f));
			float a = cover(d);
			if (a <= 0) return 0;
			float fx = px / pw * (gw - 1), fy = py / ph * (gh - 1);
			int x0 = Math.min(gw - 2, (int) fx), y0 = Math.min(gh - 2, (int) fy);
			float tx = smooth(fx - x0), ty = smooth(fy - y0);
			int c00 = grid[y0 * gw + x0], c10 = grid[y0 * gw + x0 + 1], c01 = grid[(y0 + 1) * gw + x0], c11 = grid[(y0 + 1) * gw + x0 + 1];
			float k = dim * (1f - 0.45f * (py / ph)); // darker towards the bottom
			int rr = mix(c00 >> 16, c10 >> 16, c01 >> 16, c11 >> 16, tx, ty, k);
			int gg = mix(c00 >> 8, c10 >> 8, c01 >> 8, c11 >> 8, tx, ty, k);
			int bb = mix(c00, c10, c01, c11, tx, ty, k);
			float rim = Math.min(a, cover(-(d + 1f))); // hairline rim, lightened
			rr = Math.min(255, rr + (int) (rim * 46));
			gg = Math.min(255, gg + (int) (rim * 46));
			bb = Math.min(255, bb + (int) (rim * 46));
			return ((int) (a * 242f) << 24) | (rr << 16) | (gg << 8) | bb;
		});
	}

	private static float smooth(float t) {
		return t * t * (3 - 2 * t);
	}

	private static int mix(int a, int b, int c, int d, float tx, float ty, float k) {
		float top = (a & 255) + ((b & 255) - (a & 255)) * tx;
		float bot = (c & 255) + ((d & 255) - (c & 255)) * tx;
		return Math.max(0, Math.min(255, Math.round((top + (bot - top) * ty) * k)));
	}

	/**
	 * A picture (ARGB pixels, {@code iw x ih}) centre-cropped to the box's shape, resampled bilinearly to screen pixels
	 * and given anti-aliased rounded corners: album art that looks like a web player's.
	 */
	static Tex picture(String key, int[] argb, int iw, int ih, int w, int h, float r) {
		return picture(key, argb, iw, ih, w, h, r, com.whysky17.nowplaying.logic.Framing.NONE);
	}

	/** The picture cropped by a framing (zoom and focus point), covering the rounded box. */
	static Tex picture(String key, int[] argb, int iw, int ih, int w, int h, float r, com.whysky17.nowplaying.logic.Framing fr) {
		return tex("pic" + key + "/" + r + fr.key(), w, h, (px, py, pw, ph, s) -> {
			float a = cover(roundBox(px, py, pw, ph, Math.min(r * s, Math.min(pw, ph) / 2f)));
			if (a <= 0) return 0;
			float[] c = fr.crop(iw, ih, pw / (float) ph);
			float sx = c[0] + px / pw * c[2] - 0.5f, sy = c[1] + py / ph * c[3] - 0.5f;
			int x0 = Math.max(0, Math.min(iw - 1, (int) Math.floor(sx))), y0 = Math.max(0, Math.min(ih - 1, (int) Math.floor(sy)));
			int x1 = Math.min(iw - 1, x0 + 1), y1 = Math.min(ih - 1, y0 + 1);
			float tx = clamp01(sx - x0), ty = clamp01(sy - y0);
			int c00 = argb[y0 * iw + x0], c10 = argb[y0 * iw + x1], c01 = argb[y1 * iw + x0], c11 = argb[y1 * iw + x1];
			int rr = mix(c00 >> 16, c10 >> 16, c01 >> 16, c11 >> 16, tx, ty, 1f);
			int gg = mix(c00 >> 8, c10 >> 8, c01 >> 8, c11 >> 8, tx, ty, 1f);
			int bb = mix(c00, c10, c01, c11, tx, ty, 1f);
			return ((int) (a * 255f) << 24) | (rr << 16) | (gg << 8) | bb;
		});
	}

	/** An icon's texture: its distance field evaluated over the box (the field works in 0-1 box units). */
	static Tex icon(Icon icon, int w, int h) {
		return tex("ic" + icon.name, w, h, (px, py, pw, ph, s) -> {
			float size = Math.min(pw, ph);
			float ox = (pw - size) / 2f, oy = (ph - size) / 2f;
			float d = icon.field.sd((px - ox) / size, (py - oy) / size);
			return white(cover(d * size));
		});
	}
}
