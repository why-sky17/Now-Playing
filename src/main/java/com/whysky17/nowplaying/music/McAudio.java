package com.whysky17.nowplaying.music;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.whysky17.nowplaying.logic.Intros;
import com.whysky17.nowplaying.logic.NpConfig;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

/**
 * Opens the music's audio stream for the sound engine (at HEAD of {@code SoundBufferLibrary.getStream}, see the mixins): our own
 * songs from our folder, and any Minecraft music started part way in (a seek) or past a silent intro. Everything else
 * goes to vanilla untouched.
 */
public final class McAudio {
	private McAudio() {}

	/** Where a music instance really started in its file, and when its first sample was ready. */
	public static final class Info {
		public volatile long offsetMs;
		public volatile long readyNanos;
	}

	private static SoundInstance playing; // the instance SoundEngine.play is busy with (render thread)
	private static final Map<SoundInstance, Info> INFO = Collections.synchronizedMap(new WeakHashMap<>());
	private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Now Playing audio");
		t.setDaemon(true);
		return t;
	});

	public static void enter(SoundInstance s) {
		playing = s;
	}

	public static void exit() {
		playing = null;
	}

	public static Info info(SoundInstance s) {
		return s == null ? null : INFO.get(s);
	}

	private static boolean inner; // our own call to the library: not intercepted again

	/**
	 * Called at HEAD of {@code SoundBufferLibrary.getStream} (not a redirect in {@code SoundEngine.play}: Fabric's sound
	 * API already redirects that call, and a second redirect fails to apply). Null = not ours, vanilla goes on.
	 */
	public static CompletableFuture<AudioStream> intercept(SoundBufferLibrary lib, Identifier path, boolean looping) {
		if (inner) return null;
		SoundInstance si = playing;
		Path custom = CustomLibrary.fileFor(path);
		boolean music = si != null && si.getSource() == SoundSource.MUSIC && (si instanceof PlaylistSound || si == McMusic.current())
				&& !McMusic.onTitle(net.minecraft.client.Minecraft.getInstance()); // the title screen's music plays as vanilla has it
		long asked = si instanceof PlaylistSound ps ? ps.startMs : 0;
		// from the top: start where the music really starts (measured per track, see Intros); a seek goes where it was sent
		long start = music && custom == null && asked == 0 && NpConfig.skipSilence ? Intros.startMs(path.toString()) : asked;
		boolean skip = music && start == 0 && NpConfig.skipSilence;
		if (custom == null && (!music || (start == 0 && !skip))) return null;
		Info info = new Info();
		info.offsetMs = start;
		if (si != null) INFO.put(si, info);
		CompletableFuture<AudioStream> base = custom != null ? CompletableFuture.supplyAsync(() -> open(custom), IO) : vanilla(lib, path);
		return base.thenApplyAsync(s -> {
			try {
				SeekStream ss = SeekStream.open(s, start, skip);
				info.offsetMs = ss.skippedMs;
				info.readyNanos = System.nanoTime();
				return ss;
			} catch (IOException e) {
				throw new CompletionException(e);
			}
		}, IO);
	}

	private static CompletableFuture<AudioStream> vanilla(SoundBufferLibrary lib, Identifier path) {
		inner = true;
		try {
			return lib.getStream(path, false);
		} finally {
			inner = false;
		}
	}

	private static AudioStream open(Path file) {
		try {
			return new JOrbisAudioStream(new BufferedInputStream(Files.newInputStream(file), 1 << 16));
		} catch (IOException e) {
			throw new CompletionException(e);
		}
	}
}
