package com.whysky17.nowplaying.logic;

import java.util.Locale;
import java.util.function.Function;

/**
 * Turns a music file's id ({@code minecraft:music/game/sweden}) into what the card shows. Recent versions ship the names in
 * its own lang file as {@code "music.game.sweden": "C418 - Sweden"} (the key is the file id's short language key, the
 * same one its Now Playing toast reads); discs are {@code "jukebox_song.minecraft.cat": "C418 - cat"}. Anything without a
 * lang entry (a resource pack's or a mod's own track) is named from its file. No game classes: the lang lookup is passed in.
 */
public final class TrackNames {
	private TrackNames() {}

	public record Name(String title, String artist, String category) {}

	/** {@code Identifier.toShortLanguageKey()}: the path with '/' as '.', the namespace dropped for minecraft. */
	public static String shortLanguageKey(String location) {
		int c = location.indexOf(':');
		String ns = c < 0 ? "minecraft" : location.substring(0, c);
		String path = (c < 0 ? location : location.substring(c + 1)).replace('/', '.');
		return ns.equals("minecraft") ? path : ns + "." + path;
	}

	/**
	 * @param location the sound file id, e.g. {@code minecraft:music/game/sweden} or {@code minecraft:records/cat}
	 * @param lang     a translation, or null when there is none
	 */
	public static Name describe(String location, Function<String, String> lang) {
		String category = category(location);
		String text = lang.apply(shortLanguageKey(location));
		if (text == null && isDisc(location)) {
			String ns = namespace(location);
			text = lang.apply("jukebox_song." + ns + "." + lastSegment(location));
		}
		if (text != null && !text.isBlank()) {
			Name split = split(text);
			if (split != null) return new Name(split.title(), split.artist(), category);
			return new Name(text.strip(), "Minecraft", category);
		}
		return new Name(prettyFile(lastSegment(location)), "Minecraft", category);
	}

	/** "C418 - Sweden" → (Sweden, C418). Splits on the first " - ", so a title with a dash of its own survives. */
	public static Name split(String text) {
		int i = text.indexOf(" - ");
		if (i <= 0 || i + 3 >= text.length()) return null;
		return new Name(text.substring(i + 3).strip(), text.substring(0, i).strip(), "");
	}

	/** Where the file lives, as a short label: Overworld, Nether, The End, Creative, Menu, Underwater, Disc. */
	public static String category(String location) {
		String p = path(location);
		if (p.startsWith("records/")) return "Disc";
		if (p.startsWith("music/menu/")) return "Menu";
		if (p.startsWith("music/game/nether/")) return "Nether";
		if (p.startsWith("music/game/end/")) return "The End";
		if (p.startsWith("music/game/creative/")) return "Creative";
		if (p.startsWith("music/game/water/")) return "Underwater";
		if (p.startsWith("music/game/")) return "Overworld";
		return "Music";
	}

	public static boolean isDisc(String location) {
		return path(location).startsWith("records/");
	}

	/** "dragon_fish" → "Dragon Fish", "11" → "11". */
	public static String prettyFile(String file) {
		StringBuilder b = new StringBuilder();
		for (String w : file.split("[_\\-]+")) {
			if (w.isEmpty()) continue;
			if (b.length() > 0) b.append(' ');
			b.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
		}
		return b.length() == 0 ? file : b.toString();
	}

	/** Lower-case words a search matches against: title, artist, category and the file name. */
	public static String searchText(Name n, String location) {
		return (n.title() + " " + n.artist() + " " + n.category() + " " + lastSegment(location).replace('_', ' ')).toLowerCase(Locale.ROOT);
	}

	/** Every space-separated word of the query must appear somewhere. Empty query matches everything. */
	public static boolean matches(String haystack, String query) {
		for (String w : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
			if (!w.isEmpty() && !haystack.contains(w)) return false;
		}
		return true;
	}

	static String namespace(String location) {
		int c = location.indexOf(':');
		return c < 0 ? "minecraft" : location.substring(0, c);
	}

	static String path(String location) {
		int c = location.indexOf(':');
		return c < 0 ? location : location.substring(c + 1);
	}

	static String lastSegment(String location) {
		String p = path(location);
		return p.substring(p.lastIndexOf('/') + 1);
	}
}
