package com.whysky17.nowplaying.music;

import java.io.BufferedInputStream;
import java.io.InputStream;
import java.nio.file.Path;
import com.whysky17.nowplaying.logic.TransferResume;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.whysky17.nowplaying.NowPlaying;
import com.whysky17.nowplaying.logic.OggLength;
import com.whysky17.nowplaying.logic.PlayQueue;
import com.whysky17.nowplaying.logic.Playlists;
import com.whysky17.nowplaying.logic.TrackNames;
import com.whysky17.nowplaying.mixin.MusicManagerAccessor;
import com.whysky17.nowplaying.mixin.SoundEngineAccessor;
import com.whysky17.nowplaying.mixin.SoundManagerAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.client.sounds.MusicManager;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.Music;
import net.minecraft.sounds.SoundSource;

/**
 * Minecraft's own background music: what is playing, for how long, and the controls.
 * <ul>
 * <li><b>Pause</b> pauses that one OpenAL channel (nothing else goes quiet) and keeps it paused: the game's own pause
 * menu resumes every channel when it closes, so it is re-paused every tick.</li>
 * <li><b>Skip</b> stops the track and starts the next one now, through MusicManager.startPlaying, so vanilla's own
 * situational choice still applies (Nether music in the Nether) — or the playlist's next track.</li>
 * <li><b>Playlists</b> take over startPlaying (see the mixin) and shorten the gap between tracks to a breath.</li>
 * </ul>
 */
public final class McMusic {
	private McMusic() {}

	/** Gap between tracks (playlist, repeat, or gapless vanilla music), in ticks. Vanilla waits minutes. */
	private static final int PLAYLIST_GAP_TICKS = 20;

	private static SoundInstance tracked;
	private static String trackedId;
	private static TrackNames.Name trackedName;
	private static long startNanos, pausedTotal, pauseStart;
	private static boolean paused;

	private static final Map<String, Long> DURATIONS = new ConcurrentHashMap<>();
	private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Now Playing music length");
		t.setDaemon(true);
		return t;
	});

	// playlists
	private static Path playlistFile;
	private static Playlists playlists = new Playlists();
	private static final PlayQueue QUEUE = new PlayQueue(new Random());
	private static String forcedNext;      // a track picked by hand, played at the next startPlaying
	private static boolean manualSkip;     // the next pick comes from the skip button
	private static String playlistTrack;   // the playlist track we last started (where the queue continues from)
	private static String lastTrackId;     // the last track that really played (what repeat starts again)
	private static long forcedStart;       // with forcedNext: where in the file to start (a seek), ms

	public static void init(Path file) {
		playlistFile = file;
		playlists = Playlists.load(file);
	}

	public static Playlists playlists() {
		return playlists;
	}

	public static void savePlaylists() {
		try {
			playlists.save(playlistFile);
		} catch (Exception e) {
			NowPlaying.LOG.warn("Could not save playlists: {}", e.toString());
		}
	}

	// ---------------------------------------------------------------- state for the card

	public static SoundInstance current() {
		Minecraft mc = Minecraft.getInstance();
		return mc.getMusicManager() == null ? null : ((MusicManagerAccessor) mc.getMusicManager()).nowplaying$current();
	}

	public static boolean playing() {
		return tracked != null && trackedId != null;
	}

	public static boolean paused() {
		return paused && playing();
	}

	/** The playlist (or favourites) track we last started, where the queue goes on from; null outside one. */
	public static String playlistTrack() {
		return playlistTrack;
	}

	public static String trackId() {
		return trackedId;
	}

	public static TrackNames.Name name() {
		return trackedName;
	}

	public static long elapsedMs() {
		if (!playing()) return 0;
		long now = System.nanoTime();

		// started part way in (a seek, or past a silent intro): count from where the sound really began
		McAudio.Info info = McAudio.info(tracked);
		if (info != null && info.readyNanos == 0) return info.offsetMs;
		long base = info != null ? Math.max(info.readyNanos, startNanos) : startNanos;
		long p = pausedTotal + (paused ? Math.max(0, now - Math.max(base, pauseStart)) : 0);
		long ms = (now - base - p) / 1_000_000L + (info != null ? info.offsetMs : 0);
		long d = durationMs();
		return d > 0 ? Math.min(ms, d) : Math.max(0, ms);
	}

	/** A track's length in ms, or -1 while it is still being read (asking starts the read). */
	public static long lengthOf(String id) {
		Long d = DURATIONS.get(id);
		if (d != null) return d;
		MusicLibrary.Track t = MusicLibrary.get(id);
		if (t != null) measure(id, t.sound());
		return -1;
	}

	/** -1 until the file's length has been read (a background read of its Ogg pages). */
	public static long durationMs() {
		if (trackedId == null) return -1;
		Long d = DURATIONS.get(trackedId);
		return d == null ? -1 : d;
	}

	/** Ticks until vanilla starts the next track, or -1 when it isn't counting (a track plays, or it is far off). */
	public static int ticksToNext() {
		MusicManager mm = Minecraft.getInstance().getMusicManager();
		if (mm == null || playing()) return -1;
		int d = ((MusicManagerAccessor) mm).nowplaying$nextDelay();
		return d <= 0 || d == Integer.MAX_VALUE ? -1 : d;
	}

	public static boolean musicMuted() {
		Minecraft mc = Minecraft.getInstance();
		return mc.options.getSoundSourceVolume(SoundSource.MUSIC) <= 0f || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0f;
	}

	public static Playlists.Playlist activePlaylist() {
		return playlists.activeList();
	}

	/** Position in the active playlist of what plays now, 1-based, or 0. */
	public static int playlistIndex() {
		Playlists.Playlist p = activePlaylist();
		return p == null || trackedId == null ? 0 : p.tracks.indexOf(trackedId) + 1;
	}

	// ---------------------------------------------------------------- every client tick

	private static final TransferResume transfer = new TransferResume();

	public static void beforeTransfer() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.isLocalServer()) return;
		SoundInstance cur = current();
		if (cur == tracked && playing()) {
			long ms = elapsedMs();
			if (durationMs() <= 0 || ms < durationMs())
				transfer.leave(trackedId, ms, paused, System.nanoTime());
		} else if (cur instanceof PlaylistSound selected && cur.getSound() != null) {
			// A second switch can arrive before the first tick of a newly selected song.
			transfer.leave(cur.getSound().getLocation().toString(), selected.startMs, false, System.nanoTime());
		}
	}

	public static void afterTransfer() {
		transfer.join();
	}

	public static boolean transferring() {
		return transfer.pending();
	}

	private static TransferResume.Track resumeIfReady(Minecraft mc, MusicManager mm) {
		var screen = mc.screen;
		boolean cancelled = mc.isLocalServer() || screen instanceof TitleScreen
				|| screen instanceof DisconnectedScreen || screen instanceof JoinMultiplayerScreen;
		// Wait for the destination biome and any lobby sound reset before opening the stream.
		boolean ready = mc.level != null && mc.player != null && !(screen instanceof LevelLoadingScreen);
		var music = ready ? mc.getSituationalMusic() : null;
		var saved = transfer.poll(System.nanoTime(), cancelled, music != null && !musicMuted());
		if (saved == null) return null;
		var track = MusicLibrary.get(saved.id());
		if (track == null) return null;
		// Restore directly. Picking from the queue would advance shuffle and lose manual picks.
		mm.stopPlaying();
		startTrack(mm, music, track.sound(), saved.position());
		return saved;
	}

	public static void tick(Minecraft mc) {
		MusicManager mm = mc.getMusicManager();
		if (mm == null) return;
		var resumed = transfer.pending() ? resumeIfReady(mc, mm) : null;
		if (transfer.pending()) return;
		MusicManagerAccessor acc = (MusicManagerAccessor) mm;
		SoundInstance cur = acc.nowplaying$current();
		if (cur != tracked) {
			tracked = cur;
			trackedId = null;
			trackedName = null;
			paused = false;
			pausedTotal = 0;
			startNanos = System.nanoTime();
		}
		if (cur != null && trackedId == null) {
			Sound s = cur.getSound(); // null until the engine has resolved it
			if (s != null && s.getLocation() != null) {
				trackedId = s.getLocation().toString();
				trackedName = MusicLibrary.name(trackedId);
				lastTrackId = trackedId;
				startNanos = System.nanoTime();
				measure(trackedId, s);
			}
		}
		// the title screen (no world loaded) plays only its own music: no playlist, favourites, repeat, gapless or pause there
		if (onTitle(mc)) {
			if (paused) {
				paused = false;
				if (cur != null) {
					ChannelAccess.ChannelHandle h = channel(cur);
					if (h != null) h.execute(ch -> ch.unpause());
				}
				engine().refreshCategoryVolume(SoundSource.MUSIC);
			}
			if (cur instanceof PlaylistSound) mm.stopPlaying(); // ours, carried over from a world: vanilla's menu music takes over
			return;
		}
		if (resumed != null && resumed.paused()) setPaused(true);
		if (paused && cur != null) holdSilent();
		Playlists.Playlist p = activePlaylist();
		if (cur == null && (forcedNext != null || repeating() || com.whysky17.nowplaying.logic.NpConfig.gapless || playlists.favouritesDrive() || (p != null && !p.playable().isEmpty())) && acc.nowplaying$nextDelay() > PLAYLIST_GAP_TICKS) {
			acc.nowplaying$setNextDelay(PLAYLIST_GAP_TICKS);
		}
	}

	/** No world loaded: the title screen and the menus around it, where vanilla's menu music plays untouched. */
	public static boolean onTitle(Minecraft mc) {
		return mc.level == null;
	}

	/** Repeat is on and there is a track to repeat. */
	public static boolean repeating() {
		return com.whysky17.nowplaying.logic.NpConfig.mcRepeat && lastTrackId != null;
	}

	public static void setRepeat(boolean on) {
		com.whysky17.nowplaying.logic.NpConfig.mcRepeat = on;
		com.whysky17.nowplaying.logic.NpConfig.save();
	}

	private static ChannelAccess.ChannelHandle channel(SoundInstance s) {
		Minecraft mc = Minecraft.getInstance();
		var engine = ((SoundManagerAccessor) mc.getSoundManager()).nowplaying$engine();
		return ((SoundEngineAccessor) engine).nowplaying$channels().get(s);
	}

	private static void measure(String id, Sound s) {
		if (DURATIONS.containsKey(id)) return;
		DURATIONS.put(id, -1L);
		var rm = Minecraft.getInstance().getResourceManager();
		Path own = CustomLibrary.fileFor(s.getPath());
		IO.execute(() -> {
			try {
				if (own != null) {
					try (InputStream in = new BufferedInputStream(java.nio.file.Files.newInputStream(own), 1 << 16)) {
						DURATIONS.put(id, OggLength.millis(in));
					}
					return;
				}
				Resource r = rm.getResource(s.getPath()).orElse(null);
				if (r == null) return;
				try (InputStream in = new BufferedInputStream(r.open(), 1 << 16)) {
					DURATIONS.put(id, OggLength.millis(in));
				}
			} catch (Exception e) {
				NowPlaying.LOG.debug("No length for {}: {}", id, e.toString());
			}
		});
	}

	// ---------------------------------------------------------------- controls

	public static void togglePause() {
		setPaused(!paused);
	}

	public static void setPaused(boolean pause) {
		SoundInstance cur = current();
		if (cur == null || pause == paused) return;
		ChannelAccess.ChannelHandle h = channel(cur);
		if (h == null) return;
		paused = pause;
		if (pause) {
			pauseStart = System.nanoTime();
			holdSilent();
		} else {
			McAudio.Info info = McAudio.info(cur);
			long ready = info == null ? startNanos : info.readyNanos;
			if (ready != 0) pausedTotal += Math.max(0, System.nanoTime() - Math.max(ready, pauseStart));
			h.execute(ch -> ch.unpause());
			// the gain was 0 while paused: the engine puts the real music volume back on every music channel
			engine().refreshCategoryVolume(SoundSource.MUSIC);
		}
	}

	private static int unpausedBehindUs;

	/** Keep gain at zero in case closing a screen resumes every channel between ticks. */
	private static void holdSilent() {
		for (var e : ((SoundEngineAccessor) engine()).nowplaying$channels().entrySet()) {
			if (e.getKey().getSource() != SoundSource.MUSIC) continue;
			e.getValue().execute(ch -> {
				ch.setVolume(0f);
				if (ch.playing()) {
					ch.pause();
					if (unpausedBehindUs++ < 5) NowPlaying.LOG.info("Now Playing: paused music was playing again, paused it (silent)");
				}
			});
		}
	}

	private static net.minecraft.client.sounds.SoundEngine engine() {
		return ((SoundManagerAccessor) Minecraft.getInstance().getSoundManager()).nowplaying$engine();
	}

	/** Next track now: the playlist's next, or vanilla's own pick for where you are (never the same file twice running). */
	public static void skip() {
		manualSkip = true;
		restart();
	}

	/** Back one track: in a playlist, or in favourites-only mode. */
	public static void previous() {
		Playlists.Playlist p = activePlaylist();
		if (p != null && !p.playable().isEmpty()) forcedNext = QUEUE.prev(p.playable(), p.anchor(playlistTrack), p.mode());
		else if (playlists.favouritesDrive()) forcedNext = QUEUE.prev(playlists.favourites, playlistTrack, PlayQueue.Mode.SHUFFLE);
		else return;
		restart();
	}

	/** Jumps to {@code ms} in the playing track: it starts again from there (OpenAL streams can't seek). */
	public static void seekTo(long ms) {
		if (!playing() || trackedId == null) return;
		long d = durationMs();
		if (d > 0) ms = Math.min(ms, d - 1500);
		forcedNext = trackedId;
		forcedStart = Math.max(0, ms);
		restart();
	}

	/** Plays this file now (the library's ▶ and a click on a playlist row). */
	public static void playNow(String id) {
		forcedNext = id;
		restart();
	}

	public static void startPlaylist(Playlists.Playlist p, String firstTrack) {
		playlists.active = p.name;
		QUEUE.reset();
		playlistTrack = null;
		savePlaylists();
		List<String> on = p.playable();
		if (on.isEmpty() && firstTrack == null) return;
		forcedNext = firstTrack != null ? firstTrack : p.mode() == PlayQueue.Mode.SHUFFLE ? QUEUE.next(on, null, p.mode(), true) : on.get(0);
		restart();
	}

	/** Classic (the game picks) or favourites only. Either stops a playing playlist, so the mode is what plays. */
	public static void setMode(Playlists.MusicMode mode) {
		boolean was = playlists.favouritesDrive();
		playlists.musicMode = mode.name();
		playlists.active = null;
		playlistTrack = null;
		QUEUE.reset();
		savePlaylists();
		// into favourites from something else: start one now rather than after the current track
		if (!was && playlists.favouritesDrive() && !playlists.isFavourite(trackId())) skip();
	}

	public static boolean isFavourite(String track) {
		return playlists.isFavourite(track);
	}

	public static void toggleFavourite(String track) {
		playlists.toggleFavourite(track);
		savePlaylists();
	}

	public static void stopPlaylist() {
		playlists.active = null;
		playlistTrack = null;
		QUEUE.reset();
		savePlaylists();
	}

	private static void restart() {
		transfer.cancel();
		Minecraft mc = Minecraft.getInstance();
		MusicManager mm = mc.getMusicManager();
		if (mm == null || mc.getSituationalMusic() == null) return;
		String before = trackedId;
		boolean vanillaPick = forcedNext == null && activePlaylist() == null && !playlists.favouritesDrive();
		for (int attempt = 0; attempt < 4; attempt++) {
			mm.stopPlaying();
			mm.startPlaying(mc.getSituationalMusic());
			if (!vanillaPick || before == null) break;
			SoundInstance now = current();
			Sound s = now == null ? null : now.getSound();
			if (s == null || !before.equals(s.getLocation().toString())) break; // vanilla drew the same file again: draw again
		}
		manualSkip = false;
		paused = false;
	}

	/**
	 * Called at HEAD of MusicManager.startPlaying. Returns true when it started a track itself (vanilla's start is then
	 * cancelled); false lets vanilla pick at random.
	 */
	public static boolean startInstead(MusicManager mm, Music music) {
		if (onTitle(Minecraft.getInstance())) return false; // the title screen picks its own music
		Playlists.Playlist p = activePlaylist();
		String id = forcedNext;
		long start = id != null ? forcedStart : 0;
		forcedNext = null;
		forcedStart = 0;
		boolean fromPlaylist = false;
		// repeat: the track that just ended again, unless the skip button or a hand pick asked for another
		if (id == null && !manualSkip && repeating() && MusicLibrary.get(lastTrackId) != null) id = lastTrackId;
		if (id == null && p != null && !p.playable().isEmpty()) {
			id = QUEUE.next(p.playable(), p.anchor(playlistTrack), p.mode(), manualSkip);
			fromPlaylist = true;
		}
		boolean fromFavourites = false;
		if (id == null && playlists.favouritesDrive()) {
			id = QUEUE.next(playlists.favourites, playlistTrack, PlayQueue.Mode.SHUFFLE, manualSkip);
			fromFavourites = true;
		}
		manualSkip = false;
		if (id == null || music == null) return false;
		MusicLibrary.Track t = MusicLibrary.get(id);
		// a track that no longer exists (a resource pack was removed): try the rest of the playlist once round
		List<String> list = fromFavourites ? playlists.favourites : p == null ? List.of() : p.playable();
		for (int guard = 0; t == null && (fromPlaylist || fromFavourites) && guard < list.size(); guard++) {
			id = QUEUE.next(list, id, PlayQueue.Mode.LOOP, true);
			t = MusicLibrary.get(id);
		}
		if (t == null) return false;
		if (p != null && p.tracks.contains(id) || fromFavourites) playlistTrack = id;
		startTrack(mm, music, t.sound(), start);
		return true;
	}

	private static void startTrack(MusicManager mm, Music music, Sound sound, long start) {
		PlaylistSound inst = new PlaylistSound(music.sound().value().location(), sound, start);
		MusicManagerAccessor acc = (MusicManagerAccessor) mm;
		acc.nowplaying$setCurrent(inst);
		Minecraft.getInstance().getSoundManager().play(inst);
		acc.nowplaying$setNextDelay(Integer.MAX_VALUE);
	}
}
