package com.whysky17.nowplaying.logic;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Where each Minecraft music track's music really starts (ms), measured from the audio by tools/IntroScan.java and
 * shipped as assets/nowplaying/intros.properties. Keys are sound paths without "sounds/" and ".ogg".
 */
public final class Intros {
	private Intros() {}

	private static Map<String, Long> table;

	/** The start for a stream path such as "minecraft:sounds/music/game/nether/warmth.ogg"; 0 if it starts at once. */
	public static long startMs(String path) {
		if (path == null) return 0;
		int colon = path.indexOf(':');
		String p = path.substring(colon + 1);
		if (p.startsWith("sounds/")) p = p.substring(7);
		if (p.endsWith(".ogg")) p = p.substring(0, p.length() - 4);
		return table().getOrDefault(p, 0L);
	}

	static synchronized Map<String, Long> table() {
		if (table != null) return table;
		Map<String, Long> t = new HashMap<>();
		try (InputStream in = Intros.class.getResourceAsStream("/assets/nowplaying/intros.properties")) {
			if (in != null) t.putAll(parse(new java.io.InputStreamReader(in, StandardCharsets.UTF_8)));
		} catch (IOException ignored) {
		}
		return table = t;
	}

	public static Map<String, Long> parse(Reader r) throws IOException {
		Properties p = new Properties();
		p.load(r);
		Map<String, Long> t = new HashMap<>();
		for (String k : p.stringPropertyNames()) {
			try {
				t.put(k, Math.max(0, Long.parseLong(p.getProperty(k).trim())));
			} catch (NumberFormatException ignored) {
			}
		}
		return t;
	}
}
