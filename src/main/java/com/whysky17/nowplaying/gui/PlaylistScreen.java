package com.whysky17.nowplaying.gui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.whysky17.nowplaying.logic.Colors;
import com.whysky17.nowplaying.logic.CustomSongs;
import com.whysky17.nowplaying.logic.NpConfig;
import com.whysky17.nowplaying.logic.PlayQueue;
import com.whysky17.nowplaying.logic.Playlists;
import com.whysky17.nowplaying.logic.TimeFmt;
import com.whysky17.nowplaying.logic.TrackNames;
import com.whysky17.nowplaying.media.ArtCache;
import com.whysky17.nowplaying.music.CustomLibrary;
import com.whysky17.nowplaying.music.McMusic;
import com.whysky17.nowplaying.music.MusicLibrary;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The Music screen. Left: every track the game has, plus your own songs, each on a vanilla disc over the landscape it
 * belongs to; filter chips with an item for each place, search, ★ favourite, ▶ play, + add (or drag a track onto a
 * playlist). Right: playlists, the selected one under a banner of its own music's landscape, drag rows to reorder.
 * Bottom: what plays now, with a seek line you can drag. Lists glide (ease-out) rather than step.
 *
 * Input is polled every frame by PanelInput.
 */
public final class PlaylistScreen extends Screen {
	private static final int ACCENT = 0xFF6BD66F, ROW = 24, TROW = 22, CHIP_H = 16;
	private static int selected;
	private static String query = "";
	private static String filter = "All";

	/** The filter chips: label → the item drawn on it. */
	private static final Map<String, ItemStack> FILTERS = new LinkedHashMap<>();
	static {
		FILTERS.put("All", new ItemStack(Items.NOTE_BLOCK));
		FILTERS.put("Favourites", new ItemStack(Items.NETHER_STAR));
		FILTERS.put("Overworld", new ItemStack(Items.GRASS_BLOCK));
		FILTERS.put("Creative", new ItemStack(Items.COMMAND_BLOCK));
		FILTERS.put("Underwater", new ItemStack(Items.HEART_OF_THE_SEA));
		FILTERS.put("Nether", new ItemStack(Items.LAVA_BUCKET));
		FILTERS.put("The End", new ItemStack(Items.ENDER_EYE));
		FILTERS.put("Menu", new ItemStack(Items.PAINTING));
		FILTERS.put("Disc", new ItemStack(Items.JUKEBOX));
		FILTERS.put("Custom", new ItemStack(Items.NAME_TAG));
	}

	private final Screen parent;
	private EditBox search, name;
	private List<Ui.Hit> hits = Ui.newHits();
	private final Smooth lib = new Smooth(), list = new Smooth();
	private int libTop, libBottom, listTop, listBottom, libX, libW, listX, listW, colX, colW;
	private int libContent, listContent;
	private long deleteArmedUntil;
	private String flash;
	private long flashUntil;

	// input (polled)
	private boolean wasDown;
	private int lastMx;
	private int dragBar; // 1 library, 2 playlist: a held scrollbar
	/** A press on a row that may turn into a drag: a library track (add to a playlist) or a playlist row (reorder). */
	private String pressTrack;
	private int pressIndex = -1, pressX, pressY;
	private boolean dragging;

	public PlaylistScreen(Screen parent) {
		super(Component.literal("Music"));
		this.parent = parent;
	}

	private Playlists data() {
		return McMusic.playlists();
	}

	private Playlists.Playlist sel() {
		List<Playlists.Playlist> l = data().lists;
		if (l.isEmpty()) return null;
		selected = Math.max(0, Math.min(selected, l.size() - 1));
		return l.get(selected);
	}

	@Override
	protected void init() {
		wasDown = PanelInput.leftDown(); // the click that opened this screen is still held: not a press here
		int cw = Math.min(this.width - 24, 720), m = (this.width - cw) / 2, mid = m + cw * 11 / 20;
		colX = m;
		colW = cw;
		libX = m;
		libW = mid - m - 4;
		listX = mid + 4;
		listW = m + cw - listX;

		search = new EditBox(this.font, libX + 20, 47, libW - 28, 12, Component.literal("Search"));
		search.setBordered(false);
		search.setMaxLength(60);
		search.setHint(Component.literal("Search all music…"));
		search.setValue(query);
		search.setResponder(s -> {
			query = s;
			lib.reset();
		});
		addRenderableWidget(search);

		name = new EditBox(this.font, listX + 10, 0, listW - 20, 12, Component.literal("Name"));
		name.setBordered(false);
		name.setMaxLength(40);
		name.setTextColor(0xFFFFFFFF);
		name.setResponder(s -> {
			Playlists.Playlist p = sel();
			if (p != null && !s.isBlank() && !s.strip().equals(p.name)) {
				data().rename(p, s);
				McMusic.savePlaylists();
			}
		});
		addRenderableWidget(name);
		syncName();
		setInitialFocus(search);
	}

	private void syncName() {
		Playlists.Playlist p = sel();
		name.visible = p != null;
		if (p != null && !name.getValue().strip().equals(p.name)) name.setValue(p.name);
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
	public void onFilesDrop(List<java.nio.file.Path> files) {
		for (java.nio.file.Path f : files) {
			if (CustomSongs.looksLikeAudio(f.getFileName().toString())) {
				this.minecraft.setScreen(new CustomSongScreen(this, null, f));
				return;
			}
		}
		say("Drop an audio file (mp3, ogg, wav, flac, m4a…)");
	}

	private void say(String s) {
		flash = s;
		flashUntil = System.currentTimeMillis() + 2500;
	}

	// ------------------------------------------------------------------ drawing

	@Override
	public void render(GuiGraphics g, int mx, int my, float delta) {
		hits = Ui.newHits();
		Ui ui = new Ui(g, this.font, mx, my, hits);

		// title row, and the way in for your own songs
		ui.icon(Ui.NOTE.size(9, 9), colX + 2, 10, ACCENT);
		ui.text("Music", colX + 15, 11, Ui.TEXT);
		boolean flashing = System.currentTimeMillis() < flashUntil;
		ui.small(flashing ? flash : "★ favourite · ▶ play now · + or drag onto a playlist", colX + 19 + this.font.width("Music"), 12,
				flashing ? Panel.FAV_GOLD : Ui.TEXT_3);
		int aw = this.font.width("Add your own song") + 26;
		ui.pill(colX + colW - aw, 6, aw, 16, "", Colors.lerp(Panel.accentOf("Custom"), 0xFF000000, 0.15f), 0xFF101216, true,
				() -> this.minecraft.setScreen(new CustomSongScreen(this, null, null)), "Import a local Ogg Vorbis file, give it a name and a disc");
		ui.icon(Ui.PLUS, colX + colW - aw + 8, 11, 0xFF101216);
		ui.text("Add your own song", colX + colW - aw + 18, 10, 0xFF101216);

		int top = 28, bottom = this.height - 54;
		library(ui, top, bottom);
		playlists(ui, top, bottom);
		nowPlayingBar(ui, colX, this.height - 46, colW, 40);

		super.render(g, mx, my, delta); // the text boxes, over their fields
		if (dragging && pressTrack != null) dragGhost(ui);
		else ui.tooltip();
		poll(mx, my);
	}

	// ---------------------------------------------------------------- library

	private void library(Ui ui, int top, int bottom) {
		int x = libX, w = libW;
		ui.card(x, top, w, bottom - top, ACCENT);
		List<MusicLibrary.Track> all = MusicLibrary.all();
		List<MusicLibrary.Track> shown = new ArrayList<>();
		for (MusicLibrary.Track t : all) if (TrackNames.matches(t.search(), query) && passes(t)) shown.add(t);
		ui.label("BROWSE", x + Panel.PAD, top + 9, Colors.lerp(ACCENT, 0xFFFFFFFF, 0.45f));
		String count = shown.size() == all.size() ? all.size() + " tracks" : shown.size() + " of " + all.size();
		ui.small(count, x + w - Panel.PAD - ui.smallWidth(count), top + 9, Ui.TEXT_3);
		Playlists.Playlist p = sel();
		if (p != null && !shown.isEmpty() && shown.size() <= 60 && shown.size() < all.size()) {
			String label = ui.ellipsizeSmall("+ all to " + p.name, 110);
			int cw = ui.smallWidth(label) + 8, cx = x + w - Panel.PAD - ui.smallWidth(count) - cw - 6;
			if (cx > x + 60) {
				boolean hov = ui.over(cx, top + 6, cw, 10);
				ui.round(cx, top + 6, cw, 10, 5, hov ? 0x40FFFFFF : 0x1EFFFFFF);
				ui.small(label, cx + 4, top + 8, Ui.TEXT_2);
				final List<MusicLibrary.Track> add = shown;
				hits.add(new Ui.Hit(cx, top + 6, cw, 10, () -> {
					int n = 0;
					for (MusicLibrary.Track t : add) if (!p.tracks.contains(t.id())) {
						Playlists.add(p, t.id());
						n++;
					}
					McMusic.savePlaylists();
					say(n == 0 ? "All of them are in " + p.name + " already" : "Added " + n + " to " + p.name);
				}, Component.literal("Add every track shown here to " + p.name), false));
			}
		}

		// search field
		ui.round(x + 8, top + 19, w - 16, 16, 8, search.isFocused() ? 0xF0262934 : 0xC0101116);
		ui.roundOutline(x + 8, top + 19, w - 16, 16, 8, search.isFocused() ? Colors.alpha(ACCENT, 0.8f) : 0x24FFFFFF);
		ui.icon(Ui.SEARCH, x + 15, top + 24, Ui.TEXT_3);
		search.setX(x + 25);
		search.setY(top + 23);

		// filter chips: an item for each place, wrapping onto as many rows as they need
		int chx = x + 8, chy = top + 40;
		for (Map.Entry<String, ItemStack> e : FILTERS.entrySet()) {
			String f = e.getKey();
			String lbl = f.equals("Favourites") ? "Favourites " + McMusic.playlists().favourites.size() : f;
			int cw = ui.smallWidth(lbl) + 22;
			if (chx + cw > x + w - 8) {
				chx = x + 8;
				chy += CHIP_H + 3;
			}
			chip(ui, chx, chy, cw, f, lbl, e.getValue());
			chx += cw + 3;
		}
		libTop = chy + CHIP_H + 5;
		libBottom = bottom - 4;
		ui.hline(x + 8, libTop - 2, w - 16, 0x14FFFFFF);
		int content = shown.size() * ROW;
		libContent = content;
		double scroll = lib.tick(content - (libBottom - libTop));
		int whole = (int) Math.floor(scroll);
		float frac = (float) (scroll - whole);
		ui.g.enableScissor(x + 1, libTop, x + w - 1, libBottom);
		ui.g.pose().pushMatrix();
		ui.g.pose().translate(0, -frac);
		int y = libTop - whole;
		String playingId = McMusic.trackId();
		for (MusicLibrary.Track t : shown) {
			if (y + ROW >= libTop && y <= libBottom) libraryRow(ui, t, x + 4, y, w - 12, p, t.id().equals(playingId));
			y += ROW;
		}
		ui.g.pose().popMatrix();
		if (shown.isEmpty()) {
			String msg = filter.equals("Favourites") && query.isBlank() ? "No favourites yet: ★ a track"
					: filter.equals("Custom") && query.isBlank() ? "No songs of your own yet: press Add your own song (top right), or drop an audio file here"
					: "Nothing matches";
			ui.g.drawWordWrap(this.font, net.minecraft.network.chat.FormattedText.of(msg), x + 10, libTop + 6, w - 20, ui.a(Ui.TEXT_3), false);
		}
		ui.g.disableScissor();
		scrollbar(ui, x + w - 5, libTop, libBottom, content, scroll);
	}

	private void libraryRow(Ui ui, MusicLibrary.Track t, int x, int y, int w, Playlists.Playlist p, boolean playingNow) {
		boolean inside = ui.my >= libTop && ui.my < libBottom && !dragging;
		boolean hov = inside && ui.over(x, y, w, ROW);
		boolean visible = y >= libTop - 2 && y + ROW <= libBottom + 2;
		if (hov || playingNow) ui.round(x, y + 1, w, ROW - 2, 5, playingNow ? Colors.alpha(ACCENT, 0.15f) : 0x16FFFFFF);
		// the row itself: click plays it, press and drag puts it on a playlist (registered first, so the buttons on top win)
		if (visible && inside) hits.add(new Ui.Hit(x, y, w, ROW, () -> {
			pressTrack = t.id();
			pressIndex = -1;
		}, Component.literal("Click: play · drag: onto a playlist"), false));
		tile(ui, t.id(), x + 3, y + 2, 20);
		int tx = x + 29, btn = 74;
		CustomSongs.Song custom = CustomLibrary.songs().byTrack(t.id());
		ui.text(ui.ellipsize(t.name().title(), w - 29 - btn), tx, y + 4, playingNow ? Colors.lerp(ACCENT, 0xFFFFFFFF, 0.4f) : Ui.TEXT);
		String sub = t.name().artist() + " · " + t.name().category();
		long len = custom != null ? custom.durationMs : McMusic.lengthOf(t.id());
		if (len > 0) sub += " · " + TimeFmt.clock(len);
		ui.small(ui.ellipsizeSmall(sub, w - 29 - btn), tx, y + 14, Colors.lerp(Panel.accentOf(t.name().category()), Ui.TEXT_3, 0.45f));
		if (playingNow) equalizer(ui, x + w - 92, y + 8);
		if (!visible) return;
		boolean fav = McMusic.isFavourite(t.id());
		int bx = x + w - 18;
		if (hov || fav) ui.iconButton(bx, y + 5, 16, 14, fav ? Ui.STAR : Ui.STAR_OUTLINE, true, fav, Panel.FAV_GOLD, () -> McMusic.toggleFavourite(t.id()),
				fav ? "A favourite (click to unstar)" : "Favourite");
		boolean in = p != null && p.tracks.contains(t.id());
		if (in) ui.iconButton(bx - 18, y + 5, 16, 14, Ui.CHECK, true, true, ACCENT, () -> {
			p.tracks.remove(t.id());
			McMusic.savePlaylists();
		}, "In " + p.name + " (click to take it out)");
		else if (hov) ui.iconButton(bx - 18, y + 5, 16, 14, Ui.PLUS, true, () -> addTo(t.id()), p == null ? "Add to a new playlist" : "Add to " + p.name);
		if (hov) ui.iconButton(bx - 36, y + 5, 16, 14, Ui.PLAY, true, () -> McMusic.playNow(t.id()), "Play now");
		if (hov && custom != null) ui.iconButton(bx - 54, y + 5, 16, 14, Ui.PENCIL, true,
				() -> this.minecraft.setScreen(new CustomSongScreen(this, custom, null)), "Edit: name, disc, background");
	}

	/** A track's cover: its landscape, cropped square, with its vanilla disc on it. */
	static void tile(Ui ui, String trackId, int x, int y, int s) {
		ArtCache.Art bg = Bg.forTrack(trackId);
		Bg.draw(ui, bg, Bg.framing(trackId), x, y, s, s, 4, 0.1f, 0.35f, 0xFF1A1C22);
		ui.roundOutline(x, y, s, s, 4, 0x28FFFFFF);
		int ds = s >= 32 ? 32 : 16;
		DiscArt.draw(ui, DiscArt.forTrack(trackId), x + (s - ds) / 2, y + (s - ds) / 2, ds, true);
	}

	private static boolean passes(MusicLibrary.Track t) {
		return switch (filter) {
			case "All" -> true;
			case "Favourites" -> McMusic.isFavourite(t.id());
			default -> filter.equals(t.name().category());
		};
	}

	private void chip(Ui ui, int x, int y, int w, String f, String label, ItemStack icon) {
		boolean on = filter.equals(f);
		boolean hov = ui.over(x, y, w, CHIP_H);
		int tint = f.equals("Favourites") ? Panel.FAV_GOLD : f.equals("All") ? ACCENT : Panel.accentOf(f);
		if (on) {
			ui.round(x, y, w, CHIP_H, CHIP_H / 2f, Colors.lerp(tint, 0xFF000000, hov ? 0.18f : 0.3f));
			ui.roundOutline(x, y, w, CHIP_H, CHIP_H / 2f, Colors.lerp(tint, 0xFFFFFFFF, 0.35f));
		} else {
			ui.round(x, y, w, CHIP_H, CHIP_H / 2f, hov ? 0x34FFFFFF : 0x1AFFFFFF);
			if (hov) ui.roundOutline(x, y, w, CHIP_H, CHIP_H / 2f, Colors.alpha(tint, 0.6f));
		}
		ui.item(icon, x + 4, y + 2, 12);
		ui.small(label, x + 18, y + 5, on ? 0xFFFFFFFF : hov ? Ui.TEXT : Ui.TEXT_2);
		if (hov) ui.g.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.POINTING_HAND);
		hits.add(new Ui.Hit(x, y, w, CHIP_H, () -> {
			filter = f;
			lib.reset();
		}, null, false));
	}

	private void addTo(String id) {
		Playlists.Playlist p = sel();
		if (p == null) p = newPlaylist(false);
		if (p.tracks.contains(id)) {
			say("Already in " + p.name);
			return;
		}
		Playlists.add(p, id);
		McMusic.savePlaylists();
		say("Added to " + p.name);
	}

	private Playlists.Playlist newPlaylist(boolean focus) {
		Playlists.Playlist n = new Playlists.Playlist(data().freshName("My Playlist"));
		data().lists.add(n);
		selected = data().lists.size() - 1;
		list.to(1e9); // the new one is last: glide down to it
		syncName();
		McMusic.savePlaylists();
		if (focus) {
			setFocused(name);
			name.moveCursorToEnd(false);
			name.setHighlightPos(0); // the whole name selected: just type the new one
		}
		return n;
	}

	// ---------------------------------------------------------------- playlists

	/** One playlist's place in the scrolling list, on screen: banner top, rows top, bottom. */
	private record Block(Playlists.Playlist p, int index, int top, int rowsTop, int bottom) {}

	private final List<Block> blocks = new ArrayList<>();
	private Playlists.Playlist pressList; // the playlist a pressed row belongs to
	private static final int BANNER_H = 58, GAP = 8;

	/**
	 * Every playlist in one scrolling list: its banner (its own look: background, framing, disc) and under it its tracks,
	 * unless folded up. Clicking a banner selects it (where + and drops go); its name is edited in place.
	 */
	private void playlists(Ui ui, int top, int bottom) {
		int x = listX, w = listW;
		boolean dropping = dragging && pressTrack != null;
		boolean overCard = dropping && ui.over(x, top, w, bottom - top);
		ui.card(x, top, w, bottom - top, ACCENT);
		if (overCard) ui.roundOutline(x, top, w, bottom - top, Ui.CARD_R, Colors.alpha(ACCENT, 0.9f));
		ui.label("PLAYLISTS", x + Panel.PAD, top + 9, Colors.lerp(ACCENT, 0xFFFFFFFF, 0.45f));
		int nw = this.font.width("New") + 20;
		ui.pill(x + w - 8 - nw, top + 4, nw, 13, "", 0x30FFFFFF, Ui.TEXT, true, () -> newPlaylist(true), "Make a new playlist");
		ui.icon(Ui.PLUS, x + w - 8 - nw + 6, top + 8, ACCENT);
		ui.text("New", x + w - 8 - nw + 14, top + 7, Ui.TEXT);

		List<Playlists.Playlist> lists = data().lists;
		listTop = top + 21;
		listBottom = bottom - 4;
		blocks.clear();
		if (lists.isEmpty()) {
			name.visible = false;
			listContent = 0;
			emptyState(ui, x, top + 24, w);
			return;
		}
		int content = 0;
		for (Playlists.Playlist pl : lists) content += BANNER_H + (pl.collapsed ? 0 : Math.max(1, pl.tracks.size()) * TROW) + GAP;
		listContent = content;
		double scroll = list.tick(content - (listBottom - listTop));
		int whole = (int) Math.floor(scroll);
		float frac = (float) (scroll - whole);
		Playlists.Playlist selP = sel();
		boolean nameShown = false;
		ui.g.enableScissor(x + 1, listTop, x + w - 1, listBottom);
		ui.g.pose().pushMatrix();
		ui.g.pose().translate(0, -frac);
		int y = listTop - whole;
		String playingId = McMusic.trackId();
		for (int pi = 0; pi < lists.size(); pi++) {
			Playlists.Playlist p = lists.get(pi);
			int rows = p.collapsed ? 0 : Math.max(1, p.tracks.size()) * TROW;
			int blockTop = y, rowsTop = y + BANNER_H + 4;
			blocks.add(new Block(p, pi, blockTop, rowsTop, rowsTop + rows - 4 + GAP));
			boolean target = dropping && ui.my >= blockTop && ui.my < rowsTop + rows && ui.my >= listTop && ui.my < listBottom;
			if (y + BANNER_H >= listTop && y <= listBottom) {
				boolean nameHere = banner(ui, p, pi, x + 4, y, w - 12, p == selP, target);
				nameShown |= nameHere;
			}
			if (!p.collapsed) {
				boolean active = p.name.equals(data().active);
				if (p.tracks.isEmpty()) {
					if (rowsTop + TROW >= listTop && rowsTop <= listBottom)
						ui.small(dropping ? "Drop it here" : "Empty. Drag a track here, or press + on one.", x + 14, rowsTop + 7, dropping ? ACCENT : Ui.TEXT_3);
				} else {
					List<String> tracks = new ArrayList<>(p.tracks);
					int ry = rowsTop;
					for (int i = 0; i < tracks.size(); i++) {
						if (ry + TROW >= listTop && ry <= listBottom) trackRow(ui, p, i, tracks.get(i), x + 4, ry, w - 12, active && tracks.get(i).equals(playingId));
						ry += TROW;
					}
				}
			}
			y = rowsTop + rows - 4 + GAP;
		}
		ui.g.pose().popMatrix();
		ui.g.disableScissor();
		if (!nameShown) name.visible = false;
		scrollbar(ui, x + w - 5, listTop, listBottom, content, scroll);
	}

	/** The discs on a playlist's banner: its chosen disc, else up to three of its tracks' own (a blank 13 when empty). */
	static void bannerDiscs(Ui ui, Playlists.Playlist p, int x, int y, int size) {
		if (p.disc != null) {
			DiscArt.draw(ui, DiscArt.theme(p.disc, p.tint), x, y, size, true);
			return;
		}
		int shown = Math.min(3, p.tracks.size());
		for (int i = shown - 1; i >= 0; i--) DiscArt.draw(ui, DiscArt.forTrack(p.tracks.get(i)), x + i * size * 3 / 8, y, size, true);
		if (shown == 0) DiscArt.draw(ui, DiscArt.theme("13", 0), x, y, size, false);
	}

	/** One playlist's banner; returns whether the name box was placed on it. */
	private boolean banner(Ui ui, Playlists.Playlist p, int idx, int x, int y, int w, boolean isSel, boolean target) {
		int bh = BANNER_H;
		boolean inside = ui.my >= listTop && ui.my < listBottom;
		Bg.draw(ui, Bg.forPlaylist(p), Bg.framing(p), x, y, w, bh, 5, 0.2f, 0.78f, 0xFF1A1C22);
		ui.roundOutline(x, y, w, bh, 5, target ? ACCENT : isSel ? Colors.alpha(ACCENT, 0.75f) : 0x2AFFFFFF);
		// a click on the banner selects it (registered first, so its buttons win)
		if (inside) hits.add(new Ui.Hit(x, y, w, bh, () -> {
			selected = idx;
			syncName();
		}, isSel ? null : Component.literal("Select: + and drops go here"), false));
		boolean own = p.disc != null;
		int shownDiscs = own ? 1 : Math.min(3, p.tracks.size());
		bannerDiscs(ui, p, x + 6, y + 6, 32);
		int nx = x + 10 + 32 + Math.max(0, shownDiscs - 1) * 12;
		// the name: edited in place on the selected one, plain text on the rest
		int fw = x + w - 6 - nx - 36;
		boolean placed = false;
		boolean active = p.name.equals(data().active);
		String shown = (active ? "♪ " : "") + p.name;
		if (isSel && y + 7 >= listTop && y + 21 <= listBottom) {
			boolean nameFocus = name.isFocused();
			ui.round(nx - 3, y + 7, fw, 14, 4, nameFocus ? 0xE0101116 : ui.over(nx - 3, y + 7, fw, 14) ? 0x60101116 : 0x00000000);
			if (nameFocus) ui.roundOutline(nx - 3, y + 7, fw, 14, 4, Colors.alpha(ACCENT, 0.8f));
			name.setX(nx);
			name.setY(y + 10);
			name.setWidth(Math.max(20, fw - 6));
			name.visible = true;
			placed = true;
		} else {
			ui.text(ui.ellipsize(shown, fw), nx, y + 10, active ? Colors.lerp(ACCENT, 0xFFFFFFFF, 0.4f) : Ui.TEXT);
		}
		// fold and look, top right
		ui.iconButton(x + w - 20, y + 6, 16, 14, p.collapsed ? Ui.DOWN : Ui.UP, true, () -> {
			p.collapsed = !p.collapsed;
			McMusic.savePlaylists();
		}, p.collapsed ? "Show its tracks" : "Fold it up");
		ui.iconButton(x + w - 37, y + 6, 16, 14, Ui.PENCIL, true, () -> this.minecraft.setScreen(new PlaylistStyleScreen(this, p)),
				"Its look: background (drag and zoom it), disc, label colour");

		long total = 0;
		boolean known = true;
		for (String id : p.tracks) {
			CustomSongs.Song c = CustomLibrary.songs().byTrack(id);
			long l = c != null ? c.durationMs : McMusic.lengthOf(id);
			if (l > 0) total += l;
			else known = false;
		}
		int offCount = p.off.size();
		String info = p.tracks.size() + (p.tracks.size() == 1 ? " track" : " tracks") + (offCount > 0 ? " (" + offCount + " off)" : "")
				+ (total > 0 ? " · " + (known ? "" : "~") + TimeFmt.clock(total) : "");
		ui.small(ui.ellipsizeSmall(info, x + w - 6 - nx), nx, y + 24, 0xFFD8DAE0);

		int by = y + bh - 20;
		ui.mainButton(nx, by, 16, active ? Ui.STOP : Ui.PLAY, ACCENT, !p.playable().isEmpty() || active, () -> {
			selected = idx;
			if (active) McMusic.stopPlaylist();
			else McMusic.startPlaylist(p, null);
		}, active ? "Stop: back to the game's own music" : "Play this playlist instead of the game's random music");
		PlayQueue.Mode mode = p.mode();
		Icon mIcon = mode == PlayQueue.Mode.SHUFFLE ? Ui.SHUFFLE : mode == PlayQueue.Mode.REPEAT_ONE ? Ui.REPEAT_ONE : Ui.LOOP;
		int mx0 = nx + 22, modeW = ui.smallWidth(mode.label) + 20;
		boolean mhov = ui.over(mx0, by + 3, modeW, 11);
		ui.round(mx0, by + 3, modeW, 11, 5.5f, mhov ? 0x60FFFFFF : 0x38FFFFFF);
		ui.icon(mIcon.size(7, 7), mx0 + 4, by + 5, Colors.lerp(ACCENT, 0xFFFFFFFF, 0.3f));
		ui.small(mode.label, mx0 + 14, by + 6, Ui.TEXT);
		if (inside) hits.add(new Ui.Hit(mx0, by + 3, modeW, 11, () -> {
			p.mode = mode.cycle().name();
			McMusic.savePlaylists();
		}, Component.literal("Loop all: in order, round and round · Shuffle: random, each once a round · Repeat one: this track until you skip"), false));
		boolean armed = isSel && System.currentTimeMillis() < deleteArmedUntil;
		String del = armed ? "Sure? Delete" : "Delete";
		int delW = ui.smallWidth(del) + 10;
		int dx = x + w - 6 - delW;
		boolean dhov = ui.over(dx, by + 3, delW, 11);
		ui.round(dx, by + 3, delW, 11, 5.5f, armed ? 0xFFB3343C : dhov ? 0x50FF8A80 : 0x30000000);
		ui.small(del, dx + 5, by + 6, armed ? 0xFFFFFFFF : 0xFFFF9A90);
		if (inside) hits.add(new Ui.Hit(dx, by + 3, delW, 11, () -> {
			if (selected == idx && System.currentTimeMillis() < deleteArmedUntil) {
				if (p.name.equals(data().active)) McMusic.stopPlaylist();
				data().delete(p);
				selected = Math.max(0, selected - 1);
				deleteArmedUntil = 0;
				syncName();
				McMusic.savePlaylists();
			} else {
				selected = idx;
				syncName();
				deleteArmedUntil = System.currentTimeMillis() + 3000;
			}
		}, Component.literal(armed ? "Click again to delete " + p.name : "Delete this playlist"), false));
		return placed;
	}

	private void emptyState(Ui ui, int x, int y, int w) {
		int cy = y + 10;
		String[] discs = {"cat", "pigstep", "otherside"};
		for (int i = 0; i < 3; i++) DiscArt.draw(ui, DiscArt.theme(discs[i], 0), x + w / 2 - 34 + i * 18, cy, 32, true);
		cy += 40;
		String t = "Make your first playlist";
		ui.text(t, x + (w - this.font.width(t)) / 2, cy, Ui.TEXT);
		cy += 14;
		ui.g.drawWordWrap(this.font, net.minecraft.network.chat.FormattedText.of(
				"Then drag tracks onto it (or press + on one). Press Play and your tracks loop instead of the game's random music."),
				x + 14, cy, w - 28, ui.a(Ui.TEXT_3), false);
		cy += 34;
		int bw = this.font.width("New playlist") + 26;
		ui.pill(x + (w - bw) / 2, cy, bw, 18, "", ACCENT, 0xFF0E1013, true, () -> newPlaylist(true), null);
		ui.icon(Ui.PLUS, x + (w - bw) / 2 + 8, cy + 6, 0xFF0E1013);
		ui.text("New playlist", x + (w - bw) / 2 + 18, cy + 5, 0xFF0E1013);
	}

	private void trackRow(Ui ui, Playlists.Playlist p, int i, String id, int x, int y, int w, boolean playingNow) {
		boolean inside = ui.my >= listTop && ui.my < listBottom;
		boolean hov = inside && !dragging && ui.over(x, y, w, TROW);
		boolean held = dragging && pressIndex == i;
		if (hov || playingNow || held) ui.round(x, y + 1, w, TROW - 2, 5, held ? Colors.alpha(ACCENT, 0.3f) : playingNow ? Colors.alpha(ACCENT, 0.15f) : 0x16FFFFFF);
		MusicLibrary.Track t = MusicLibrary.get(id);
		TrackNames.Name n = t != null ? t.name() : MusicLibrary.name(id);
		// the row: click plays the playlist from here, drag moves it (registered first, so the buttons on top win)
		if (inside && y >= listTop - 2 && y + TROW <= listBottom + 2) hits.add(new Ui.Hit(x, y, w, TROW, () -> {
			pressIndex = i;
			pressList = p;
			pressTrack = null;
		}, Component.literal("Click: play from here · drag: move"), false));
		String num = Integer.toString(i + 1);
		if (playingNow) equalizer(ui, x + 3, y + 7);
		else ui.small(num, x + 7 - ui.smallWidth(num) / 2, y + 8, Ui.TEXT_3);
		tile(ui, id, x + 15, y + 3, 16);
		boolean off = p.isOff(id);
		int tx = x + 36, btnW = hov ? 71 : off ? 16 : 0;
		ui.text(ui.ellipsize(n.title(), w - 36 - btnW), tx, y + 3, t == null || off ? Ui.TEXT_3 : playingNow ? Colors.lerp(ACCENT, 0xFFFFFFFF, 0.4f) : Ui.TEXT);
		ui.small(ui.ellipsizeSmall(t == null ? "missing (resource pack?)" : off ? "off: shuffle and loop skip it" : n.artist() + " · " + n.category(), w - 36 - btnW), tx, y + 13, Ui.TEXT_3);
		if (!hov && off) ui.icon(Ui.SPEAKER_OFF, x + w - 14, y + 8, Ui.TEXT_3);
		if (hov) {
			int bx = x + w - 52;
			ui.iconButton(bx - 17, y + 4, 16, 14, off ? Ui.SPEAKER_OFF : Ui.SPEAKER, true, () -> {
				p.toggleOff(id);
				McMusic.savePlaylists();
			}, off ? "Off: shuffle and loop skip it. Click to switch it back on" : "Switch off for now: stays in the list, shuffle and loop skip it");
			ui.iconButton(bx, y + 4, 16, 14, Ui.UP, i > 0, () -> {
				Playlists.move(p, i, -1);
				McMusic.savePlaylists();
			}, "Move up");
			ui.iconButton(bx + 17, y + 4, 16, 14, Ui.DOWN, i < p.tracks.size() - 1, () -> {
				Playlists.move(p, i, 1);
				McMusic.savePlaylists();
			}, "Move down");
			ui.iconButton(bx + 34, y + 4, 16, 14, Ui.CROSS, true, () -> {
				p.tracks.remove(id);
				p.off.remove(id);
				McMusic.savePlaylists();
			}, "Remove from " + p.name);
		}
	}

	private void dragGhost(Ui ui) {
		MusicLibrary.Track t = MusicLibrary.get(pressTrack);
		if (t == null) return;
		int w = Math.min(180, this.font.width(t.name().title()) + 32), x = ui.mx + 6, y = ui.my - 10;
		ui.shadow(x, y, w, 22, 5, 5, 0xA0000000);
		ui.round(x, y, w, 22, 5, 0xF0202228);
		ui.roundOutline(x, y, w, 22, 5, Colors.alpha(ACCENT, 0.8f));
		tile(ui, t.id(), x + 3, y + 3, 16);
		ui.text(ui.ellipsize(t.name().title(), w - 26), x + 23, y + 7, Ui.TEXT);
	}

	// ---------------------------------------------------------------- now playing

	/** A web player's bottom bar over the playing track's landscape: disc, title, controls, a draggable seek line, Done. */
	private void nowPlayingBar(Ui ui, int x, int y, int w, int h) {
		boolean playing = McMusic.playing(), paused = McMusic.paused();
		TrackNames.Name n = McMusic.name();
		String id = McMusic.trackId();
		int accent = Panel.trackColor(n, id);
		ArtCache.Art bg = playing ? Bg.forTrack(id) : null;
		Bg.card(ui, bg, playing ? Bg.framing(id) : com.whysky17.nowplaying.logic.Framing.NONE, x, y, w, h, 0.62f, 0.8f, accent);
		tile(ui, id == null ? "minecraft:music/game/sweden" : id, x + 4, y + 4, 32);

		int cx = x + w / 2, cy = y + 14;
		int tx = x + 42, tw = Math.max(20, cx - 50 - tx);
		if (playing) {
			ui.marquee(n.title(), tx, y + 9, tw, Ui.TEXT, true, 7);
			ui.small(ui.ellipsizeSmall(n.artist() + (paused ? "  ·  Paused" : ""), tw), tx, y + 22, paused ? Panel.FAV_GOLD : Ui.TEXT_2);
		} else {
			ui.text(ui.ellipsize("Between tracks", tw), tx, y + 9, Ui.TEXT);
			ui.small(ui.ellipsizeSmall(NpConfig.gapless ? "Next track in a moment" : "Quiet for now", tw), tx, y + 22, Ui.TEXT_3);
		}

		Playlists.Playlist pl = McMusic.activePlaylist();
		boolean hasList = pl != null && !pl.tracks.isEmpty();
		ui.iconButton(cx - 32, cy - 8, 16, 16, Ui.PREV, hasList || McMusic.playlists().favouritesDrive(), McMusic::previous, hasList ? "Previous in " + pl.name : "Previous (in a playlist or favourites mode)");
		ui.mainButton(cx - 9, cy - 9, 18, playing && !paused ? Ui.PAUSE : Ui.PLAY, accent, true, () -> {
			if (playing) McMusic.togglePause();
			else McMusic.skip();
		}, playing ? (paused ? "Resume" : "Pause") : "Play a track now");
		ui.iconButton(cx + 16, cy - 8, 16, 16, Ui.NEXT, true, McMusic::skip, "Skip to the next track");
		boolean rep = NpConfig.mcRepeat;
		ui.iconButton(cx + 38, cy - 8, 16, 16, Ui.REPEAT_ONE, true, rep, accent, () -> McMusic.setRepeat(!rep), rep ? "Repeat this track: on" : "Repeat this track");
		long dur = McMusic.durationMs(), el = SeekDrag.shownMs(McMusic.elapsedMs());
		int bw = Math.min(220, w / 3), bx = cx - bw / 2, sy = y + h - 9;
		boolean canSeek = playing && dur > 0;
		boolean hot = canSeek && (SeekDrag.active() || ui.over(bx - 2, sy - 4, bw + 4, 10));
		ui.slider(bx, sy, bw, canSeek ? SeekDrag.shown((float) el / dur) : 0f, accent, hot, true);
		if (canSeek) {
			hits.add(new Ui.Hit(bx - 2, sy - 4, bw + 4, 10, () -> SeekDrag.begin(bx, bw, dur, lastMx), Component.literal("Drag to jump anywhere in the track"), true));
			if (hot) ui.g.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.POINTING_HAND);
		}
		if (playing) {
			String l = TimeFmt.clock(el), r = dur > 0 ? TimeFmt.clock(dur) : "";
			ui.small(l, bx - 5 - ui.smallWidth(l), sy - 2, Ui.TEXT_2);
			ui.small(r, bx + bw + 5, sy - 2, Ui.TEXT_2);
		}
		Panel.modePill(ui, x + w - 10 - 64 - 8, y + (h - 10) / 2 - 5, 150, McMusic.activePlaylist(), accent);
		int dw = 64;
		ui.pill(x + w - 10 - dw, y + (h - 18) / 2, dw, 18, "Done", 0xE0F4F5F8, 0xFF101218, true, this::onClose, null);
	}

	/** Three little bars bouncing: this one is playing. */
	private static void equalizer(Ui ui, int x, int y) {
		long t = System.currentTimeMillis();
		boolean moving = McMusic.playing() && !McMusic.paused();
		for (int b = 0; b < 3; b++) {
			int h = moving ? 2 + (int) Math.round(3.5 + 3.5 * Math.sin(t / (130.0 + b * 45) + b * 1.7)) : 2;
			ui.round(x + b * 3, y + 8 - h, 2, h, 1, ACCENT);
		}
	}

	private static void scrollbar(Ui ui, int x, int top, int bottom, int content, double scroll) {
		int view = bottom - top;
		if (content <= view) return;
		int h = Math.max(14, view * view / content);
		int y = top + (int) Math.round((view - h) * (scroll / (content - view)));
		ui.round(x - 1, y, 3, h, 1.5f, 0x50FFFFFF);
	}

	// ------------------------------------------------------------------ input (polled)

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		// Only the poll should dispatch a press.
		return true;
	}

	/** Every frame: press, hold and release of the left button, read straight from GLFW. */
	private void poll(int mx, int my) {
		lastMx = mx;
		boolean down = PanelInput.leftDown();
		if (down && !wasDown) press(mx, my);
		else if (down) held(mx, my);
		else if (wasDown) release(mx, my);
		wasDown = down;
	}

	private void press(int mx, int my) {
		pressTrack = null;
		pressIndex = -1;
		dragging = false;
		pressX = mx;
		pressY = my;
		if (pressBar(mx, my)) return;
		if (over(search, mx, my)) {
			setFocused(search);
		} else if (name.visible && over(name, mx, my)) {
			setFocused(name);
		} else {
			setFocused(null);
			Ui.click(hits, mx, my);
		}
	}

	private void held(int mx, int my) {
		if (dragBar != 0) dragBarTo(my);
		SeekDrag.move(mx);
		if ((pressTrack != null || pressIndex >= 0) && !dragging && Math.abs(mx - pressX) + Math.abs(my - pressY) > 4) dragging = true;
		// reordering: the held row follows the mouse a slot at a time
		if (dragging && pressIndex >= 0) {
			Playlists.Playlist p = pressList;
			Block b = blockOf(p);
			if (p == null || b == null) return;
			int at = (int) Math.floor((my - b.rowsTop()) / (double) TROW);
			at = Math.max(0, Math.min(p.tracks.size() - 1, at));
			while (at != pressIndex) {
				int step = at > pressIndex ? 1 : -1;
				Playlists.move(p, pressIndex, step);
				pressIndex += step;
			}
			if (my < listTop + 6) list.by(-4);
			if (my > listBottom - 6) list.by(4);
		}
		if (dragging && pressTrack != null && mx >= libX && mx < libX + libW) {
			if (my < libTop + 6) lib.by(-4);
			if (my > libBottom - 6) lib.by(4);
		}
	}

	private void release(int mx, int my) {
		dragBar = 0;
		SeekDrag.release();
		if (pressTrack != null && dragging) dropTrack(mx, my);
		else if (pressIndex >= 0 && dragging) McMusic.savePlaylists();
		else if (pressTrack != null) McMusic.playNow(pressTrack); // a click on a library row, not a drag: play it
		else if (pressIndex >= 0) {
			Playlists.Playlist p = pressList;
			if (p != null && pressIndex < p.tracks.size()) McMusic.startPlaylist(p, p.tracks.get(pressIndex));
		}
		pressTrack = null;
		pressIndex = -1;
		pressList = null;
		dragging = false;
	}

	private Block blockOf(Playlists.Playlist p) {
		for (Block b : blocks) if (b.p() == p) return b;
		return null;
	}

	/** A library track let go of: on a playlist (banner or tracks), into that one; elsewhere on the card, the selected one. */
	private void dropTrack(int mx, int my) {
		if (mx < listX || mx >= listX + listW) return;
		String track = pressTrack;
		if (my >= listTop && my < listBottom) for (Block b : blocks) {
			if (my >= b.top() && my < b.bottom()) {
				selected = b.index();
				syncName();
				break;
			}
		}
		addTo(track);
	}

	private static boolean over(EditBox b, double mx, double my) {
		return mx >= b.getX() - 14 && mx < b.getX() + b.getWidth() && my >= b.getY() - 4 && my < b.getY() + b.getHeight() + 2;
	}

	/** A press on a list's right edge grabs its scrollbar. */
	private boolean pressBar(double mx, double my) {
		if (mx >= libX + libW - 8 && mx < libX + libW && my >= libTop && my < libBottom && libContent > libBottom - libTop) dragBar = 1;
		else if (mx >= listX + listW - 8 && mx < listX + listW && my >= listTop && my < listBottom && listContent > listBottom - listTop) dragBar = 2;
		else return false;
		dragBarTo(my);
		return true;
	}

	private void dragBarTo(double my) {
		int top = dragBar == 1 ? libTop : listTop, bottom = dragBar == 1 ? libBottom : listBottom;
		int content = dragBar == 1 ? libContent : listContent, view = bottom - top;
		if (content <= view) return;
		int thumb = Math.max(14, view * view / content);
		double f = Math.max(0, Math.min(1, (my - top - thumb / 2.0) / Math.max(1, view - thumb)));
		(dragBar == 1 ? lib : list).to(f * (content - view));
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		if (mx >= libX && mx < libX + libW && my >= libTop && my < libBottom) {
			lib.by(-sy * ROW * 2.5);
			return true;
		}
		if (mx >= listX && mx < listX + listW && my >= listTop && my < listBottom) {
			list.by(-sy * TROW * 2.5);
			return true;
		}
		return super.mouseScrolled(mx, my, sx, sy);
	}
}
