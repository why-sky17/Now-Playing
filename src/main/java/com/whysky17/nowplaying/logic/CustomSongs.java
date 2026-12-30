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
import java.util.Locale;
import java.util.Random;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

/**
 * Your own songs: imported from a local Ogg Vorbis file, converted once to Ogg Vorbis in
 * {@code <game dir>/nowplaying/custom/<id>.ogg}, each with a name, a vanilla disc (and a tint for its label) and a
 * background. Stored in {@code config/nowplaying-custom.json}. Their track ids are {@code nowplaying:custom/<id>}, so
 * they sit in playlists and favourites beside the game's own music.
 */
public final class CustomSongs {
	public static final String NAMESPACE = "nowplaying", PREFIX = NAMESPACE + ":custom/";

	public static final class Song {
		public String id = "";
		public String title = "";
		public String artist = "";
		/** A vanilla disc's name: cat, 13, pigstep, ... */
		public String disc = "cat";
		/** RGB the disc's label is tinted to; 0 = the disc's own colours. */
		public int tint;
		/** A background key ({@link Backgrounds}), or "video" for the link's own thumbnail. */
		public String bg = "custom";
		/** How the background is framed: zoom (1-4) and the picture point (0-1) in the middle. */
		public float bgZoom = 1f, bgX = 0.5f, bgY = 0.5f;

		public Framing framing() {
			return new Framing(bgZoom, bgX, bgY);
		}

		public void setFraming(Framing f) {
			bgZoom = f.zoom();
			bgX = f.fx();
			bgY = f.fy();
		}
		/** "file" or "link". */
		public String source = "file";
		public String url = "";
		public long durationMs;
		/** A thumbnail saved beside the audio as {@code <id>.jpg}. */
		public boolean art;
		public long added;

		public String trackId() {
			return PREFIX + id;
		}
	}

	public List<Song> songs = new ArrayList<>();

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/** The song id of a track id, or null when it isn't one of ours. */
	public static String idOf(String trackId) {
		if (trackId == null || !trackId.startsWith(PREFIX)) return null;
		String id = trackId.substring(PREFIX.length());
		return validId(id) ? id : null;
	}

	/** Ids are 8 lower-case hex digits: safe as a file name and in a resource path. */
	public static boolean validId(String id) {
		return id != null && id.matches("[0-9a-f]{8}");
	}

	public String newId(Random r) {
		for (;;) {
			String id = String.format(Locale.ROOT, "%08x", r.nextInt());
			if (find(id) == null) return id;
		}
	}

	public Song find(String id) {
		for (Song s : songs) if (s.id.equals(id)) return s;
		return null;
	}

	public Song byTrack(String trackId) {
		String id = idOf(trackId);
		return id == null ? null : find(id);
	}

	/** A title from a file name: "my_song-final (1).mp3" → "My song-final (1)". */
	public static String titleFromFile(String fileName) {
		String n = fileName.replace('\\', '/');
		n = n.substring(n.lastIndexOf('/') + 1);
		int dot = n.lastIndexOf('.');
		if (dot > 0) n = n.substring(0, dot);
		n = n.replace('_', ' ').strip();
		if (n.isEmpty()) return "My song";
		return Character.toUpperCase(n.charAt(0)) + n.substring(1);
	}

	public static boolean looksLikeAudio(String fileName) {
		return fileName.toLowerCase(Locale.ROOT).endsWith(".ogg");
	}

	// ---------------------------------------------------------------- file

	public static CustomSongs load(Path file) {
		if (!Files.exists(file)) return new CustomSongs();
		try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			CustomSongs c = GSON.fromJson(r, CustomSongs.class);
			return cleaned(c);
		} catch (IOException | JsonParseException | IllegalStateException e) {
			try {
				Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {}
			return new CustomSongs();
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

	/** Drops entries a hand edit broke (bad ids, duplicates) and fills missing fields. */
	static CustomSongs cleaned(CustomSongs c) {
		CustomSongs out = new CustomSongs();
		if (c == null || c.songs == null) return out;
		for (Song s : c.songs) {
			if (s == null || !validId(s.id) || out.find(s.id) != null) continue;
			if (s.title == null || s.title.isBlank()) s.title = "My song";
			if (s.artist == null) s.artist = "";
			if (s.disc == null || !s.disc.matches("[a-z0-9_]{1,40}")) s.disc = "cat";
			if (s.bg == null || s.bg.isBlank()) s.bg = "custom";
			if (s.source == null) s.source = "file";
			if (s.url == null) s.url = "";
			s.tint &= 0xFFFFFF;
			s.setFraming(s.framing()); // clamps a hand-edited or missing framing
			out.songs.add(s);
		}
		return out;
	}
}
