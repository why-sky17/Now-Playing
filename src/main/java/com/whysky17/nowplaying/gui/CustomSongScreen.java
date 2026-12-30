package com.whysky17.nowplaying.gui;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import com.whysky17.nowplaying.NowPlaying;
import com.whysky17.nowplaying.logic.Backgrounds;
import com.whysky17.nowplaying.logic.Colors;
import com.whysky17.nowplaying.logic.CustomSongs;
import com.whysky17.nowplaying.logic.Framing;
import com.whysky17.nowplaying.logic.Playlists;
import com.whysky17.nowplaying.logic.TimeFmt;
import com.whysky17.nowplaying.media.ArtCache;
import com.whysky17.nowplaying.music.CustomImport;
import com.whysky17.nowplaying.music.CustomLibrary;
import com.whysky17.nowplaying.music.McMusic;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;

public final class CustomSongScreen extends Screen {
	private static final int ACCENT = 0xFFFF7EB6;

	private final Screen parent;
	private final boolean editing;
	private final CustomSongs.Song song;
	private final Path dropped;
	private EditBox title, artist;
	private CustomImport.Job job;
	private boolean haveAudio;
	private String message;
	private boolean messageBad;
	private long deleteArmedUntil;

	private List<Ui.Hit> hits = Ui.newHits();
	private boolean wasDown;
	private int x0, w0;
	// framing the background on the preview: drag to move, wheel or -/+ to zoom
	private boolean panning;
	private int panX, panY, prevX, prevY, prevS;
	private ArtCache.Art prevArt;

	public CustomSongScreen(Screen parent, CustomSongs.Song existing, Path droppedFile) {
		super(Component.literal(existing == null ? "Add your own song" : "Edit song"));
		this.parent = parent;
		this.editing = existing != null;
		if (existing != null) {
			song = copy(existing);
			haveAudio = CustomLibrary.playable(existing);
		} else {
			song = new CustomSongs.Song();
			song.id = CustomLibrary.songs().newId(new Random());
			song.title = "";
			song.disc = DiscArt.VANILLA.get(new Random().nextInt(DiscArt.VANILLA.size()));
			song.added = System.currentTimeMillis();
		}
		this.dropped = droppedFile;
	}

	private static CustomSongs.Song copy(CustomSongs.Song s) {
		CustomSongs.Song c = new CustomSongs.Song();
		c.id = s.id;
		c.title = s.title;
		c.artist = s.artist;
		c.disc = s.disc;
		c.tint = s.tint;
		c.bg = s.bg;
		c.setFraming(s.framing());
		c.source = s.source;
		c.url = s.url;
		c.durationMs = s.durationMs;
		c.art = s.art;
		c.added = s.added;
		return c;
	}

	@Override
	protected void init() {
		wasDown = PanelInput.leftDown();
		w0 = Math.min(this.width - 24, 520);
		x0 = (this.width - w0) / 2;
		int fx = x0 + 128, fw = w0 - 128 - 12;
		title = box(fx, 46, fw, 60, "Name it…", song.title);
		artist = box(fx, 74, fw, 60, "Artist (optional)", song.artist);
		setInitialFocus(title);
		if (dropped != null && job == null) importFile(dropped);
	}

	private EditBox box(int x, int y, int w, int max, String hint, String value) {
		EditBox b = new EditBox(this.font, x + 6, y + 4, w - 12, 12, Component.literal(hint));
		b.setBordered(false);
		b.setMaxLength(max);
		b.setHint(Component.literal(hint));
		b.setValue(value == null ? "" : value);
		b.setTextColor(0xFFFFFFFF);
		addRenderableWidget(b);
		return b;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		cancel();
	}

	@Override
	public void onFilesDrop(List<Path> files) {
		if (editing) return;
		for (Path f : files) if (CustomSongs.looksLikeAudio(f.getFileName().toString())) {
			importFile(f);
			return;
		}
		say("That isn't an audio file I know (mp3, ogg, wav, flac, m4a…)", true);
	}

	private void say(String s, boolean bad) {
		message = s;
		messageBad = bad;
	}

	// ---------------------------------------------------------------- importing

	private boolean busy() {
		return job != null && job.state == CustomImport.State.WORKING;
	}

	private void importFile(Path f) {
		if (busy()) return;
		song.source = "file";
		song.url = "";
		song.art = false;
		haveAudio = false;
		job = CustomImport.fromFile(f, song.id);
		message = null;
	}

	/** Takes what a finished job learned (once). */
	private void collect() {
		if (job == null) return;
		if (job.state == CustomImport.State.DONE && !haveAudio) {
			haveAudio = true;
			song.durationMs = job.durationMs;
			if (title.getValue().isBlank() && job.title != null) title.setValue(job.title);
			say("Imported: " + TimeFmt.clock(job.durationMs), false);
		} else if (job.state == CustomImport.State.FAILED && message == null) {
			say(job.error, true);
		}
	}

	// ---------------------------------------------------------------- save / cancel / delete

	private void save(boolean play) {
		if (!haveAudio) {
			say("Import an Ogg Vorbis file first", true);
			return;
		}
		song.title = title.getValue().isBlank() ? "My song" : title.getValue().strip();
		song.artist = artist.getValue().strip();
		CustomSongs.Song existing = CustomLibrary.songs().find(song.id);
		if (existing != null) CustomLibrary.songs().songs.set(CustomLibrary.songs().songs.indexOf(existing), song);
		else CustomLibrary.songs().songs.add(song);
		CustomLibrary.changed();
		if (play) McMusic.playNow(song.trackId());
		job = null;
		this.minecraft.setScreen(parent);
	}

	private void cancel() {
		if (job != null) job.cancel();
		if (!editing) deleteFiles(song.id); // an import nobody saved
		this.minecraft.setScreen(parent);
	}

	private void delete() {
		String track = song.trackId();
		if (track.equals(McMusic.trackId())) McMusic.skip();
		CustomSongs.Song s = CustomLibrary.songs().find(song.id);
		if (s != null) CustomLibrary.songs().songs.remove(s);
		Playlists p = McMusic.playlists();
		for (Playlists.Playlist l : p.lists) l.tracks.remove(track);
		p.favourites.remove(track);
		McMusic.savePlaylists();
		CustomLibrary.changed();
		deleteFiles(song.id);
		this.minecraft.setScreen(parent);
	}

	private static void deleteFiles(String id) {
		for (Path f : new Path[] {CustomLibrary.audio(id), CustomLibrary.art(id)}) {
			try {
				Files.deleteIfExists(f);
			} catch (Exception e) {
				f.toFile().deleteOnExit(); // still open by the sound engine
				NowPlaying.LOG.info("Will delete {} on exit: {}", f, e.toString());
			}
		}
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void render(GuiGraphics g, int mx, int my, float delta) {
		hits = Ui.newHits();
		Ui ui = new Ui(g, this.font, mx, my, hits);
		collect();
		int top = 8, bottom = this.height - 8;
		ui.card(x0, top, w0, bottom - top, ACCENT);
		ui.icon(Ui.NOTE.size(9, 9), x0 + 12, top + 10, ACCENT);
		ui.text(editing ? "Edit your song" : "Add your own song", x0 + 25, top + 11, Ui.TEXT);
		if (!editing) ui.small("or drop an audio file on this window", x0 + 30 + this.font.width("Add your own song"), top + 12, Ui.TEXT_3);

		// the preview: background, disc, name
		int px = x0 + 12, py = top + 30, ps = 104;
		ArtCache.Art bg = Bg.forSong(song);
		Bg.draw(ui, bg, song.framing(), px, py, ps, ps, 6, 0.05f, 0.7f, 0xFF1A1C22);
		ui.roundOutline(px, py, ps, ps, 6, panning ? Colors.alpha(ACCENT, 0.9f) : 0x30FFFFFF);
		prevArt = bg;
		prevX = px;
		prevY = py;
		prevS = ps;
		if (bg != null) hits.add(new Ui.Hit(px, py, ps, ps, () -> {
			panning = true;
			panX = mx;
			panY = my;
		}, Component.literal("Drag to move the picture. Wheel or - / + to zoom"), false));
		DiscArt.draw(ui, DiscArt.theme(song.disc, song.tint), px + (ps - 64) / 2, py + 10, 64, true);
		String shownTitle = title.getValue().isBlank() ? "My song" : title.getValue();
		ui.text(ui.ellipsize(shownTitle, ps - 10), px + 5, py + ps - 24, Ui.TEXT);
		String sub = artist.getValue().isBlank() ? (song.source.equals("link") ? "From a video" : "Your song") : artist.getValue();
		if (song.durationMs > 0 && haveAudio) sub += " · " + TimeFmt.clock(song.durationMs);
		ui.small(ui.ellipsizeSmall(sub, ps - 10), px + 5, py + ps - 12, Ui.TEXT_2);
		if (bg != null) {
			Framing fr = song.framing();
			int zx = px + ps - 4;
			if (!fr.isNone()) {
				zx -= 22;
				ui.pill(zx, py + 4, 22, 12, "Fit", 0xB0101116, Ui.TEXT, true, () -> song.setFraming(Framing.NONE), "Show the whole picture again");
				zx -= 2;
			}
			zx -= 13;
			ui.pill(zx, py + 4, 13, 12, "+", 0xB0101116, Ui.TEXT, fr.zoom() < Framing.MAX_ZOOM, () -> song.setFraming(song.framing().zoomed(1.25f)), "Zoom in");
			zx -= 15;
			ui.pill(zx, py + 4, 13, 12, "-", 0xB0101116, Ui.TEXT, fr.zoom() > 1f, () -> song.setFraming(song.framing().zoomed(1 / 1.25f)), "Zoom out");
		}

		int fx = x0 + 128, fw = w0 - 128 - 12;
		field(ui, title, fx, top + 30, fw, "NAME");
		field(ui, artist, fx, top + 58, fw, "ARTIST");

		// the audio
		int y = top + 88;
		ui.label("AUDIO", fx, y, Colors.lerp(ACCENT, 0xFFFFFFFF, 0.45f));
		y += 10;
		if (!editing) {
			ui.text("Drop an Ogg Vorbis (.ogg) file here", fx, y + 4, Ui.TEXT);
			y += 24;
		} else {
			String from = song.source.equals("link") ? "From " + song.url : "Imported from a file";
			ui.small(ui.ellipsizeSmall(from, fw), fx, y + 2, Ui.TEXT_2);
			y += 14;
		}
		// progress and messages
		if (busy()) {
			ui.small(ui.ellipsizeSmall("Importing audio...", fw - 70), fx, y, Ui.TEXT_2);
			float p = -1;
			int bw = fw - 70;
			ui.round(fx, y + 9, bw, 3, 1.5f, 0x33FFFFFF);
			if (p >= 0) ui.round(fx, y + 9, Math.max(3, Math.round(bw * p)), 3, 1.5f, ACCENT);
			else {
				int seg = bw / 4, off = (int) ((System.currentTimeMillis() / 6) % (bw + seg)) - seg;
				int a = Math.max(0, off), b = Math.min(bw, off + seg);
				if (b - a >= 3) ui.round(fx + a, y + 9, b - a, 3, 1.5f, ACCENT);
			}
			ui.pill(fx + fw - 64, y, 64, 14, "Stop", 0x40FFFFFF, Ui.TEXT, true, () -> {
				job.cancel();
				say("Cancelled", true);
			}, null);
		} else if (message != null) {
			ui.g.drawWordWrap(this.font, net.minecraft.network.chat.FormattedText.of(message), fx, y, fw, ui.a(messageBad ? 0xFFFF8A80 : 0xFF8BE39A), false);
		} else if (!haveAudio) {
			ui.small("Nothing imported yet", fx, y, Ui.TEXT_3);
		}
		y = Math.max(y + 22, top + 140);

		// disc
		int sx = x0 + 12, sw = w0 - 24;
		ui.label("DISC", sx, y, Colors.lerp(ACCENT, 0xFFFFFFFF, 0.45f));
		y += 10;
		int cell = 22, cx = sx;
		for (String d : DiscArt.VANILLA) {
			if (cx + cell > sx + sw) {
				cx = sx;
				y += cell + 2;
			}
			boolean on = d.equals(song.disc), hov = ui.over(cx, y, cell, cell);
			ui.round(cx, y, cell, cell, 4, on ? Colors.alpha(ACCENT, 0.4f) : hov ? 0x30FFFFFF : 0x18FFFFFF);
			if (on) ui.roundOutline(cx, y, cell, cell, 4, ACCENT);
			DiscArt.draw(ui, DiscArt.theme(d, song.tint), cx + 3, y + 3, 16, true);
			final String pick = d;
			hits.add(new Ui.Hit(cx, y, cell, cell, () -> song.disc = pick, Component.literal(discName(d)), false));
			cx += cell + 2;
		}
		y += cell + 6;

		// label colour: none + the 16 dyes
		ui.label("LABEL COLOUR", sx, y, Colors.lerp(ACCENT, 0xFFFFFFFF, 0.45f));
		y += 10;
		cx = sx;
		int dot = 14;
		swatch(ui, cx, y, dot, 0, "The disc's own colours");
		cx += dot + 4;
		for (DyeColor c : DyeColor.values()) {
			if (cx + dot > sx + sw) {
				cx = sx;
				y += dot + 3;
			}
			swatch(ui, cx, y, dot, c.getTextureDiffuseColor() & 0xFFFFFF, pretty(c.getName()));
			cx += dot + 4;
		}
		y += dot + 8;

		// background
		ui.label("BACKGROUND", sx, y, Colors.lerp(ACCENT, 0xFFFFFFFF, 0.45f));
		y += 10;
		int tw = 54, th = 30;
		cx = sx;
		if (song.art) {
			ArtCache.Art a = ArtCache.get(CustomLibrary.art(song.id).toString());
			bgTile(ui, cx, y, tw, th, "video", a != null && a.argb() != null ? a : null, "The video's thumbnail");
			cx += tw + 4;
		}
		for (Backgrounds.Bg b : Backgrounds.ALL) {
			if (cx + tw > sx + sw) {
				cx = sx;
				y += th + 4;
			}
			bgTile(ui, cx, y, tw, th, b.key(), Bg.forKey(b.key()), b.label());
			cx += tw + 4;
		}

		// buttons
		int by = bottom - 24, bx = x0 + w0 - 12;
		int sw2 = this.font.width("Save & play") + 20;
		bx -= sw2;
		ui.pill(bx, by, sw2, 18, "Save & play", ACCENT, 0xFF101216, haveAudio && !busy(), () -> save(true), null);
		bx -= 58;
		ui.pill(bx, by, 54, 18, "Save", 0xE0F4F5F8, 0xFF101218, haveAudio && !busy(), () -> save(false), null);
		bx -= 62;
		ui.pill(bx, by, 58, 18, "Cancel", 0x40FFFFFF, Ui.TEXT, true, this::cancel, null);
		if (editing) {
			boolean armed = System.currentTimeMillis() < deleteArmedUntil;
			int dw = this.font.width(armed ? "Sure? Delete" : "Delete") + 16;
			ui.pill(x0 + 12, by, dw, 18, armed ? "Sure? Delete" : "Delete", armed ? 0xFFB3343C : 0x30FF8A80, armed ? 0xFFFFFFFF : 0xFFFF9A90, true, () -> {
				if (System.currentTimeMillis() < deleteArmedUntil) delete();
				else deleteArmedUntil = System.currentTimeMillis() + 3000;
			}, "Deletes the song and its file");
		}

		super.render(g, mx, my, delta);
		ui.tooltip();
		poll(mx, my);
	}

	private void field(Ui ui, EditBox b, int x, int y, int w, String label) {
		if (label != null) ui.small(label, x + 1, y - 9 + 9, Ui.TEXT_3);
		int fy = label != null ? y + 8 : y;
		boolean f = b.isFocused();
		ui.round(x, fy, w, 18, 6, f ? 0xF0262934 : 0xC0101116);
		ui.roundOutline(x, fy, w, 18, 6, f ? Colors.alpha(ACCENT, 0.8f) : 0x24FFFFFF);
		b.setX(x + 6);
		b.setY(fy + 5);
		b.setWidth(w - 12);
	}

	private void swatch(Ui ui, int x, int y, int d, int rgb, String name) {
		boolean on = song.tint == rgb, hov = ui.over(x, y, d, d);
		if (on || hov) ui.circle(x + d / 2, y + d / 2, d + 4, on ? 0xFFFFFFFF : 0x60FFFFFF);
		if (rgb == 0) {
			ui.circle(x + d / 2, y + d / 2, d, 0xFF2A2C33);
			ui.icon(Ui.CROSS, x + (d - 6) / 2, y + (d - 6) / 2, Ui.TEXT_3);
		} else {
			ui.circle(x + d / 2, y + d / 2, d, 0xFF000000 | rgb);
		}
		hits.add(new Ui.Hit(x - 1, y - 1, d + 2, d + 2, () -> song.tint = rgb, Component.literal(name), false));
	}

	private void bgTile(Ui ui, int x, int y, int w, int h, String key, ArtCache.Art a, String name) {
		boolean on = key.equals(song.bg), hov = ui.over(x, y, w, h);
		Bg.draw(ui, a, x, y, w, h, 4, 0f, hov || on ? 0f : 0.3f, 0xFF1A1C22);
		ui.roundOutline(x, y, w, h, 4, on ? ACCENT : hov ? 0x90FFFFFF : 0x30FFFFFF);
		if (on) ui.roundOutline(x - 1, y - 1, w + 2, h + 2, 5, Colors.alpha(ACCENT, 0.6f));
		hits.add(new Ui.Hit(x, y, w, h, () -> {
			if (!key.equals(song.bg)) song.setFraming(Framing.NONE); // a framing belongs to its picture
			song.bg = key;
		}, Component.literal(name), false));
	}

	static String discName(String d) {
		return switch (d) {
			case "creator_music_box" -> "Creator (Music Box)";
			case "lava_chicken" -> "Lava Chicken";
			default -> Character.isDigit(d.charAt(0)) ? d : Character.toUpperCase(d.charAt(0)) + d.substring(1);
		};
	}

	private static String pretty(String dye) {
		String s = dye.replace('_', ' ');
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	// ---------------------------------------------------------------- input (polled, as on the Music screen)

	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (prevArt != null && v != 0 && x >= prevX && x < prevX + prevS && y >= prevY && y < prevY + prevS) {
			song.setFraming(song.framing().zoomed((float) Math.pow(1.15, Math.signum(v))));
			return true;
		}
		return super.mouseScrolled(x, y, h, v);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		return true; // the poll acts; see PlaylistScreen
	}

	private void poll(int mx, int my) {
		boolean down = PanelInput.leftDown();
		if (panning) {
			if (!down) panning = false;
			else if (prevArt != null && (mx != panX || my != panY)) {
				song.setFraming(song.framing().drag(mx - panX, my - panY, prevArt.width(), prevArt.height(), prevS, prevS));
				panX = mx;
				panY = my;
			}
		}
		if (down && !wasDown) {
			EditBox hit = null;
			for (EditBox b : new EditBox[] {title, artist}) {
				if (b.visible && mx >= b.getX() - 6 && mx < b.getX() + b.getWidth() + 6 && my >= b.getY() - 5 && my < b.getY() + 13) hit = b;
			}
			if (hit != null) setFocused(hit);
			else {
				setFocused(null);
				Ui.click(hits, mx, my);
			}
		}
		wasDown = down;
	}
}
