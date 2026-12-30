package com.whysky17.nowplaying.music;

import com.whysky17.nowplaying.logic.CustomSongs;
import com.whysky17.nowplaying.logic.OggLength;
import java.io.*;
import java.nio.file.*;

public final class CustomImport {
    private CustomImport() {}
    public enum State { WORKING, FAILED, DONE }
    public static final class Job {
        public volatile State state = State.WORKING;
        public long durationMs;
        public String title, error;
        private boolean cancelled;
        public synchronized void cancel() {
            cancelled = true;
            error = "Cancelled";
            state = State.FAILED;
        }
    }

    public static Job fromFile(Path file, String id) {
        Job job = new Job();
        Thread.ofVirtual().start(() -> {
            Path temp = null;
            try {
                Files.createDirectories(CustomLibrary.dir());
                temp = Files.createTempFile(CustomLibrary.dir(), "import-", ".tmp");
                Files.copy(file, temp, StandardCopyOption.REPLACE_EXISTING);
                try (var in = new BufferedInputStream(Files.newInputStream(temp))) {
                    job.durationMs = OggLength.millis(in);
                }
                if (job.durationMs <= 0) throw new IOException("Choose an Ogg Vorbis file");
                job.title = CustomSongs.titleFromFile(file.getFileName().toString());
                synchronized (job) {
                    if (job.cancelled) return;
                    Files.move(temp, CustomLibrary.audio(id), StandardCopyOption.REPLACE_EXISTING);
                    job.state = State.DONE;
                }
            } catch (IOException | RuntimeException e) {
                job.error = "Import failed: " + e.getMessage();
                job.state = State.FAILED;
            } finally {
                if (temp != null) try { Files.deleteIfExists(temp); } catch (IOException ignored) {}
            }
        });
        return job;
    }
}
