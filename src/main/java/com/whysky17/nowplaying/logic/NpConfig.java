package com.whysky17.nowplaying.logic;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** {@code config/nowplaying.properties}: which cards show where. No game classes. */
public final class NpConfig {
	public static boolean enabled = true;
	public static boolean showMinecraft = true;
	public static boolean inCreative = true;
	public static boolean spinDisc = true;
	/** Minecraft music without vanilla's minutes of silence: the next track starts a second after one ends. */
	public static boolean gapless = true;
	/** Minecraft music: the track that just ended starts again instead of vanilla picking another. Off by default. */
	public static boolean mcRepeat = false;
	/** Minecraft music: skip a silent intro (Warmth opens with a minute of near-silence). On by default. */
	public static boolean skipSilence = true;

	private static Path file;

	public static void reset() {
		enabled = showMinecraft = inCreative = spinDisc = gapless = skipSilence = true;
		mcRepeat = false;
	}

	public static String load(Path path) {
		file = path;
		reset();
		if (!Files.exists(path)) return null;
		Properties p = new Properties();
		try (Reader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			p.load(r);
		} catch (IOException e) {
			return "Could not read " + path + ": " + e;
		}
		enabled = bool(p, "enabled");
		showMinecraft = bool(p, "showMinecraft");
		inCreative = bool(p, "inCreative");
		spinDisc = bool(p, "spinDisc");
		gapless = bool(p, "gapless");
		skipSilence = bool(p, "skipSilence");
		mcRepeat = Boolean.parseBoolean(p.getProperty("mcRepeat", "false").trim());
		return null;
	}

	public static String save() {
		if (file == null) return null;
		try {
			Files.createDirectories(file.getParent());
			try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
				w.write("# Now Playing: the music panel beside your inventory. Playlists are in nowplaying-playlists.json.\n");
				w.write("enabled=" + enabled + "\n");
				w.write("showMinecraft=" + showMinecraft + "\n");
				w.write("inCreative=" + inCreative + "\n");
				w.write("spinDisc=" + spinDisc + "\n");
				w.write("gapless=" + gapless + "\n");
				w.write("skipSilence=" + skipSilence + "\n");
				w.write("mcRepeat=" + mcRepeat + "\n");
			}
		} catch (IOException e) {
			return "Could not write " + file + ": " + e;
		}
		return null;
	}

	private static boolean bool(Properties p, String k) {
		String v = p.getProperty(k);
		return v == null || Boolean.parseBoolean(v.trim());
	}

	private NpConfig() {}
}
