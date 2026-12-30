package com.whysky17.nowplaying.music;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.whysky17.nowplaying.logic.TrackNames;
import com.whysky17.nowplaying.mixin.WeighedSoundEventsAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.client.sounds.Weighted;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;

/**
 * Every music file the game can play: the files behind each {@code music.*} sound event (game, menu, creative, every
 * biome, Nether, End, underwater) and each {@code music_disc.*}, from the loaded sound registry, so resource-pack and
 * modded music shows up too. One entry per file.
 */
public final class MusicLibrary {
	private MusicLibrary() {}

	public record Track(String id, Sound sound, TrackNames.Name name, String search) {}

	private static final List<String> CATEGORY_ORDER = List.of("Overworld", "Creative", "Underwater", "Nether", "The End", "Menu", "Disc", "Custom", "Music");

	private static Map<String, Track> byId = Map.of();
	private static List<Track> ordered = List.of();
	private static int builtFor = -1;

	public static List<Track> all() {
		ensure();
		return ordered;
	}

	public static Track get(String id) {
		ensure();
		return byId.get(id);
	}

	/** The registry is rebuilt on every resource reload; its size changing (or the first call) rebuilds the library. */
	private static void ensure() {
		SoundManager sm = Minecraft.getInstance().getSoundManager();
		int size = sm.getAvailableSounds().size() * 1000 + CustomLibrary.version();
		if (size == builtFor && !ordered.isEmpty()) return;
		Map<String, Track> map = new LinkedHashMap<>();
		for (Identifier id : sm.getAvailableSounds()) {
			String p = id.getPath();
			if (!p.startsWith("music.") && !p.startsWith("music_disc.")) continue;
			collect(sm, sm.getSoundEvent(id), map, new HashSet<>());
		}
		// your own songs, after the game's
		for (com.whysky17.nowplaying.logic.CustomSongs.Song c : CustomLibrary.songs().songs) {
			if (!CustomLibrary.playable(c)) continue;
			TrackNames.Name n = CustomLibrary.name(c);
			map.put(c.trackId(), new Track(c.trackId(), CustomLibrary.sound(c), n, TrackNames.searchText(n, c.trackId()) + " custom"));
		}
		List<Track> list = new ArrayList<>(map.values());
		list.sort(Comparator.<Track>comparingInt(t -> rank(t.name().category()))
				.thenComparing(t -> t.name().title().toLowerCase(Locale.ROOT)));
		byId = map;
		ordered = List.copyOf(list);
		builtFor = size;
	}

	private static void collect(SoundManager sm, WeighedSoundEvents ev, Map<String, Track> out, Set<Object> seen) {
		if (ev == null || !seen.add(ev)) return;
		for (Weighted<Sound> w : ((WeighedSoundEventsAccessor) ev).nowplaying$list()) {
			if (w instanceof WeighedSoundEvents nested) {
				collect(sm, nested, out, seen);
			} else if (w instanceof Sound s) {
				if (s.getType() == Sound.Type.SOUND_EVENT) collect(sm, sm.getSoundEvent(s.getLocation()), out, seen);
				else add(s, out);
			} else {
				// SoundManager's anonymous "another event" entry: its files come out of getSound, a random one at a time
				RandomSource r = RandomSource.create(17);
				for (int i = 0; i < 48; i++) {
					Sound s = w.getSound(r);
					if (s != null && s.getType() == Sound.Type.FILE && s != SoundManager.EMPTY_SOUND && s != SoundManager.INTENTIONALLY_EMPTY_SOUND) add(s, out);
				}
			}
		}
	}

	private static void add(Sound s, Map<String, Track> out) {
		String id = s.getLocation().toString();
		if (out.containsKey(id)) return;
		TrackNames.Name n = name(id);
		out.put(id, new Track(id, s, n, TrackNames.searchText(n, id)));
	}

	/** The card's name for a file id, from the game's own lang file. */
	public static TrackNames.Name name(String id) {
		com.whysky17.nowplaying.logic.CustomSongs.Song c = CustomLibrary.songs().byTrack(id);
		if (c != null) return CustomLibrary.name(c);
		Language lang = Language.getInstance();
		return TrackNames.describe(id, k -> lang.has(k) ? lang.getOrDefault(k) : null);
	}

	private static int rank(String category) {
		int i = CATEGORY_ORDER.indexOf(category);
		return i < 0 ? CATEGORY_ORDER.size() : i;
	}
}
