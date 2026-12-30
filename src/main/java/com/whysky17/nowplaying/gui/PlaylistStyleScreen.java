package com.whysky17.nowplaying.gui;

import java.util.List;

import com.whysky17.nowplaying.logic.Backgrounds;
import com.whysky17.nowplaying.logic.Colors;
import com.whysky17.nowplaying.logic.Framing;
import com.whysky17.nowplaying.logic.Playlists;
import com.whysky17.nowplaying.media.ArtCache;
import com.whysky17.nowplaying.music.McMusic;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;

/**
 * A playlist's look, like a song of your own: background (or Auto, its first track's), framed by dragging and zooming
 * the preview banner, a disc (or Auto, its tracks' own discs) and the label colour. Changes apply as you click; Done saves.
 * Input is polled, as on the Music screen.
 */
final class PlaylistStyleScreen extends Screen {
	private static final int ACCENT = 0xFF6BD66F;
	private final Screen parent;
	private final Playlists.Playlist p;
	private List<Ui.Hit> hits = Ui.newHits();
	private boolean wasDown, panning;
	private int panX, panY, prevX, prevY, prevW, prevH;
	private ArtCache.Art prevArt;

	PlaylistStyleScreen(Screen parent, Playlists.Playlist p) {
		super(Component.literal("Playlist look"));
		this.parent = parent;
		this.p = p;
	}

	@Override
	protected void init() {
		wasDown = PanelInput.leftDown();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		McMusic.savePlaylists();
		this.minecraft.setScreen(parent);
	}

	@Override
	public void render(GuiGraphics g, int mx, int my, float delta) {
		hits = Ui.newHits();
		Ui ui = new Ui(g, this.font, mx, my, hits);
		int w0 = Math.min(this.width - 24, 520), x0 = (this.width - w0) / 2, top = 8, bottom = this.height - 8;
		ui.card(x0, top, w0, bottom - top, ACCENT);
		ui.icon(Ui.LIST.size(9, 9), x0 + 12, top + 10, ACCENT);
		ui.text(ui.ellipsize("Look of " + p.name, w0 - 40), x0 + 25, top + 11, Ui.TEXT);

		// the preview: the banner as the Music screen draws it, wide; drag to move, wheel or -/+ to zoom
		int px = x0 + 12, py = top + 28, pw = w0 - 24, ph = 64;
		ArtCache.Art bg = Bg.forPlaylist(p);
		Framing fr = Bg.framing(p);
		Bg.draw(ui, bg, fr, px, py, pw, ph, 5, 0.2f, 0.78f, 0xFF1A1C22);
		ui.roundOutline(px, py, pw, ph, 5, panning ? Colors.alpha(ACCENT, 0.9f) : 0x30FFFFFF);
		PlaylistScreen.bannerDiscs(ui, p, px + 8, py + 8, 40);
		ui.text(ui.ellipsize(p.name, pw - 80), px + 62, py + 12, Ui.TEXT);
		ui.small(p.tracks.size() + (p.tracks.size() == 1 ? " track" : " tracks"), px + 62, py + 26, 0xFFD8DAE0);
		prevArt = bg;
		prevX = px;
		prevY = py;
		prevW = pw;
		prevH = ph;
		boolean own = p.bg != null;
		if (bg != null && own) {
			hits.add(new Ui.Hit(px, py, pw, ph, () -> {
				panning = true;
				panX = mx;
				panY = my;
			}, Component.literal("Drag to move the picture. Wheel or - / + to zoom"), false));
			int zx = px + pw - 4;
			if (!fr.isNone()) {
				zx -= 22;
				ui.pill(zx, py + 4, 22, 12, "Fit", 0xB0101116, Ui.TEXT, true, () -> p.setFraming(Framing.NONE), "Show the whole picture again");
				zx -= 2;
			}
			zx -= 13;
			ui.pill(zx, py + 4, 13, 12, "+", 0xB0101116, Ui.TEXT, fr.zoom() < Framing.MAX_ZOOM, () -> p.setFraming(p.framing().zoomed(1.25f)), "Zoom in");
			zx -= 15;
			ui.pill(zx, py + 4, 13, 12, "-", 0xB0101116, Ui.TEXT, fr.zoom() > 1f, () -> p.setFraming(p.framing().zoomed(1 / 1.25f)), "Zoom out");
		} else if (bg != null) {
			ui.small("Auto: the first track's landscape. Pick a picture below to frame it.", px + 62, py + ph - 14, Ui.TEXT_3);
		}

		int sx = x0 + 12, sw = w0 - 24, y = py + ph + 10;
		// background: Auto, then every picture
		ui.label("BACKGROUND", sx, y, Colors.lerp(ACCENT, 0xFFFFFFFF, 0.45f));
		y += 10;
		int tw = 54, th = 30, cx = sx;
		ArtCache.Art auto = p.tracks.isEmpty() ? Bg.forKey("custom") : Bg.forTrack(p.tracks.get(0));
		bgTile(ui, cx, y, tw, th, null, auto, "Auto: the first track's landscape");
		ui.small("Auto", cx + 4, y + th - 9, Ui.TEXT);
		cx += tw + 4;
		for (Backgrounds.Bg b : Backgrounds.ALL) {
			if (cx + tw > sx + sw) {
				cx = sx;
				y += th + 4;
			}
			bgTile(ui, cx, y, tw, th, b.key(), Bg.forKey(b.key()), b.label());
			cx += tw + 4;
		}
		y += th + 8;

		// disc: Auto (the tracks' own), then every vanilla disc
		ui.label("DISC", sx, y, Colors.lerp(ACCENT, 0xFFFFFFFF, 0.45f));
		y += 10;
		int cell = 22;
		cx = sx;
		discCell(ui, cx, y, cell, null);
		cx += cell + 2;
		for (String d : DiscArt.VANILLA) {
			if (cx + cell > sx + sw) {
				cx = sx;
				y += cell + 2;
			}
			discCell(ui, cx, y, cell, d);
			cx += cell + 2;
		}
		y += cell + 6;

		// label colour (only with a chosen disc)
		if (p.disc != null) {
			ui.label("LABEL COLOUR", sx, y, Colors.lerp(ACCENT, 0xFFFFFFFF, 0.45f));
			y += 10;
			cx = sx;
			int dot = 14;
			swatch(ui, cx, y, dot, 0, "The disc's own colours");
			cx += dot + 4;
			for (DyeColor c : DyeColor.values()) {
				if (cx + dot > sx + sw) {
					cx = sx;
					y += dot + 4;
				}
				swatch(ui, cx, y, dot, c.getTextureDiffuseColor() & 0xFFFFFF, c.getName());
				cx += dot + 4;
			}
		}

		int bw = this.font.width("Done") + 24;
		ui.pill(x0 + w0 - 12 - bw, bottom - 24, bw, 18, "Done", ACCENT, 0xFF101216, true, this::onClose, null);
		super.render(g, mx, my, delta);
		ui.tooltip();
		poll(mx, my);
	}

	private void bgTile(Ui ui, int x, int y, int w, int h, String key, ArtCache.Art a, String name) {
		boolean on = key == null ? p.bg == null : key.equals(p.bg), hov = ui.over(x, y, w, h);
		Bg.draw(ui, a, x, y, w, h, 4, 0f, hov || on ? 0f : 0.3f, 0xFF1A1C22);
		ui.roundOutline(x, y, w, h, 4, on ? ACCENT : hov ? 0x90FFFFFF : 0x30FFFFFF);
		if (on) ui.roundOutline(x - 1, y - 1, w + 2, h + 2, 5, Colors.alpha(ACCENT, 0.6f));
		hits.add(new Ui.Hit(x, y, w, h, () -> {
			if (key == null ? p.bg != null : !key.equals(p.bg)) p.setFraming(Framing.NONE); // a framing belongs to its picture
			p.bg = key;
		}, Component.literal(name), false));
	}

	private void discCell(Ui ui, int x, int y, int cell, String d) {
		boolean on = d == null ? p.disc == null : d.equals(p.disc), hov = ui.over(x, y, cell, cell);
		ui.round(x, y, cell, cell, 4, on ? Colors.alpha(ACCENT, 0.4f) : hov ? 0x30FFFFFF : 0x18FFFFFF);
		if (on) ui.roundOutline(x, y, cell, cell, 4, ACCENT);
		if (d == null) ui.small("Auto", x + (cell - ui.smallWidth("Auto")) / 2, y + 9, Ui.TEXT);
		else DiscArt.draw(ui, DiscArt.theme(d, p.tint), x + 3, y + 3, 16, true);
		hits.add(new Ui.Hit(x, y, cell, cell, () -> p.disc = d,
				Component.literal(d == null ? "Auto: its tracks' own discs" : CustomSongScreen.discName(d)), false));
	}

	private void swatch(Ui ui, int x, int y, int d, int rgb, String name) {
		boolean on = p.tint == rgb, hov = ui.over(x, y, d, d);
		if (on || hov) ui.circle(x + d / 2, y + d / 2, d + 4, on ? 0xFFFFFFFF : 0x60FFFFFF);
		if (rgb == 0) {
			ui.circle(x + d / 2, y + d / 2, d, 0xFF2A2C33);
			ui.icon(Ui.CROSS, x + (d - 6) / 2, y + (d - 6) / 2, Ui.TEXT_3);
		} else {
			ui.circle(x + d / 2, y + d / 2, d, 0xFF000000 | rgb);
		}
		hits.add(new Ui.Hit(x - 1, y - 1, d + 2, d + 2, () -> p.tint = rgb, Component.literal(name), false));
	}

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (p.bg != null && prevArt != null && v != 0 && x >= prevX && x < prevX + prevW && y >= prevY && y < prevY + prevH) {
			p.setFraming(p.framing().zoomed((float) Math.pow(1.15, Math.signum(v))));
			return true;
		}
		return super.mouseScrolled(x, y, h, v);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		return true; // the poll acts
	}

	private void poll(int mx, int my) {
		boolean down = PanelInput.leftDown();
		if (panning) {
			if (!down) panning = false;
			else if (prevArt != null && (mx != panX || my != panY)) {
				p.setFraming(p.framing().drag(mx - panX, my - panY, prevArt.width(), prevArt.height(), prevW, prevH));
				panX = mx;
				panY = my;
			}
		}
		if (down && !wasDown) Ui.click(hits, mx, my);
		wasDown = down;
	}
}
