package com.whysky17.nowplaying.logic;

import java.util.List;
import java.util.Map;

/** Original landscapes for the music cards and playlist editor. */
public final class Backgrounds {
	private Backgrounds() {}

	public record Bg(String key, String label) {}

	/** Every picture, in the order the custom-song picker shows them. */
	public static final List<Bg> ALL = List.of(
			new Bg("overworld", "Lakeside"), new Bg("creative", "Sky meadow"), new Bg("underwater", "Deep ocean"),
			new Bg("nether", "Lava sea"), new Bg("end", "The End"), new Bg("menu", "Autumn"), new Bg("disc", "Cherry sunset"),
			new Bg("custom", "Cherry grove"), new Bg("endcity", "End city"), new Bg("cave", "Lush cave"),
			new Bg("village", "Village"), new Bg("forest", "Oak forest"), new Bg("desert", "Desert"), new Bg("junglelake", "Jungle lake"),
			new Bg("wheat", "Wheat field"), new Bg("cherrynight", "Cherry night"), new Bg("palegarden", "Pale garden"));

	private static final Map<String, String> BY_CATEGORY = Map.of(
			"Overworld", "overworld", "Creative", "creative", "Underwater", "underwater", "Nether", "nether", "The End", "end",
			"Menu", "menu", "Disc", "disc", "Custom", "custom", "Music", "overworld");

	/** The picture for a music category ("Nether" → nether). */
	public static String forCategory(String category) {
		return category == null ? "overworld" : BY_CATEGORY.getOrDefault(category, "overworld");
	}

	public static boolean exists(String key) {
		for (Bg b : ALL) if (b.key().equals(key)) return true;
		return false;
	}

	public static String resource(String key) {
		return "/assets/nowplaying/bg/" + key + ".png";
	}
}
