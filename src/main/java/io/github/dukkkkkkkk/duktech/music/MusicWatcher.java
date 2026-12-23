package io.github.dukkkkkkkk.duktech.music;

import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;

/**
 * Keeps the ClickGUI's music card up to date. It only works while the card is being drawn: the card
 * calls {@link #update()} every frame, and that starts a lookup in the background when one is due.
 */
public final class MusicWatcher {

    private static final long REFRESH_NANOS = 2_000_000_000L;

    /**
     * What the last lookup found. Swapped as one object so the game thread never sees half an update.
     * {@code at} is when it was looked up, {@code positionAt} when the song was at its reported position.
     */
    private record Result(Song song, String problem, long at, long positionAt) {}

    private final Logger log;

    private volatile Result result;
    private volatile byte[] art;
    private volatile Song artSong;
    /** Every request goes on the end of this, so they never overlap. */
    private CompletableFuture<Void> queue = CompletableFuture.completedFuture(null);

    public MusicWatcher(Logger log) {
        this.log = log;
    }

    /** Call every frame, on the game thread. */
    public void update() {
        if (!NowPlaying.SUPPORTED || !queue.isDone()) return;
        Result r = result;
        if (r == null || System.nanoTime() - r.at > REFRESH_NANOS) {
            queue = CompletableFuture.runAsync(this::refresh);
        }
    }

    public void playPause() { send(NowPlaying.Control.PLAY_PAUSE); }
    public void next()      { send(NowPlaying.Control.NEXT); }
    public void previous()  { send(NowPlaying.Control.PREVIOUS); }

    private void send(NowPlaying.Control control) {
        if (!NowPlaying.SUPPORTED) return;
        queue = queue.thenRunAsync(() -> {
            try {
                NowPlaying.control(control);
            } catch (Throwable e) {
                log.warn("Music: couldn't send {}", control, e);
            }
            refresh();
        });
    }

    private void refresh() {
        try {
            Song song = NowPlaying.query();
            long now = System.nanoTime();
            Result old = result;
            // Windows repeats an old position until the app sends a new one; keep counting from when it was new.
            result = new Result(song, null, now, old != null && song != null && song.equals(old.song) ? old.positionAt : now);
            if (song == null) {
                art = null;
                artSong = null;
            } else if (!song.sameTrack(artSong)) {
                art = null;
                artSong = song; // set first: a cover that fails to load isn't retried every refresh
                art = NowPlaying.art();
            }
        } catch (Throwable e) { // errors too, or the card would say "Looking..." forever
            Result old = result;
            if (old == null || old.problem == null) log.warn("Music: couldn't read the current song", e);
            result = new Result(null, "Error: " + (e.getMessage() == null ? e.toString() : e.getMessage()), System.nanoTime(), 0);
        }
    }

    /** The current track, or null. */
    public Song song() {
        Result r = result;
        return r == null ? null : r.song;
    }

    /** Why there is no song to show. */
    public String status() {
        if (!NowPlaying.SUPPORTED) return "Only works on Windows";
        Result r = result;
        if (r == null) return "Looking...";
        if (r.problem != null) return r.problem;
        return "Nothing is playing";
    }

    /** How far into the song it is right now, filling in the time since the last lookup. */
    public long positionMs() {
        Result r = result;
        if (r == null || r.song == null) return 0;
        long since = r.song.playing() ? (System.nanoTime() - r.positionAt) / 1_000_000L : 0;
        return Math.min(r.song.positionMs() + since, r.song.lengthMs());
    }

    /** The cover as image file bytes, or null. The same array is returned until the cover changes. */
    public byte[] art() { return art; }
}
