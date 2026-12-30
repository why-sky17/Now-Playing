package com.whysky17.nowplaying.gui;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.whysky17.nowplaying.logic.Colors;
import com.whysky17.nowplaying.logic.NpConfig;
import com.whysky17.nowplaying.logic.Playlists;
import com.whysky17.nowplaying.logic.TimeFmt;
import com.whysky17.nowplaying.logic.TrackNames;
import com.whysky17.nowplaying.mixin.ContainerScreenAccessor;
import com.whysky17.nowplaying.music.McMusic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public final class Panel {
	private Panel() {}

	public static final int MC_H = 120, MAX_W = 176, MIN_W = 128, INV_GAP = 22;
	static final int PAD = 10;

	private static List<Ui.Hit> hits = Ui.newHits();
	private static final java.util.List<int[]> rects = new java.util.ArrayList<>();
	private static Screen animFor;
	private static long openedAt;

	// the record keeps turning from where it was when paused
	private static double discAngle;
	private static long discFrame;

	public static boolean applies(Screen s) {
		if (!NpConfig.enabled || !NpConfig.showMinecraft) return false;
		if (s instanceof InventoryScreen) return true;
		return s instanceof CreativeModeInventoryScreen && NpConfig.inCreative;
	}

	public static void opened(Screen s) {
		if (animFor != s) {
			animFor = s;
			openedAt = System.currentTimeMillis();
		}
	}

	public static void closed(Screen s) {
		if (animFor == s) animFor = null;
	}

	// ------------------------------------------------------------------ layout

	/** {x, y, w} of the panel, or null when there is no room beside the inventory. */
	static int[] layout(Screen screen, int totalH) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		int right = acc.nowplaying$left() + acc.nowplaying$width();
		// a clear gap from the inventory (less when space is short), centred on it vertically
		int free = screen.width - right - 8;
		int gap = Math.max(8, Math.min(INV_GAP, free - MIN_W));
		int avail = free - gap;
		if (avail < MIN_W) return null;
		int w = Math.min(MAX_W, avail);
		int y = acc.nowplaying$top() + acc.nowplaying$height() / 2 - totalH / 2;
		y = Math.max(8, Math.min(y, screen.height - 8 - totalH));
		return new int[] {right + gap, y, w};
	}

	public static void render(Screen screen, GuiGraphics g, int mx, int my) {
		hits = Ui.newHits();
		rects.clear();
		mcVolY = Integer.MIN_VALUE;
		if (!applies(screen) || !(screen instanceof AbstractContainerScreen<?>)) return;
		int[] l = layout(screen, MC_H);
		if (l == null) return;
		Ui ui = new Ui(g, screen.getFont(), mx, my, hits);
		long since = System.currentTimeMillis() - openedAt;
		int x = l[0], y = l[1], w = l[2];
		withAnim(ui, since, 0, () -> minecraftCard(ui, x + slide(since, 0), y, w));
		rects.add(new int[] {x, y, w, MC_H});
		ui.alpha = 1f;
		ui.tooltip();
		PanelInput.poll(mx, my);
	}

	private static void withAnim(Ui ui, long since, int index, Runnable draw) {
		ui.alpha = (float) Ui.ease((since - index * 80) / 280.0);
		if (ui.alpha <= 0.01f) return;
		draw.run();
	}

	private static int slide(long since, int index) {
		double t = Math.max(0, Math.min(1, (since - index * 80) / 360.0));
		double e = 1 - Math.pow(1 - t, 3);
		return (int) Math.round((1 - e) * 16);
	}

	/** Whether (mx, my) is on a card drawn this frame. */
	public static boolean inside(double mx, double my) {
		for (int[] r : rects) if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) return true;
		return false;
	}

	/** A slider is being dragged. */
	public static boolean dragging() {
		return mcDragging || SeekDrag.active();
	}

	/** A click inside a card never reaches the inventory (it would drop a carried stack there). */
	public static boolean click(double mx, double my, int button) {
		for (int[] r : rects) {
			if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
				if (button == 0) Ui.click(hits, mx, my);
				return true;
			}
		}
		return false;
	}

	// ------------------------------------------------------------------ shared pieces

	/** Header: a small coloured glyph, a spaced-out label, and something on the right (drawn by the caller). */
	private static void header(Ui ui, int x, int y, Icon glyph, int glyphColor, String label, int labelColor) {
		if (glyph != null) ui.icon(glyph.size(6, 6), x + PAD, y + 8, glyphColor);
		else ui.circle(x + PAD + 2, y + 11, 5, glyphColor);
		ui.label(label, x + PAD + 9, y + 9, labelColor);
	}

	/** The Minecraft track's seek line: press anywhere on it and drag; it jumps on release. */
	private static void mcTimeline(Ui ui, int x, int y, int w, boolean playing, long el, long dur, int accent) {
		int bx = x + PAD, bw = w - 2 * PAD;
		boolean can = playing && dur > 0;
		boolean hot = can && (SeekDrag.active() || ui.over(bx, y - 3, bw, 8));
		ui.slider(bx, y, bw, can ? SeekDrag.shown(TimeFmt.fraction(el, dur)) : 0f, accent, hot, can);
		if (can) {
			if (hot) ui.g.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.POINTING_HAND);
			ui.hits.add(new Ui.Hit(bx, y - 3, bw, 8, () -> SeekDrag.begin(bx, bw, dur, ui.mx), Component.literal("Drag to jump anywhere (skips a long quiet intro too)"), true));
		}
		if (playing) ui.small(TimeFmt.clock(el), bx, y + 5, Ui.TEXT_2);
		if (playing && dur > 0) {
			String d = TimeFmt.clock(dur);
			ui.small(d, x + w - PAD - ui.smallWidth(d), y + 5, Ui.TEXT_2);
		}
	}

	// ------------------------------------------------------------------ Minecraft card

	private static final Map<String, Integer> CATEGORY_ACCENT = Map.of(
			"Overworld", 0xFF5FD08A, "Creative", 0xFF4FD3E0, "Underwater", 0xFF4A90FF, "Nether", 0xFFFF6A3D,
			"The End", 0xFFB78CFF, "Menu", 0xFFFFC857, "Disc", 0xFFFFA94D, "Custom", 0xFFFF7EB6, "Music", 0xFF5FD08A);

	static int accentOf(String category) {
		return CATEGORY_ACCENT.getOrDefault(category, 0xFF5FD08A);
	}

	private static void minecraftCard(Ui ui, int x, int y, int w) {
		boolean playing = McMusic.playing();
		boolean paused = McMusic.paused();
		TrackNames.Name n = McMusic.name();
		String category = n != null ? n.category() : "Overworld";
		int accent = CATEGORY_ACCENT.getOrDefault(category, 0xFF5FD08A);
		// the landscape the music belongs to, still, darkened so the text reads
		String bgTrack = McMusic.trackId();
		Bg.card(ui, playing && bgTrack != null ? Bg.forTrack(bgTrack) : Bg.forKey(com.whysky17.nowplaying.logic.Backgrounds.forCategory(category)), playing ? Bg.framing(bgTrack) : com.whysky17.nowplaying.logic.Framing.NONE, x, y, w, MC_H, 0.5f, 0.86f, accent);

		// header: MINECRAFT · where the music comes from (or the playing playlist)
		Playlists.Playlist pl = McMusic.activePlaylist();
		// a playing playlist says so up front: PLAYLIST and its name, not MINECRAFT
		header(ui, x, y, pl != null ? Ui.LIST : Ui.NOTE, accent, pl != null ? "PLAYLIST" : "MINECRAFT", Colors.lerp(accent, 0xFFFFFFFF, 0.45f));
		modePill(ui, x + w - PAD, y, w - 2 * PAD - 70, pl, accent);

		// the record: a vanilla music disc on a tile, like an album cover
		int dsz = 48, dx = x + PAD, dy = y + 20;
		discTile(ui, dx, dy, dsz, McMusic.trackId(), accent, playing, paused);

		// text
		int tx = x + PAD + dsz + 10, tw = w - (tx - x) - PAD;
		if (playing) {
			// the star: favourite this track (favourites-only mode plays just these)
			String id = McMusic.trackId();
			boolean fav = McMusic.isFavourite(id);
			ui.iconButton(x + w - PAD - 13, y + 21, 16, 14, fav ? Ui.STAR : Ui.STAR_OUTLINE, id != null, fav, FAV_GOLD, () -> {
				McMusic.toggleFavourite(id);
				mcFlash(McMusic.isFavourite(id) ? "Added to favourites" : "Taken out of favourites");
			}, fav ? "A favourite (click to unstar)" : "Favourite this track");
			ui.marquee(n.title(), tx, y + 25, tw - 16, Ui.TEXT, false, 1);
			ui.marquee(n.artist(), tx, y + 37, tw, Ui.TEXT_2, false, 2);
			boolean favMode = McMusic.playlists().favouritesDrive();
			String sub = System.currentTimeMillis() < mcMsgUntil ? mcMsg : paused ? "Paused" + (pl != null ? " · " + position(pl) : "") : pl != null ? position(pl) + " · " + pl.mode().label : NpConfig.mcRepeat ? "On repeat"
					: favMode ? "Favourites · shuffled" : category;
			if (sub != null) ui.small(ui.ellipsizeSmall(sub, tw), tx, y + 50, paused || System.currentTimeMillis() < mcMsgUntil ? FAV_GOLD : Colors.lerp(accent, 0xFFFFFFFF, 0.3f));
			if (pl != null) upNext(ui, pl, tx, y + 61, tw);
		} else {
			ui.text(ui.ellipsize("Between tracks", tw), tx, y + 25, Ui.TEXT);
			int next = McMusic.ticksToNext();
			String sub = McMusic.musicMuted() ? "Music volume is off"
					: McMusic.repeating() ? "Starting it again…"
					: pl != null ? "Next from " + pl.name + "…"
					: McMusic.playlists().favouritesDrive() ? "Next favourite in a moment"
					: NpConfig.gapless ? "Next track in a moment"
					: next > 0 ? "Next track in " + TimeFmt.ticksApprox(next) : "Quiet for now";
			ui.small(ui.ellipsizeSmall(sub, tw), tx, y + 38, Ui.TEXT_3);
		}

		// seek line: drag the knob, the track jumps there on release (it restarts the stream at that point)
		long dur = McMusic.durationMs(), el = SeekDrag.shownMs(McMusic.elapsedMs());
		mcTimeline(ui, x, y + 78, w, playing, el, dur, accent);

		// controls: playlists · previous · play/pause · next · repeat
		int cx = x + w / 2, cy = y + 96;
		boolean hasList = pl != null && !pl.tracks.isEmpty();
		boolean canPrev = hasList || McMusic.playlists().favouritesDrive();
		ui.iconButton(x + PAD - 3, cy - 8, 16, 16, Ui.LIST, true, hasList, accent, Panel::openPlaylists,
				"Browse all music: favourites, every category, search, playlists");
		ui.iconButton(cx - 34, cy - 8, 16, 16, Ui.PREV, canPrev, McMusic::previous, hasList ? "Previous in " + pl.name : canPrev ? "Previous favourite" : "Previous: in a playlist or favourites mode");
		ui.mainButton(cx - 10, cy - 10, 20, playing && !paused ? Ui.PAUSE : Ui.PLAY, accent, true, () -> {
			if (playing) McMusic.togglePause();
			else McMusic.skip();
		}, playing ? (paused ? "Resume" : "Pause") : "Play a track now");
		ui.iconButton(cx + 18, cy - 8, 16, 16, Ui.NEXT, true, McMusic::skip, "Skip to the next track");
		boolean rep = NpConfig.mcRepeat;
		ui.iconButton(x + w - PAD - 13, cy - 8, 16, 16, Ui.REPEAT_ONE, true, rep, accent, () -> McMusic.setRepeat(!rep),
				rep ? "Repeat this track: on (click to turn off; skip still moves on)" : "Repeat this track: when it ends it starts again");

		mcVolumeRow(ui, x, y + 111, w, accent);
	}

	/** "Track 3 of 12" in the playing playlist (the track that plays now, else where the queue stands). */
	static String position(Playlists.Playlist pl) {
		int i = index(pl);
		return i >= 0 ? "Track " + (i + 1) + " of " + pl.tracks.size() : pl.tracks.size() + " tracks";
	}

	private static int index(Playlists.Playlist pl) {
		int i = pl.tracks.indexOf(McMusic.trackId());
		return i >= 0 ? i : pl.tracks.indexOf(McMusic.playlistTrack());
	}

	/** What the playlist plays after this one: the next row (loop), this one again (repeat one), or "shuffled". */
	private static void upNext(Ui ui, Playlists.Playlist pl, int x, int y, int w) {
		int i = index(pl);
		String next;
		if (NpConfig.mcRepeat || pl.mode() == com.whysky17.nowplaying.logic.PlayQueue.Mode.REPEAT_ONE) next = "this one again";
		else if (pl.mode() == com.whysky17.nowplaying.logic.PlayQueue.Mode.SHUFFLE) next = "a shuffled pick";
		else if (i < 0 || pl.tracks.isEmpty()) return;
		else {
			String n = null;
			for (int k = 1; k <= pl.tracks.size() && n == null; k++) {
				String t = pl.tracks.get((i + k) % pl.tracks.size());
				if (!pl.isOff(t)) n = t;
			}
			if (n == null) return;
			next = com.whysky17.nowplaying.music.MusicLibrary.name(n).title();
		}
		ui.small(ui.ellipsizeSmall("Next: " + next, w), x, y, Ui.TEXT_3);
	}

	static final int FAV_GOLD = 0xFFFFC857;
	private static String mcMsg;
	private static long mcMsgUntil;

	static void mcFlash(String msg) {
		mcMsg = msg;
		mcMsgUntil = System.currentTimeMillis() + 2000;
	}

	/**
	 * Where the music comes from, at the header's right edge ({@code right}): CLASSIC (the game picks), ★ FAVOURITES
	 * (only starred tracks, shuffled), or the playing playlist's name. Click: classic ↔ favourites; from a playlist, back
	 * to the mode it interrupted.
	 */
	static void modePill(Ui ui, int right, int y, int maxW, Playlists.Playlist pl, int accent) {
		Playlists data = McMusic.playlists();
		Playlists.MusicMode mode = data.mode();
		boolean fav = pl == null && mode == Playlists.MusicMode.FAVOURITES;
		String label = pl != null ? ui.ellipsizeSmall(pl.name.toUpperCase(Locale.ROOT), maxW - 14) : mode.label.toUpperCase(Locale.ROOT);
		int iw = fav ? 7 : 0;
		int pw = ui.smallWidth(label) + 8 + iw, ph = 10, px = right - pw, py = y + 5;
		boolean hov = ui.over(px, py, pw, ph);
		int fill = fav ? Colors.lerp(FAV_GOLD, 0xFFFFFFFF, hov ? 0.3f : 0.1f) : pl != null ? Colors.lerp(accent, 0xFFFFFFFF, hov ? 0.35f : 0.2f) : hov ? 0x50FFFFFF : 0x26FFFFFF;
		ui.round(px, py, pw, ph, ph / 2f, fill);
		if (!fav && pl == null) ui.roundOutline(px, py, pw, ph, ph / 2f, 0x30FFFFFF);
		if (fav) ui.icon(Ui.STAR.size(5, 5), px + 4, py + 2, 0xFF2A1C00);
		ui.small(label, px + 4 + iw, py + 3, fav || pl != null ? 0xFF101216 : Ui.TEXT);
		if (hov) ui.g.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.POINTING_HAND);
		String tip = pl != null ? "Playing the playlist " + pl.name + ". Click: back to " + mode.label
				: fav ? "Favourites only: just your starred tracks, shuffled. Click: Classic"
				: "Classic: the game picks, without the long silences. Click: favourites only (" + data.favourites.size() + " starred)";
		ui.hits.add(new Ui.Hit(px, py, pw, ph, () -> {
			if (pl != null) {
				McMusic.setMode(mode);
				mcFlash(mode.label);
			} else if (mode == Playlists.MusicMode.CLASSIC && data.favourites.isEmpty()) {
				mcFlash("Star a track first (★ by the title)");
			} else {
				Playlists.MusicMode next = mode == Playlists.MusicMode.CLASSIC ? Playlists.MusicMode.FAVOURITES : Playlists.MusicMode.CLASSIC;
				McMusic.setMode(next);
				mcFlash(next == Playlists.MusicMode.FAVOURITES ? "Favourites only" : "Classic");
			}
		}, Component.literal(tip), false));
	}

	/** The Minecraft card's cover: an accent tile with a vanilla music disc on it, and a little equalizer while it plays. */
	static void discTile(Ui ui, int x, int y, int s, String trackId, int accent, boolean playing, boolean paused) {
		ui.shadow(x, y, s, s, 4, 4, 0x80000000);
		Gfx.draw(ui.g, Gfx.roundRectShade(s, s, 4, 1f, 0.5f), x, y, s, s, ui.a(Colors.lerp(0xFF111217, accent, 0.5f)));
		ui.roundOutline(x, y, s, s, 4, 0x26FFFFFF);
		DiscArt.Disc d = DiscArt.get(trackId, accent);
		int ds = 32; // 2 GUI units per pixel of a 16 px disc: crisp, never smeared
		if (d != null && ui.alpha > 0.02f) {
			ui.g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, d.id(), x + (s - ds) / 2, y + (s - ds) / 2, 0f, 0f, ds, ds,
					d.w(), d.h(), d.w(), d.h(), ui.a(playing ? 0xFFFFFFFF : 0xFF7C7C80));
		}
		if (playing && !paused) {
			long t = System.currentTimeMillis();
			for (int b = 0; b < 3; b++) {
				int h = 2 + (int) Math.round(2.5 + 2.5 * Math.sin(t / (140.0 + b * 50) + b * 1.9));
				ui.round(x + s - 11 + b * 3, y + s - 4 - h, 2, h, 1, 0xE0FFFFFF);
			}
		}
	}

	// ------------------------------------------------------------------ Minecraft music volume

	private static int mcVolX, mcVolW, mcVolY = Integer.MIN_VALUE, mcBeforeMute = 50;
	private static boolean mcDragging;

	private static net.minecraft.client.OptionInstance<Double> musicOption() {
		return Minecraft.getInstance().options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MUSIC);
	}

	private static int mcPercent() {
		return (int) Math.round(musicOption().get() * 100);
	}

	/** Moves vanilla's own Music slider (Options → Music & Sounds → Music), 0-100%. */
	private static void setMc(int percent, boolean save) {
		musicOption().set(Math.max(0, Math.min(100, percent)) / 100.0);
		if (save) Minecraft.getInstance().options.save();
	}

	private static void mcVolumeRow(Ui ui, int x, int vy, int w, int accent) {
		int pct = mcPercent();
		String tip = "Minecraft's Music volume (the same slider as Options → Music & Sounds → Music)";
		ui.iconButton(x + PAD - 3, vy - 6, 14, 12, pct <= 0 ? Ui.SPEAKER_OFF : Ui.SPEAKER, true, () -> {
			if (mcPercent() > 0) {
				mcBeforeMute = mcPercent();
				setMc(0, true);
			} else {
				setMc(mcBeforeMute > 0 ? mcBeforeMute : 50, true);
			}
		}, pct > 0 ? "Mute Minecraft's music" : "Music back to " + (mcBeforeMute > 0 ? mcBeforeMute : 50) + "%");
		int bx = x + PAD + 16, bw = w - 2 * PAD - 16 - 22;
		boolean hot = mcDragging || ui.over(bx - 3, vy - 4, bw + 6, 8);
		ui.slider(bx, vy - 1, bw, pct / 100f, Colors.lerp(accent, 0xFFFFFFFF, 0.15f), hot, true);
		if (hot) ui.g.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.POINTING_HAND);
		ui.hits.add(new Ui.Hit(bx - 3, vy - 4, bw + 6, 8, () -> {
			mcDragging = true;
			setMc((int) Math.round(Math.max(0, Math.min(1, (ui.mx - bx) / (double) bw)) * 100), false);
		}, Component.literal(tip + " · drag or scroll"), true));
		String p = pct + "%";
		ui.small(p, x + w - PAD - ui.smallWidth(p), vy - 2, Ui.TEXT_2);
		mcVolX = bx;
		mcVolW = bw;
		mcVolY = vy;
	}

	/** A vinyl record: grooves, a coloured label, a spindle hole and a highlight that shows it turning. */
	static void vinyl(Ui ui, int cx, int cy, int d, int accent, double angle, boolean lit) {
		ui.circle(cx, cy + 1, d + 2, 0x60000000);
		ui.circle(cx, cy, d, 0xFF0C0C0F);
		for (int i = 0; i < 3; i++) {
			int gd = d - 4 - i * 5;
			Gfx.Tex groove = Gfx.ring(gd, 1f / Gfx.scale());
			Gfx.draw(ui.g, groove, cx - gd / 2, cy - gd / 2, gd, gd, ui.a(0x1CFFFFFF));
		}
		// sheen: two faint wedges either side of the centre, turning with the record
		for (int k = 0; k < 2; k++) {
			double a = angle + k * Math.PI;
			int sx = cx + (int) Math.round(Math.cos(a) * d * 0.3), sy = cy + (int) Math.round(Math.sin(a) * d * 0.3);
			ui.circle(sx, sy, Math.max(4, d / 5), 0x0EFFFFFF);
		}
		int ld = Math.max(6, d * 9 / 25);
		ui.circle(cx, cy, ld, lit ? accent : Colors.lerp(accent, 0xFF202228, 0.55f));
		ui.circle(cx, cy, Math.max(2, ld / 3), Colors.alpha(Colors.lerp(accent, 0xFF000000, 0.35f), 1f));
		ui.circle(cx, cy, 2, 0xFF0C0C0F);
		int ox = cx + (int) Math.round(Math.cos(angle) * ld * 0.32), oy = cy + (int) Math.round(Math.sin(angle) * ld * 0.32);
		ui.circle(ox, oy, 2, 0xB0FFFFFF);
	}

	private static final Map<String, Item> DISCS = new HashMap<>();
	private static final Item[] ANY_DISC;
	static {
		DISCS.put("13", Items.MUSIC_DISC_13);
		DISCS.put("cat", Items.MUSIC_DISC_CAT);
		DISCS.put("blocks", Items.MUSIC_DISC_BLOCKS);
		DISCS.put("chirp", Items.MUSIC_DISC_CHIRP);
		DISCS.put("far", Items.MUSIC_DISC_FAR);
		DISCS.put("mall", Items.MUSIC_DISC_MALL);
		DISCS.put("mellohi", Items.MUSIC_DISC_MELLOHI);
		DISCS.put("stal", Items.MUSIC_DISC_STAL);
		DISCS.put("strad", Items.MUSIC_DISC_STRAD);
		DISCS.put("ward", Items.MUSIC_DISC_WARD);
		DISCS.put("11", Items.MUSIC_DISC_11);
		DISCS.put("wait", Items.MUSIC_DISC_WAIT);
		DISCS.put("otherside", Items.MUSIC_DISC_OTHERSIDE);
		DISCS.put("relic", Items.MUSIC_DISC_RELIC);
		DISCS.put("5", Items.MUSIC_DISC_5);
		DISCS.put("pigstep", Items.MUSIC_DISC_PIGSTEP);
		DISCS.put("precipice", Items.MUSIC_DISC_PRECIPICE);
		DISCS.put("creator", Items.MUSIC_DISC_CREATOR);
		DISCS.put("creator_music_box", Items.MUSIC_DISC_CREATOR_MUSIC_BOX);
		DISCS.put("tears", Items.MUSIC_DISC_TEARS);
		DISCS.put("lava_chicken", Items.MUSIC_DISC_LAVA_CHICKEN);
		ANY_DISC = new Item[] {Items.MUSIC_DISC_CAT, Items.MUSIC_DISC_BLOCKS, Items.MUSIC_DISC_CHIRP, Items.MUSIC_DISC_FAR,
				Items.MUSIC_DISC_MALL, Items.MUSIC_DISC_MELLOHI, Items.MUSIC_DISC_STAL, Items.MUSIC_DISC_STRAD, Items.MUSIC_DISC_WAIT,
				Items.MUSIC_DISC_OTHERSIDE, Items.MUSIC_DISC_RELIC, Items.MUSIC_DISC_PIGSTEP, Items.MUSIC_DISC_PRECIPICE, Items.MUSIC_DISC_CREATOR};
	}

	/** A disc's own item for disc tracks; for the rest a disc picked by the file name, so each track keeps its look. */
	public static Item disc(String trackId) {
		if (trackId == null) return Items.MUSIC_DISC_13;
		String file = trackId.substring(trackId.lastIndexOf('/') + 1);
		if (trackId.contains(":records/")) {
			Item d = DISCS.get(file);
			if (d != null) return d;
		}
		return ANY_DISC[Math.floorMod(file.hashCode(), ANY_DISC.length)];
	}

	/** The colour a track's record label gets: from its category, varied a little per file so rows don't all match. */
	static int trackColor(TrackNames.Name n, String id) {
		com.whysky17.nowplaying.logic.CustomSongs.Song c = com.whysky17.nowplaying.music.CustomLibrary.songs().byTrack(id);
		if (c != null && c.tint != 0) return 0xFF000000 | c.tint;
		int base = CATEGORY_ACCENT.getOrDefault(n == null ? "Music" : n.category(), 0xFF5FD08A);
		float[] hsv = Colors.rgbToHsv((base >> 16) & 255, (base >> 8) & 255, base & 255);
		float shift = ((Math.floorMod(id == null ? 0 : id.hashCode(), 9)) - 4) * 0.012f;
		return 0xFF000000 | Colors.hsvToRgb((hsv[0] + shift + 1f) % 1f, hsv[1], hsv[2]);
	}

	static void openPlaylists() {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new PlaylistScreen(mc.screen));
	}


	/** Mouse moved with the button held: follows the slider while it is being dragged. */
	public static boolean drag(double mx, double my) {
		if (SeekDrag.active()) {
			SeekDrag.move(mx);
			return true;
		}
		if (mcDragging) {
			if (mcVolW > 0) setMc((int) Math.round(Math.max(0, Math.min(1, (mx - mcVolX) / mcVolW)) * 100), false);
			return true;
		}
		return false;
	}

	public static boolean release() {
		if (SeekDrag.release()) return true;
		if (mcDragging) {
			mcDragging = false;
			Minecraft.getInstance().options.save();
			return true;
		}
		return false;
	}

	/** The wheel over the volume row moves it 5% a notch. */
	public static boolean scroll(double mx, double my, double v) {
		if (mcVolY != Integer.MIN_VALUE && v != 0 && mx >= mcVolX - 18 && mx <= mcVolX + mcVolW + 26 && my >= mcVolY - 7 && my <= mcVolY + 7) {
			setMc(mcPercent() + (v > 0 ? 5 : -5), true);
			return true;
		}
		return false;
	}
}
