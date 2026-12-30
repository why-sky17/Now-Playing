package com.whysky17.nowplaying.media;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.lwjgl.stb.STBImage;
import org.lwjgl.stb.STBImageResize;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import com.whysky17.nowplaying.logic.Colors;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Album art / video thumbnails as GUI textures. Decoded with the game's own stb_image (PNG and JPEG) off the render
 * thread, uploaded on it. Keeps the last few; older ones are released. Each picture also yields an accent colour.
 */
public final class ArtCache {
	private ArtCache() {}

	/** {@code grid}: the picture averaged down to {@link #GRID} x {@link #GRID} colours, for the card's blurred backdrop (null on failure). */
	public record Art(Identifier id, int width, int height, int accent, int[] grid, int[] argb) {}

	public static final int GRID = 4;

	private record Decoded(NativeImage image, int accent, int[] grid) {}

	private static final int MAX = 28;
	private static final int FALLBACK_ACCENT = 0xFFFF4E5B;
	private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Now Playing art");
		t.setDaemon(true);
		return t;
	});

	private static final Map<String, Art> READY = new LinkedHashMap<>(16, 0.75f, true);
	private static final Map<String, CompletableFuture<Decoded>> PENDING = new LinkedHashMap<>();
	private static int counter;

	/** A picture inside the mod's jar ({@code /assets/...}), kept at up to 960 px: the backgrounds. Null while it loads. */
	public static Art resource(String path) {
		return get("res:" + path);
	}

	/** The art for this file, or null while it loads (or if it can't). Call on the render thread. */
	public static Art get(String file) {
		if (file == null || file.isEmpty()) return null;
		Art a = READY.get(file);
		if (a != null) return a;
		CompletableFuture<Decoded> f = PENDING.get(file);
		if (f == null) {
			PENDING.put(file, CompletableFuture.supplyAsync(() -> file.startsWith("res:") ? decodeResource(file.substring(4)) : decode(Path.of(file)), IO));
			return null;
		}
		if (!f.isDone()) return null;
		PENDING.remove(file);
		Decoded d = f.getNow(null);
		if (d == null) {
			READY.put(file, new Art(null, 0, 0, FALLBACK_ACCENT, null, null)); // remember the failure; no retry storm
			return READY.get(file);
		}
		Identifier id = Identifier.fromNamespaceAndPath("nowplaying", "art/" + (counter++));
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "nowplaying art", d.image()));
		Art art = new Art(id, d.image().getWidth(), d.image().getHeight(), d.accent(), d.grid(), d.image().getPixels());
		READY.put(file, art);
		while (READY.size() > MAX) {
			String oldest = READY.keySet().iterator().next();
			Art old = READY.remove(oldest);
			if (old.id() != null) Minecraft.getInstance().getTextureManager().release(old.id());
		}
		return art;
	}

	private static Decoded decodeResource(String path) {
		try (java.io.InputStream in = ArtCache.class.getResourceAsStream(path)) {
			if (in == null) return null;
			byte[] all = in.readAllBytes();
			ByteBuffer src = MemoryUtil.memAlloc(all.length);
			try {
				src.put(all).flip();
				return decode(src, 960);
			} finally {
				MemoryUtil.memFree(src);
			}
		} catch (IOException e) {
			return null;
		}
	}

	private static Decoded decode(Path file) {
		ByteBuffer src = null;
		try (FileChannel ch = FileChannel.open(file, StandardOpenOption.READ)) {
			long size = ch.size();
			if (size <= 0 || size > 32L << 20) return null;
			src = MemoryUtil.memAlloc((int) size);
			while (src.hasRemaining()) if (ch.read(src) < 0) break;
			src.flip();
			return decode(src, 256);
		} catch (IOException e) {
			return null;
		} finally {
			if (src != null) MemoryUtil.memFree(src);
		}
	}

	private static Decoded decode(ByteBuffer src, int maxDim) {
		{
			try (MemoryStack stack = MemoryStack.stackPush()) {
				IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), comp = stack.mallocInt(1);
				ByteBuffer px = STBImage.stbi_load_from_memory(src, w, h, comp, 4);
				if (px == null) return null;
				try {
					int iw = w.get(0), ih = h.get(0);
					float scale = Math.min(1f, maxDim / (float) Math.max(iw, ih));
					int ow = Math.max(1, Math.round(iw * scale)), oh = Math.max(1, Math.round(ih * scale));
					NativeImage img = new NativeImage(ow, oh, false);
					ByteBuffer dst = MemoryUtil.memByteBuffer(img.getPointer(), ow * oh * 4);
					if (ow == iw && oh == ih) MemoryUtil.memCopy(px, dst);
					else STBImageResize.stbir_resize_uint8(px, iw, ih, iw * 4, dst, ow, oh, ow * 4, 4);
					byte[] sample = new byte[ow * oh * 4];
					dst.get(0, sample);
					return new Decoded(img, Colors.accentFrom(sample, FALLBACK_ACCENT), Colors.grid(sample, ow, oh, GRID, GRID));
				} finally {
					STBImage.stbi_image_free(px);
				}
			}
		}
	}
}
