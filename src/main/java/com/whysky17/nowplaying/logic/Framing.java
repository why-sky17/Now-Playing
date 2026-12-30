package com.whysky17.nowplaying.logic;

/**
 * Which part of a background picture shows: a zoom (1 = the picture just covers the box) and the point of the picture
 * (0-1 across and down) that sits in the box's middle. One framing serves every box shape (wide card, square cover): the
 * crop is worked out per box and kept inside the picture.
 */
public record Framing(float zoom, float fx, float fy) {
	public static final float MAX_ZOOM = 4f;
	public static final Framing NONE = new Framing(1f, 0.5f, 0.5f);

	public Framing {
		zoom = Float.isFinite(zoom) ? Math.max(1f, Math.min(MAX_ZOOM, zoom)) : 1f;
		fx = Float.isFinite(fx) ? Math.max(0f, Math.min(1f, fx)) : 0.5f;
		fy = Float.isFinite(fy) ? Math.max(0f, Math.min(1f, fy)) : 0.5f;
	}

	public boolean isNone() {
		return equals(NONE);
	}

	/** The part of an {@code iw x ih} picture a box of {@code boxAspect} (w/h) shows: {x, y, w, h} in picture pixels. */
	public float[] crop(int iw, int ih, float boxAspect) {
		float imgAspect = iw / (float) ih;
		float cw = imgAspect > boxAspect ? ih * boxAspect : iw, ch = imgAspect > boxAspect ? ih : iw / boxAspect;
		cw /= zoom;
		ch /= zoom;
		float x = Math.max(0, Math.min(iw - cw, fx * iw - cw / 2f)), y = Math.max(0, Math.min(ih - ch, fy * ih - ch / 2f));
		return new float[] {x, y, cw, ch};
	}

	/**
	 * Dragging the picture by (dx, dy) box units in a box {@code bw} wide: it follows the pointer. The centre is first
	 * pulled back to where the crop really sits, so a drag past the edge doesn't build up slack.
	 */
	public Framing drag(float dx, float dy, int iw, int ih, int bw, int bh) {
		float[] c = crop(iw, ih, bw / (float) bh);
		float scale = c[2] / bw; // picture pixels per box unit
		float cx = (c[0] + c[2] / 2f - dx * scale) / iw, cy = (c[1] + c[3] / 2f - dy * scale) / ih;
		return new Framing(zoom, cx, cy);
	}

	public Framing zoomed(float factor) {
		return new Framing(zoom * factor, fx, fy);
	}

	/** For texture cache keys: changes whenever the drawn crop would. */
	public String key() {
		return isNone() ? "" : String.format(java.util.Locale.ROOT, "@%.3f,%.4f,%.4f", zoom, fx, fy);
	}
}
