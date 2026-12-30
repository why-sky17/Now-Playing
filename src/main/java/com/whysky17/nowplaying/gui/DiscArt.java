package com.whysky17.nowplaying.gui;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.whysky17.nowplaying.logic.Colors;
import com.whysky17.nowplaying.logic.CustomSongs;
import com.whysky17.nowplaying.logic.TrackNames;
import com.whysky17.nowplaying.music.CustomLibrary;
import com.whysky17.nowplaying.music.MusicLibrary;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

/**
 * Every track's record is a vanilla music disc, pixel for pixel. A disc track shows its own disc. The rest of the game's
 * music gets a vanilla disc picked by its file (so each track keeps its own look) with the label re-coloured to its
 * category: green for the Overworld, orange for the Nether, purple for the End ({@link Colors#recolorLabel}). Custom
 * songs show the disc and label tint chosen for them. Read through the resource manager, so a pack's discs are used.
 */
public final class DiscArt {
	private DiscArt() {}

	public record Disc(Identifier id, int w, int h) {}

	/** Every vanilla disc, in the order the theme picker shows them. */
	public static final List<String> VANILLA = List.of("13", "cat", "blocks", "chirp", "far", "mall", "mellohi", "stal", "strad", "ward",
			"11", "wait", "otherside", "5", "pigstep", "relic", "precipice", "creator", "creator_music_box", "tears", "lava_chicken");
	/** Discs given to the game's non-disc music: clean labels that take a new colour well. */
	private static final List<String> STYLES = List.of("cat", "blocks", "chirp", "far", "mall", "mellohi", "stal", "strad", "wait",
			"otherside", "relic", "pigstep", "precipice", "creator");

	private static final Map<String, Disc> CACHE = new HashMap<>();
	private static int counter;

	/** Drops everything (a resource reload changes the textures underneath). */
	public static void clear() {
		for (Disc d : CACHE.values()) if (d != null && d.id().getNamespace().equals("nowplaying")) Minecraft.getInstance().getTextureManager().release(d.id());
		CACHE.clear();
	}

	/** Kept for the card: the accent no longer decides anything the track itself doesn't. */
	public static Disc get(String trackId, int accent) {
		return forTrack(trackId);
	}

	public static Disc forTrack(String trackId) {
		if (trackId == null) return theme("13", 0);
		CustomSongs.Song c = CustomLibrary.songs().byTrack(trackId);
		if (c != null) return theme(c.disc, c.tint);
		String own = ownDisc(trackId);
		if (own != null) return theme(own, 0);
		TrackNames.Name n = MusicLibrary.name(trackId);
		int accent = Panel.trackColor(n, trackId) & 0xFFFFFF;
		return theme(styleFor(trackId), accent == 0 ? 1 : accent);
	}

	/** The disc a non-disc track wears: fixed per file. */
	static String styleFor(String trackId) {
		String file = trackId.substring(trackId.lastIndexOf('/') + 1);
		return STYLES.get(Math.floorMod(file.hashCode() * 31 + 7, STYLES.size()));
	}

	/** A vanilla disc, its label tinted to {@code tint} (RGB; 0 = its own colours). Null if the texture is missing. */
	public static Disc theme(String disc, int tint) {
		String key = disc + "#" + Integer.toHexString(tint);
		if (CACHE.containsKey(key)) return CACHE.get(key);
		Disc d = null;
		try {
			d = load("textures/item/music_disc_" + disc + ".png", tint);
			if (d == null) d = load("textures/item/music_disc_cat.png", tint);
		} catch (Exception e) {
			d = null;
		}
		CACHE.put(key, d);
		return d;
	}

	/** "cat" for minecraft:records/cat (a disc track), else null. */
	static String ownDisc(String trackId) {
		if (trackId == null || !trackId.contains(":records/")) return null;
		return trackId.substring(trackId.lastIndexOf('/') + 1);
	}

	/** Draws a disc at {@code size} GUI units (16 or 32 keep its pixels whole); dimmed when not {@code lit}. */
	static void draw(Ui ui, Disc d, int x, int y, int size, boolean lit) {
		if (d == null || ui.alpha < 0.02f) return;
		ui.g.blit(RenderPipelines.GUI_TEXTURED, d.id(), x, y, 0f, 0f, size, size, d.w(), d.h(), d.w(), d.h(), ui.a(lit ? 0xFFFFFFFF : 0xFF8A8A90));
	}

	private static Disc load(String path, int tint) throws Exception {
		var rm = Minecraft.getInstance().getResourceManager();
		Resource r = rm.getResource(Identifier.withDefaultNamespace(path)).orElse(null);
		if (r == null) return null;
		NativeImage img;
		try (InputStream in = r.open()) {
			img = NativeImage.read(in);
		}
		if (tint != 0) {
			int w = img.getWidth(), h = img.getHeight();
			int[] px = new int[w * h];
			for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = img.getPixel(x, y);
			int[] out = Colors.tintLabel(px, 0xFF000000 | tint);
			for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setPixel(x, y, out[y * w + x]);
		}
		Identifier id = Identifier.fromNamespaceAndPath("nowplaying", "disc/" + (counter++));
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "nowplaying disc", img));
		return new Disc(id, img.getWidth(), img.getHeight());
	}
}
