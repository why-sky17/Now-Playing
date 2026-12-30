package com.whysky17.nowplaying.gui;

import static com.whysky17.nowplaying.gui.Gfx.roundBox;
import static com.whysky17.nowplaying.gui.Gfx.segment;
import static com.whysky17.nowplaying.gui.Gfx.triangle;

/**
 * A vector icon: a signed distance field over a 0-1 box (negative inside), rendered anti-aliased at the screen's real
 * pixel size by {@link Gfx#icon}. {@code w x h} is its nominal size in GUI units.
 */
public final class Icon {
	public interface Field {
		float sd(float x, float y);
	}

	public final String name;
	public final int w, h;
	public final Field field;

	Icon(String name, int w, int h, Field field) {
		this.name = name;
		this.w = w;
		this.h = h;
		this.field = field;
	}

	/** The same shape at another nominal size. */
	public Icon size(int nw, int nh) {
		return new Icon(name, nw, nh, field);
	}

	// ------------------------------------------------------------------ helpers (box units)

	static float line(float x, float y, float ax, float ay, float bx, float by, float t) {
		return segment(x, y, ax, ay, bx, by) - t / 2f;
	}

	static float box(float x, float y, float x0, float y0, float x1, float y1, float r) {
		return roundBox(x - x0, y - y0, x1 - x0, y1 - y0, r);
	}

	static float tri(float x, float y, float ax, float ay, float bx, float by, float cx, float cy, float round) {
		return triangle(x, y, ax, ay, bx, by, cx, cy) - round;
	}

	static float circ(float x, float y, float cx, float cy, float r) {
		return (float) Math.hypot(x - cx, y - cy) - r;
	}

	static float min(float... v) {
		float m = v[0];
		for (int i = 1; i < v.length; i++) m = Math.min(m, v[i]);
		return m;
	}

	/** The classic repeat icon: two right-angled arrows chasing each other round a rectangle. */
	static float loop(float x, float y) {
		float t = 0.11f;
		float upper = Math.min(line(x, y, 0.13f, 0.6f, 0.13f, 0.3f, t), line(x, y, 0.13f, 0.3f, 0.7f, 0.3f, t));
		float lower = Math.min(line(x, y, 0.87f, 0.4f, 0.87f, 0.7f, t), line(x, y, 0.87f, 0.7f, 0.3f, 0.7f, t));
		float head1 = tri(x, y, 0.64f, 0.13f, 0.64f, 0.47f, 0.92f, 0.3f, 0.015f);
		float head2 = tri(x, y, 0.36f, 0.53f, 0.36f, 0.87f, 0.08f, 0.7f, 0.015f);
		return min(upper, lower, head1, head2);
	}

	static float speaker(float x, float y) {
		float body = box(x, y, 0.08f, 0.36f, 0.3f, 0.64f, 0.04f);
		float cone = Math.min(tri(x, y, 0.26f, 0.36f, 0.52f, 0.12f, 0.52f, 0.88f, 0.01f),
				tri(x, y, 0.26f, 0.36f, 0.52f, 0.88f, 0.26f, 0.64f, 0.01f));
		return Math.min(body, cone);
	}

	static float arc(float x, float y, float cx, float cy, float r, float t, float minX) {
		float d = Math.abs((float) Math.hypot(x - cx, y - cy) - r) - t / 2f;
		if (x < minX) d = Math.max(d, minX - x);
		float ang = (float) Math.abs(Math.atan2(y - cy, x - cx));
		if (ang > 0.95f) d = Math.max(d, (ang - 0.95f) * r);
		return d;
	}

	// ------------------------------------------------------------------ the set

	/** A five-point star, point up (Inigo Quilez's sdStar5, y flipped): {@code r} outer radius, {@code rf} inner ratio. */
	static float star(float x, float y, float r, float rf) {
		float px = Math.abs(x - 0.5f), py = 0.53f - y;
		float k1x = 0.809016994f, k1y = -0.587785252f, k2x = -k1x, k2y = k1y;
		float d = Math.max(k1x * px + k1y * py, 0f);
		px -= 2 * d * k1x;
		py -= 2 * d * k1y;
		d = Math.max(k2x * px + k2y * py, 0f);
		px -= 2 * d * k2x;
		py -= 2 * d * k2y;
		px = Math.abs(px);
		py -= r;
		float bax = rf * -k1y, bay = rf * k1x - 1;
		float h = Math.max(0f, Math.min((px * bax + py * bay) / (bax * bax + bay * bay), r));
		float ex = px - bax * h, ey = py - bay * h;
		return (float) Math.sqrt(ex * ex + ey * ey) * Math.signum(py * bax - px * bay);
	}

	public static final Icon PLAY = new Icon("play", 7, 7, (x, y) -> tri(x, y, 0.2f, 0.08f, 0.2f, 0.92f, 0.92f, 0.5f, 0.05f));
	public static final Icon PAUSE = new Icon("pause", 7, 7,
			(x, y) -> Math.min(box(x, y, 0.16f, 0.1f, 0.4f, 0.9f, 0.06f), box(x, y, 0.6f, 0.1f, 0.84f, 0.9f, 0.06f)));
	public static final Icon NEXT = new Icon("next", 7, 7,
			(x, y) -> Math.min(tri(x, y, 0.1f, 0.12f, 0.1f, 0.88f, 0.66f, 0.5f, 0.04f), box(x, y, 0.72f, 0.12f, 0.9f, 0.88f, 0.05f)));
	public static final Icon PREV = new Icon("prev", 7, 7,
			(x, y) -> Math.min(tri(x, y, 0.9f, 0.12f, 0.9f, 0.88f, 0.34f, 0.5f, 0.04f), box(x, y, 0.1f, 0.12f, 0.28f, 0.88f, 0.05f)));
	public static final Icon LIST = new Icon("list", 7, 7, (x, y) -> min(
			line(x, y, 0.12f, 0.2f, 0.88f, 0.2f, 0.11f), line(x, y, 0.12f, 0.5f, 0.88f, 0.5f, 0.11f), line(x, y, 0.12f, 0.8f, 0.6f, 0.8f, 0.11f)));
	public static final Icon NOTE = new Icon("note", 7, 7, (x, y) -> min(
			circ(x, y, 0.3f, 0.76f, 0.17f), line(x, y, 0.44f, 0.76f, 0.44f, 0.12f, 0.1f), line(x, y, 0.44f, 0.12f, 0.82f, 0.28f, 0.1f)));
	public static final Icon LOOP = new Icon("loop", 8, 8, Icon::loop);
	public static final Icon REPEAT_ONE = new Icon("repeat1", 8, 8,
			(x, y) -> min(loop(x, y), line(x, y, 0.5f, 0.42f, 0.5f, 0.58f, 0.1f), line(x, y, 0.45f, 0.45f, 0.5f, 0.42f, 0.08f)));
	public static final Icon SHUFFLE = new Icon("shuffle", 8, 7, (x, y) -> min(
			line(x, y, 0.08f, 0.28f, 0.3f, 0.28f, 0.1f), line(x, y, 0.3f, 0.28f, 0.62f, 0.72f, 0.1f), line(x, y, 0.62f, 0.72f, 0.78f, 0.72f, 0.1f),
			line(x, y, 0.08f, 0.72f, 0.3f, 0.72f, 0.1f), line(x, y, 0.3f, 0.72f, 0.62f, 0.28f, 0.1f), line(x, y, 0.62f, 0.28f, 0.78f, 0.28f, 0.1f),
			tri(x, y, 0.76f, 0.14f, 0.76f, 0.42f, 0.95f, 0.28f, 0.01f), tri(x, y, 0.76f, 0.58f, 0.76f, 0.86f, 0.95f, 0.72f, 0.01f)));
	public static final Icon PLUS = new Icon("plus", 6, 6,
			(x, y) -> Math.min(line(x, y, 0.5f, 0.12f, 0.5f, 0.88f, 0.14f), line(x, y, 0.12f, 0.5f, 0.88f, 0.5f, 0.14f)));
	public static final Icon CROSS = new Icon("cross", 6, 6,
			(x, y) -> Math.min(line(x, y, 0.18f, 0.18f, 0.82f, 0.82f, 0.13f), line(x, y, 0.82f, 0.18f, 0.18f, 0.82f, 0.13f)));
	public static final Icon UP = new Icon("up", 6, 6,
			(x, y) -> Math.min(line(x, y, 0.16f, 0.68f, 0.5f, 0.32f, 0.14f), line(x, y, 0.5f, 0.32f, 0.84f, 0.68f, 0.14f)));
	public static final Icon DOWN = new Icon("down", 6, 6,
			(x, y) -> Math.min(line(x, y, 0.16f, 0.32f, 0.5f, 0.68f, 0.14f), line(x, y, 0.5f, 0.68f, 0.84f, 0.32f, 0.14f)));
	public static final Icon SEARCH = new Icon("search", 6, 6, (x, y) -> Math.min(
			Math.abs(circ(x, y, 0.42f, 0.42f, 0.28f)) - 0.06f, line(x, y, 0.63f, 0.63f, 0.88f, 0.88f, 0.13f)));
	public static final Icon NEXT_SMALL = new Icon("chevr", 4, 6,
			(x, y) -> Math.min(line(x, y, 0.32f, 0.14f, 0.68f, 0.5f, 0.15f), line(x, y, 0.68f, 0.5f, 0.32f, 0.86f, 0.15f)));
	public static final Icon PREV_SMALL = new Icon("chevl", 4, 6,
			(x, y) -> Math.min(line(x, y, 0.68f, 0.14f, 0.32f, 0.5f, 0.15f), line(x, y, 0.32f, 0.5f, 0.68f, 0.86f, 0.15f)));
	public static final Icon CHECK = new Icon("check", 6, 6,
			(x, y) -> Math.min(line(x, y, 0.12f, 0.54f, 0.38f, 0.8f, 0.14f), line(x, y, 0.38f, 0.8f, 0.88f, 0.22f, 0.14f)));
	public static final Icon STOP = new Icon("stop", 6, 6, (x, y) -> box(x, y, 0.14f, 0.14f, 0.86f, 0.86f, 0.1f));
	/** A pencil, tip at the bottom left: edit. */
	public static final Icon PENCIL = new Icon("pencil", 6, 6, (x, y) -> min(line(x, y, 0.3f, 0.7f, 0.78f, 0.22f, 0.2f), tri(x, y, 0.1f, 0.9f, 0.16f, 0.62f, 0.38f, 0.84f, 0.02f)));
	/** A folder: import a file. */
	public static final Icon FOLDER = new Icon("folder", 7, 6, (x, y) -> min(box(x, y, 0.06f, 0.3f, 0.94f, 0.86f, 0.08f), box(x, y, 0.06f, 0.16f, 0.46f, 0.4f, 0.06f)));
	/** A chain link: import a video link. */
	public static final Icon LINK = new Icon("link", 7, 7, (x, y) -> Math.min(Math.abs(box(x, y, 0.06f, 0.3f, 0.6f, 0.7f, 0.2f)) - 0.06f, Math.abs(box(x, y, 0.4f, 0.3f, 0.94f, 0.7f, 0.2f)) - 0.06f));
	public static final Icon STAR = new Icon("star", 7, 7, (x, y) -> star(x, y, 0.5f, 0.42f) + 0.03f);
	public static final Icon STAR_OUTLINE = new Icon("staro", 7, 7, (x, y) -> Math.abs(star(x, y, 0.47f, 0.42f)) - 0.055f);
	public static final Icon SPEAKER = new Icon("speaker", 8, 7, (x, y) -> min(speaker(x, y),
			arc(x, y, 0.5f, 0.5f, 0.2f, 0.09f, 0.6f), arc(x, y, 0.5f, 0.5f, 0.38f, 0.09f, 0.6f)));
	public static final Icon SPEAKER_OFF = new Icon("speakeroff", 8, 7, (x, y) -> min(speaker(x, y),
			line(x, y, 0.64f, 0.34f, 0.92f, 0.66f, 0.1f), line(x, y, 0.92f, 0.34f, 0.64f, 0.66f, 0.1f)));
}
