package com.whysky17.nowplaying.gui;

import com.whysky17.nowplaying.logic.Backgrounds;
import com.whysky17.nowplaying.logic.CustomSongs;
import com.whysky17.nowplaying.logic.Framing;
import com.whysky17.nowplaying.media.ArtCache;
import com.whysky17.nowplaying.music.CustomLibrary;
import com.whysky17.nowplaying.music.MusicLibrary;

/**
 * The landscape behind a track: its category's panorama, or what a custom song chose (a panorama, or its video's
 * thumbnail). Pictures are still: drawn once into a rounded texture the size of the box, never panned or animated.
 */
final class Bg {
	private Bg() {}

	/** The picture for a track id: {@code null} while it loads. */
	static ArtCache.Art forTrack(String trackId) {
		CustomSongs.Song c = CustomLibrary.songs().byTrack(trackId);
		if (c != null) return forSong(c);
		var n = MusicLibrary.name(trackId == null ? "minecraft:music/game/sweden" : trackId);
		return forKey(Backgrounds.forCategory(n.category()));
	}

	static ArtCache.Art forSong(CustomSongs.Song c) {
		if ("video".equals(c.bg) && c.art) {
			ArtCache.Art a = ArtCache.get(CustomLibrary.art(c.id).toString());
			if (a != null && a.argb() != null) return a;
		}
		return forKey(Backgrounds.exists(c.bg) ? c.bg : "custom");
	}

	/** A playlist's picture: the one it chose, else its first track's landscape. */
	static ArtCache.Art forPlaylist(com.whysky17.nowplaying.logic.Playlists.Playlist p) {
		if (p.bg != null) return forKey(p.bg);
		return p.tracks.isEmpty() ? forKey("custom") : forTrack(p.tracks.get(0));
	}

	static Framing framing(com.whysky17.nowplaying.logic.Playlists.Playlist p) {
		return p.bg != null ? p.framing() : p.tracks.isEmpty() ? Framing.NONE : framing(p.tracks.get(0));
	}

	/** How a track's picture is framed: a custom song's own choice, else the whole picture. */
	static Framing framing(String trackId) {
		CustomSongs.Song c = trackId == null ? null : CustomLibrary.songs().byTrack(trackId);
		return c != null ? c.framing() : Framing.NONE;
	}

	static ArtCache.Art forKey(String key) {
		ArtCache.Art a = ArtCache.resource(Backgrounds.resource(key));
		return a != null && a.argb() != null ? a : null;
	}

	/** Key used to cache the picture's rounded texture. */
	private static String key(ArtCache.Art a) {
		return "bg" + a.id().getPath();
	}

	/**
	 * The picture filling a rounded box, then a dark fade from {@code topDim} at the top to {@code bottomDim} at the
	 * bottom (0 = none, 1 = black) so text on it reads. Falls back to {@code fallback} while the picture loads.
	 */
	static void draw(Ui ui, ArtCache.Art a, int x, int y, int w, int h, float r, float topDim, float bottomDim, int fallback) {
		draw(ui, a, Framing.NONE, x, y, w, h, r, topDim, bottomDim, fallback);
	}

	static void draw(Ui ui, ArtCache.Art a, Framing fr, int x, int y, int w, int h, float r, float topDim, float bottomDim, int fallback) {
		if (w <= 0 || h <= 0 || ui.alpha < 0.01f) return;
		if (a == null) {
			ui.round(x, y, w, h, r, fallback);
			return;
		}
		Gfx.draw(ui.g, Gfx.picture(key(a), a.argb(), a.width(), a.height(), w, h, r, fr), x, y, w, h, ui.a(0xFFFFFFFF));
		if (topDim > 0 || bottomDim > 0) Gfx.draw(ui.g, Gfx.fade(w, h, r, topDim, bottomDim), x, y, w, h, ui.a(0xFF07080B));
	}

	/** A card (shadow, picture, fade, hairline rim) instead of the blurred backdrop. */
	static void card(Ui ui, ArtCache.Art a, int x, int y, int w, int h, float topDim, float bottomDim, int accent) {
		card(ui, a, Framing.NONE, x, y, w, h, topDim, bottomDim, accent);
	}

	static void card(Ui ui, ArtCache.Art a, Framing fr, int x, int y, int w, int h, float topDim, float bottomDim, int accent) {
		ui.shadow(x, y, w, h, Ui.CARD_R, 6, 0x90000000);
		if (a == null) {
			ui.card(x, y, w, h, accent);
			return;
		}
		draw(ui, a, fr, x, y, w, h, Ui.CARD_R, topDim, bottomDim, 0xFF111217);
		ui.roundOutline(x, y, w, h, Ui.CARD_R, 0x2EFFFFFF);
	}
}
