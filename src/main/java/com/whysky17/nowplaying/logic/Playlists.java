package com.whysky17.nowplaying.logic;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

/**
 * The user's playlists, {@code config/nowplaying-playlists.json}. A track is stored as its sound file id
 * ({@code minecraft:music/game/sweden}), so the list survives language changes and resource packs. Gson only (the game
 * ships it), so the check runs this directly.
 */
public final class Playlists {

	public static final class Playlist {
		public String name;
		public String mode = PlayQueue.Mode.LOOP.name();
		public List<String> tracks = new ArrayList<>();
		/** Tracks switched off for now: they stay in the list but shuffle and loop pass them by. */
		public List<String> off = new ArrayList<>();
		/** Its look: a background key (null = the first track's landscape), its framing, a disc (null = the tracks' own) and label tint. */
		public String bg;
		public float bgZoom = 1f, bgX = 0.5f, bgY = 0.5f;
		public String disc;
		public int tint;
		/** Folded up in the Music screen: just its banner shows. */
		public boolean collapsed;

		public Framing framing() {
			return new Framing(bgZoom, bgX, bgY);
		}

		public void setFraming(Framing f) {
			bgZoom = f.zoom();
			bgX = f.fx();
			bgY = f.fy();
		}

		public Playlist() {}

		public Playlist(String name) {
			this.name = name;
		}

		public PlayQueue.Mode mode() {
			return PlayQueue.Mode.parse(mode);
		}

		public boolean isOff(String track) {
			return off.contains(track);
		}

		/** Switches a track off (skipped by shuffle and loop) or back on. */
		public void toggleOff(String track) {
			if (!off.remove(track) && tracks.contains(track)) off.add(track);
		}

		/** The tracks shuffle and loop choose from: the list without the switched-off ones. */
		public List<String> playable() {
			if (off.isEmpty()) return tracks;
			List<String> p = new ArrayList<>(tracks);
			p.removeAll(off);
			return p;
		}

		/**
		 * Where the queue goes on from: the track itself, or for a switched-off one (played by a click) the last
		 * playable track above it, so loop carries on with the next playable one below it.
		 */
		public String anchor(String track) {
			if (track == null || !off.contains(track)) return track;
			int i = tracks.indexOf(track);
			for (int k = 1; i >= 0 && k <= tracks.size(); k++) {
				String t = tracks.get(Math.floorMod(i - k, tracks.size()));
				if (!off.contains(t)) return t;
			}
			return null;
		}
	}

	public List<Playlist> lists = new ArrayList<>();
	/** The playlist driving the music, by name; null: vanilla picks the music. */
	public String active;
	/** Favourite tracks (sound file ids), in the order they were starred. */
	public List<String> favourites = new ArrayList<>();
	/** CLASSIC: the game picks (gapless); FAVOURITES: only favourites, shuffled. An active playlist outranks both. */
	public String musicMode = MusicMode.CLASSIC.name();

	public enum MusicMode {
		CLASSIC("Classic"), FAVOURITES("Favourites");

		public final String label;

		MusicMode(String label) {
			this.label = label;
		}

		public static MusicMode parse(String s) {
			try {
				return s == null ? CLASSIC : valueOf(s.strip().toUpperCase(java.util.Locale.ROOT));
			} catch (IllegalArgumentException e) {
				return CLASSIC;
			}
		}
	}

	public MusicMode mode() {
		return MusicMode.parse(musicMode);
	}

	public boolean isFavourite(String track) {
		return track != null && favourites.contains(track);
	}

	/** Stars or unstars; returns whether it is a favourite now. */
	public boolean toggleFavourite(String track) {
		if (track == null || track.isBlank()) return false;
		if (favourites.remove(track)) return false;
		favourites.add(track);
		return true;
	}

	/** Favourites-only is what picks the music: the mode is on, no playlist outranks it, and there is something starred. */
	public boolean favouritesDrive() {
		return mode() == MusicMode.FAVOURITES && activeList() == null && !favourites.isEmpty();
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	public Playlist byName(String name) {
		if (name == null) return null;
		for (Playlist p : lists) if (p.name.equals(name)) return p;
		return null;
	}

	public Playlist activeList() {
		return byName(active);
	}

	/** "Playlist", "Playlist 2", ... whichever is free. */
	public String freshName(String base) {
		if (byName(base) == null) return base;
		for (int i = 2; ; i++) if (byName(base + " " + i) == null) return base + " " + i;
	}

	/** Renames, keeping names unique and non-empty; the active pointer follows. Returns the name it got. */
	public String rename(Playlist p, String wanted) {
		String w = wanted == null ? "" : wanted.strip();
		if (w.isEmpty()) w = "Playlist";
		if (w.equals(p.name)) return w;
		String old = p.name;
		p.name = "\u0000"; // out of the way while picking a free name
		String got = freshName(w);
		p.name = got;
		if (old != null && old.equals(active)) active = got;
		return got;
	}

	/** Adds a track once; returns false if it was already there. */
	public static boolean add(Playlist p, String track) {
		if (p.tracks.contains(track)) return false;
		p.tracks.add(track);
		return true;
	}

	public static void move(Playlist p, int index, int delta) {
		int to = index + delta;
		if (index < 0 || index >= p.tracks.size() || to < 0 || to >= p.tracks.size()) return;
		p.tracks.add(to, p.tracks.remove(index));
	}

	public void delete(Playlist p) {
		lists.remove(p);
		if (p.name.equals(active)) active = null;
	}

	/** Reads the file; a missing or broken file gives an empty set (a broken one is kept as .bak). */
	public static Playlists load(Path file) {
		if (!Files.exists(file)) return new Playlists();
		try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			Playlists p = GSON.fromJson(r, Playlists.class);
			return p == null ? new Playlists() : p.cleaned();
		} catch (IOException | JsonParseException e) {
			try {
				Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				// nothing more to do
			}
			return new Playlists();
		}
	}

	public void save(Path file) throws IOException {
		Files.createDirectories(file.getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
			GSON.toJson(this, w);
		}
		Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	public String toJson() {
		return GSON.toJson(this);
	}

	public static Playlists fromJson(String json) {
		Playlists p = GSON.fromJson(json, Playlists.class);
		return p == null ? new Playlists() : p.cleaned();
	}

	/** Hand-edited files: nulls out, duplicate names and tracks merged away, active must exist. */
	Playlists cleaned() {
		if (lists == null) lists = new ArrayList<>();
		List<Playlist> in = new ArrayList<>(lists);
		lists = new ArrayList<>();
		for (Playlist p : in) {
			if (p == null) continue;
			if (p.tracks == null) p.tracks = new ArrayList<>();
			List<String> t = new ArrayList<>();
			for (String s : p.tracks) if (s != null && !s.isBlank() && !t.contains(s.strip())) t.add(s.strip());
			p.tracks = t;
			if (p.off == null) p.off = new ArrayList<>();
			p.setFraming(p.framing());
			if (p.bg != null && !Backgrounds.exists(p.bg)) p.bg = null;
			if (p.disc != null && !p.disc.matches("[a-z0-9_]{1,40}")) p.disc = null;
			p.tint &= 0xFFFFFF;
			p.off = new ArrayList<>(new java.util.LinkedHashSet<>(p.off.stream().filter(t::contains).toList()));
			p.mode = PlayQueue.Mode.parse(p.mode).name();
			String n = p.name == null || p.name.isBlank() ? "Playlist" : p.name.strip();
			p.name = null;
			p.name = freshName(n);
			lists.add(p);
		}
		if (byName(active) == null) active = null;
		List<String> f = new ArrayList<>();
		if (favourites != null) for (String s : favourites) if (s != null && !s.isBlank() && !f.contains(s.strip())) f.add(s.strip());
		favourites = f;
		musicMode = MusicMode.parse(musicMode).name();
		return this;
	}
}
