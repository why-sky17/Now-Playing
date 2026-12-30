package com.whysky17.nowplaying.gui;

import java.util.ArrayList;
import java.util.List;

import com.whysky17.nowplaying.logic.Colors;
import com.mojang.blaze3d.platform.cursor.CursorTypes;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Drawing kit in a web-player style: soft shadows, rounded glass cards over a blurred backdrop, round buttons and
 * vector icons, all anti-aliased at the window's real pixel size ({@link Gfx}), and small text scaled to a whole number
 * of screen pixels so it stays sharp. Also a per-frame list of click targets. Every colour goes through {@link #a} so a
 * whole card fades as one.
 */
public final class Ui {

	/** A click target laid out this frame. */
	public record Hit(int x, int y, int w, int h, Runnable action, Component tooltip, boolean seekBar) {
		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	public static final int TEXT = 0xFFF4F5F8, TEXT_2 = 0xFFB4B9C4, TEXT_3 = 0xFF838A97;

	public final GuiGraphics g;
	public final Font font;
	public final int mx, my;
	public float alpha = 1f;
	public final List<Hit> hits;

	public Ui(GuiGraphics g, Font font, int mx, int my, List<Hit> hits) {
		this.g = g;
		this.font = font;
		this.mx = mx;
		this.my = my;
		this.hits = hits;
	}

	public int a(int argb) {
		return Colors.alpha(argb, alpha);
	}

	public boolean over(int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	// ------------------------------------------------------------------ shapes

	/** A filled rectangle with its corners rounded by {@code r} GUI units. */
	public void round(int x, int y, int w, int h, float r, int argb) {
		if (w <= 0 || h <= 0 || alpha < 0.01f) return;
		if (r <= 0) {
			g.fill(x, y, x + w, y + h, a(argb));
			return;
		}
		Gfx.draw(g, Gfx.roundRect(w, h, r), x, y, w, h, a(argb));
	}

	/** Rounded rectangle, a touch lighter at the top. */
	public void roundGradient(int x, int y, int w, int h, int top, int bottom) {
		if (w <= 0 || h <= 0 || alpha < 0.01f) return;
		Gfx.draw(g, Gfx.roundRectShade(w, h, 2, 1f, 0.8f), x, y, w, h, a(Colors.lerp(top, bottom, 0.3f)));
	}

	/** A one-screen-pixel rim around a rounded rectangle (radius {@code r}). */
	public void roundOutline(int x, int y, int w, int h, float r, int argb) {
		if (w <= 0 || h <= 0 || alpha < 0.01f) return;
		Gfx.draw(g, Gfx.roundRim(w, h, r), x, y, w, h, a(argb));
	}

	public void roundOutline(int x, int y, int w, int h, int argb) {
		roundOutline(x, y, w, h, 2, argb);
	}

	public void circle(int cx, int cy, int d, int argb) {
		if (d <= 0 || alpha < 0.01f) return;
		Gfx.draw(g, Gfx.circle(d), cx - d / 2, cy - d / 2, d, d, a(argb));
	}

	public void shadow(int x, int y, int w, int h, float r, int blur, int argb) {
		if (alpha < 0.01f) return;
		Gfx.draw(g, Gfx.shadow(w, h, r, blur), x - blur, y - blur + 1, w + 2 * blur, h + 2 * blur, a(argb));
	}

	public static final float CARD_R = 5;

	/** The glass card over a soft accent-tinted backdrop. */
	public void card(int x, int y, int w, int h, int accent) {
		int dark = 0xFF0D0E13;
		int[] grid = {Colors.lerp(dark, accent, 0.42f), Colors.lerp(dark, accent, 0.18f), Colors.lerp(0xFF15161D, accent, 0.10f),
				Colors.lerp(dark, accent, 0.22f), Colors.lerp(dark, accent, 0.06f), dark};
		card(x, y, w, h, grid, 3, 2, 1f, "a" + Integer.toHexString(accent));
	}

	/** A card whose backdrop is a blurred picture: {@code grid} is {@code gw x gh} ARGB colours spread across it. */
	public void card(int x, int y, int w, int h, int[] grid, int gw, int gh, float dim, String key) {
		shadow(x, y, w, h, CARD_R, 6, 0x90000000);
		if (alpha < 0.01f) return;
		Gfx.draw(g, Gfx.backdrop(key, w, h, CARD_R, grid, gw, gh, dim), x, y, w, h, a(0xFFFFFFFF));
	}

	public void hline(int x, int y, int w, int argb) {
		g.fill(x, y, x + w, y + 1, a(argb));
	}

	// ------------------------------------------------------------------ text

	public void text(String s, int x, int y, int argb) {
		if (alpha < 0.05f) return;
		g.drawString(font, s, x, y, a(argb), false);
	}

	public void textShadow(String s, int x, int y, int argb) {
		if (alpha < 0.05f) return;
		g.drawString(font, s, x, y, a(argb), true);
	}

	/**
	 * Text a size down: scaled to a whole number of screen pixels per font pixel (2/3 at GUI scale 3, 3/4 at 4), so it
	 * stays sharp instead of the uneven strokes a flat 0.75 gives.
	 */
	public static float smallScale() {
		int s = Gfx.scale();
		return Math.max(1, Math.round(s * 0.72f)) / (float) s;
	}

	public void small(String s, int x, int y, int argb) {
		if (alpha < 0.05f) return;
		float k = smallScale();
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		g.drawString(font, s, 0, 0, a(argb), false);
		g.pose().popMatrix();
	}

	/** Small text with letters spaced out (section labels: MINECRAFT, LIBRARY). */
	public void label(String s, int x, int y, int argb) {
		if (alpha < 0.05f) return;
		float k = smallScale();
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		int cx = 0;
		for (int i = 0; i < s.length(); i++) {
			String ch = String.valueOf(s.charAt(i));
			g.drawString(font, ch, cx, 0, a(argb), false);
			cx += font.width(ch) + 1;
		}
		g.pose().popMatrix();
	}

	public int labelWidth(String s) {
		int w = 0;
		for (int i = 0; i < s.length(); i++) w += font.width(String.valueOf(s.charAt(i))) + 1;
		return (int) Math.ceil(Math.max(0, w - 1) * smallScale());
	}

	public int smallWidth(String s) {
		return (int) Math.ceil(font.width(s) * smallScale());
	}

	/**
	 * Single-line text that scrolls when it doesn't fit: holds at the start, glides to the end, holds, glides back.
	 * {@code seed} offsets the phase so two marquees on one card don't move in lockstep.
	 */
	public void marquee(String s, int x, int y, int w, int argb, boolean shadow, long seed) {
		if (alpha < 0.05f || s == null) return;
		int tw = font.width(s);
		if (tw <= w) {
			g.drawString(font, s, x, y, a(argb), shadow);
			return;
		}
		int travel = tw - w + 8;
		double speed = 24.0; // units per second
		double move = travel / speed, hold = 2.2;
		double period = 2 * (move + hold);
		double t = ((System.currentTimeMillis() + seed * 977L) / 1000.0) % period;
		double off;
		if (t < hold) off = 0;
		else if (t < hold + move) off = ease((t - hold) / move) * travel;
		else if (t < 2 * hold + move) off = travel;
		else off = (1 - ease((t - 2 * hold - move) / move)) * travel;
		g.enableScissor(x, y - 1, x + w, y + font.lineHeight + 1);
		g.pose().pushMatrix();
		g.pose().translate((float) -off, 0f);
		g.drawString(font, s, x, y, a(argb), shadow);
		g.pose().popMatrix();
		g.disableScissor();
	}

	public String ellipsize(String s, int w) {
		if (font.width(s) <= w) return s;
		return font.plainSubstrByWidth(s, Math.max(0, w - font.width("…"))) + "…";
	}

	public String ellipsizeSmall(String s, int w) {
		if (smallWidth(s) <= w) return s;
		String c = s;
		while (c.length() > 1 && smallWidth(c + "…") > w) c = c.substring(0, c.length() - 1);
		return c.strip() + "…";
	}

	static double ease(double t) {
		t = Math.max(0, Math.min(1, t));
		return t * t * (3 - 2 * t);
	}

	// ------------------------------------------------------------------ icons

	public static final Icon PLAY = Icon.PLAY, PAUSE = Icon.PAUSE, NEXT = Icon.NEXT, PREV = Icon.PREV, LIST = Icon.LIST,
			NOTE = Icon.NOTE, LOOP = Icon.LOOP, SHUFFLE = Icon.SHUFFLE, REPEAT_ONE = Icon.REPEAT_ONE, PLUS = Icon.PLUS,
			CROSS = Icon.CROSS, UP = Icon.UP, DOWN = Icon.DOWN, SEARCH = Icon.SEARCH, NEXT_SMALL = Icon.NEXT_SMALL,
			PREV_SMALL = Icon.PREV_SMALL, CHECK = Icon.CHECK, STOP = Icon.STOP, SPEAKER = Icon.SPEAKER, SPEAKER_OFF = Icon.SPEAKER_OFF,
			STAR = Icon.STAR, STAR_OUTLINE = Icon.STAR_OUTLINE, PENCIL = Icon.PENCIL, FOLDER = Icon.FOLDER, LINK = Icon.LINK;

	public static int iconW(Icon icon) {
		return icon.w;
	}

	public static int iconH(Icon icon) {
		return icon.h;
	}

	public void icon(Icon icon, int x, int y, int argb) {
		if (alpha < 0.01f) return;
		Gfx.draw(g, Gfx.icon(icon, icon.w, icon.h), x, y, icon.w, icon.h, a(argb));
	}

	public void iconCentered(Icon icon, int cx, int cy, int argb) {
		icon(icon, cx - icon.w / 2, cy - icon.h / 2, argb);
	}

	/** An item drawn at {@code size} GUI units (16 is its own size). */
	public void item(net.minecraft.world.item.ItemStack stack, int x, int y, int size) {
		if (alpha < 0.3f || stack == null) return;
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(size / 16f, size / 16f);
		g.renderFakeItem(stack, 0, 0);
		g.pose().popMatrix();
	}

	// ------------------------------------------------------------------ buttons

	/**
	 * A round, flat icon button: a soft circle shows behind it on hover; disabled draws it dim and registers no click
	 * (the tooltip still shows, to say why). Returns whether it is hovered.
	 */
	public boolean iconButton(int x, int y, int w, int h, Icon icon, boolean enabled, Runnable action, String tip) {
		return iconButton(x, y, w, h, icon, enabled, false, 0, action, tip);
	}

	/** {@code on}: a toggle that is on, drawn in {@code accent} with a dot under it. */
	public boolean iconButton(int x, int y, int w, int h, Icon icon, boolean enabled, boolean on, int accent, Runnable action, String tip) {
		boolean hov = enabled && over(x, y, w, h);
		int cx = x + w / 2, cy = y + h / 2;
		if (hov) {
			circle(cx, cy, Math.min(w, h) + 2, 0x26FFFFFF);
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
		int col = !enabled ? 0x48E6E8F0 : on ? Colors.lerp(accent, 0xFFFFFFFF, hov ? 0.35f : 0.12f) : hov ? 0xFFFFFFFF : 0xD0E3E6EE;
		iconCentered(icon, cx, cy, col);
		if (on) circle(cx, y + h + 1, 2, Colors.lerp(accent, 0xFFFFFFFF, 0.2f));
		hits.add(new Hit(x, y, w, h, enabled ? action : null, tip == null ? null : Component.literal(tip), false));
		return hov;
	}

	/** The big round play/pause button: a white disc with a dark icon; grows a touch and glows in the accent on hover. */
	public boolean mainButton(int x, int y, int size, Icon icon, int accent, boolean enabled, Runnable action, String tip) {
		boolean hov = enabled && over(x, y, size, size);
		int cx = x + size / 2, cy = y + size / 2;
		if (hov) {
			circle(cx, cy, size + 6, Colors.alpha(accent, 0.30f));
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
		circle(cx, cy, size + 2, 0x50000000); // a dark edge so the white disc reads on any backdrop
		circle(cx, cy, hov ? size + 1 : size, enabled ? 0xFFF7F8FA : 0x70A0A4AE);
		Icon big = icon.size(size * 2 / 5, size * 2 / 5);
		iconCentered(big, icon == PLAY ? cx + 1 : cx, cy, 0xF0111318);
		hits.add(new Hit(x, y, size, size, enabled ? action : null, tip == null ? null : Component.literal(tip), false));
		return hov;
	}

	/** A fully rounded text button. */
	public boolean pill(int x, int y, int w, int h, String label, int fill, int textColor, boolean enabled, Runnable action, String tip) {
		boolean hov = enabled && over(x, y, w, h);
		round(x, y, w, h, h / 2f, enabled ? (hov ? Colors.lerp(fill, 0xFFFFFFFF, 0.16f) : fill) : 0x40303038);
		if (hov) g.requestCursor(CursorTypes.POINTING_HAND);
		int tw = font.width(label);
		text(label, x + (w - tw) / 2, y + (h - 8) / 2 + 1, enabled ? textColor : 0x80A0A0A8);
		hits.add(new Hit(x, y, w, h, enabled ? action : null, tip == null ? null : Component.literal(tip), false));
		return hov;
	}

	/**
	 * A rounded progress bar: a thin track, the played part in the accent, and a white knob on hover. With {@code seek}
	 * a click jumps there. {@code y} is the top of the 2-unit track.
	 */
	public void progress(int x, int y, int w, float frac, int accent, boolean seekable, java.util.function.DoubleConsumer seek) {
		boolean hot = seekable && over(x, y - 3, w, 8);
		slider(x, y, w, frac, accent, hot, seekable);
		if (seekable && seek != null) {
			if (hot) g.requestCursor(CursorTypes.POINTING_HAND);
			hits.add(new Hit(x, y - 3, w, 8, () -> seek.accept(Math.max(0, Math.min(1, (mx - x) / (double) w))), null, true));
		}
	}

	/** Draws the bar alone; {@code y} is the top of a 2-unit-tall track. */
	public void slider(int x, int y, int w, float frac, int accent, boolean hot, boolean live) {
		if (w <= 2) return;
		round(x, y, w, 2, 1, 0x33FFFFFF);
		int fw = Math.round(w * Math.max(0f, Math.min(1f, frac)));
		int fill = hot ? Colors.lerp(accent, 0xFFFFFFFF, 0.25f) : accent;
		if (fw >= 2) round(x, y, fw, 2, 1, fill);
		else if (fw > 0) g.fill(x, y, x + fw, y + 2, a(fill));
		if (hot && live) {
			circle(x + fw, y + 1, 8, 0x60000000);
			circle(x + fw, y + 1, 6, 0xFFFFFFFF);
		}
	}

	/** The hovered target's tooltip, if any (draw last). */
	public void tooltip() {
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (h.contains(mx, my)) {
				if (h.tooltip() != null) g.setTooltipForNextFrame(font, h.tooltip(), mx, my);
				return;
			}
		}
	}

	/** Runs the target under the click. Returns true if one was hit (even a disabled one). */
	public static boolean click(List<Hit> hits, double mx, double my) {
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (h.contains(mx, my)) {
				if (h.action() != null) h.action().run();
				return true;
			}
		}
		return false;
	}

	public static List<Hit> newHits() {
		return new ArrayList<>();
	}
}
