package com.whysky17.nowplaying.music;

import java.nio.file.Files;
import java.nio.file.Path;

import com.whysky17.nowplaying.NowPlaying;
import com.whysky17.nowplaying.logic.CustomSongs;
import com.whysky17.nowplaying.logic.TrackNames;

import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.resources.Identifier;
import net.minecraft.util.valueproviders.ConstantFloat;

/** The custom songs as the game sees them: a {@link Sound} per song whose stream {@link McAudio} opens from our folder. */
public final class CustomLibrary {
	private CustomLibrary() {}

	private static Path file, dir;
	private static CustomSongs songs = new CustomSongs();
	private static int version;

	public static void init(Path config, Path folder) {
		file = config;
		dir = folder;
		songs = CustomSongs.load(config);
		version++;
	}

	public static CustomSongs songs() {
		return songs;
	}

	public static Path dir() {
		return dir;
	}

	/** Bumped on every change, so the library rebuilds. */
	public static int version() {
		return version;
	}

	public static void changed() {
		version++;
		try {
			if (file != null) songs.save(file);
		} catch (Exception e) {
			NowPlaying.LOG.warn("Could not save custom songs: {}", e.toString());
		}
	}

	public static Path audio(String id) {
		return dir.resolve(id + ".ogg");
	}

	public static Path art(String id) {
		return dir.resolve(id + ".jpg");
	}

	/** The song's Ogg file for the path the sound engine asks for ({@code nowplaying:sounds/custom/<id>.ogg}), else null. */
	public static Path fileFor(Identifier soundPath) {
		if (dir == null || soundPath == null || !soundPath.getNamespace().equals(CustomSongs.NAMESPACE)) return null;
		String p = soundPath.getPath();
		if (!p.startsWith("sounds/custom/") || !p.endsWith(".ogg")) return null;
		String id = p.substring("sounds/custom/".length(), p.length() - 4);
		return CustomSongs.validId(id) ? audio(id) : null;
	}

	public static Sound sound(CustomSongs.Song s) {
		return new Sound(Identifier.fromNamespaceAndPath(CustomSongs.NAMESPACE, "custom/" + s.id), ConstantFloat.of(1f), ConstantFloat.of(1f), 1,
				Sound.Type.FILE, true, false, 16);
	}

	public static TrackNames.Name name(CustomSongs.Song s) {
		return new TrackNames.Name(s.title, s.artist.isBlank() ? (s.source.equals("link") ? "From a video" : "Your song") : s.artist, "Custom");
	}

	public static boolean playable(CustomSongs.Song s) {
		return dir != null && Files.isRegularFile(audio(s.id));
	}
}
