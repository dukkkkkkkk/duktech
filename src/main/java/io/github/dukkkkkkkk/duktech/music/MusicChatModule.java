package io.github.dukkkkkkkk.duktech.music;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import me.hackware.api.event.SubscribeEvent;
import me.hackware.api.event.impl.TickStartEvent;
import me.hackware.api.module.Category;
import me.hackware.api.module.Module;
import me.hackware.api.setting.impl.BooleanSetting;
import me.hackware.api.setting.impl.NumberSetting;
import me.hackware.api.setting.impl.StringSetting;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

/** Tells chat what song you're listening to every few minutes. */
public final class MusicChatModule extends Module {

    private final NumberSetting<Integer> interval = addSettings(
            new NumberSetting<>("Interval", "Minutes between messages.", 5).min(1).max(60).step(1));
    private final StringSetting prefix = addSettings(
            new StringSetting("Prefix").description("What to say before the song name.").defaultValue("Listening to"));
    private final BooleanSetting showArtist = addSettings(
            new BooleanSetting("Artist", "Add \"by <artist>\" after the song name.", true));
    private final BooleanSetting skipRepeats = addSettings(
            new BooleanSetting("Skip Repeats", "Stay quiet if the song is the same as last time.", false));
    private final BooleanSetting spotifyOnly = addSettings(
            new BooleanSetting("Spotify Only", "Only post music from the Spotify app. Off = other apps too. Careful: that includes browser video titles.", true));

    /** Wait at least this long after joining, so the message isn't sent while still loading in. */
    private static final long JOIN_DELAY_NANOS = 15_000_000_000L;

    private final Logger log;
    private long nextAt;
    private boolean looking;
    private String lastSong = "";

    public MusicChatModule(Category category, Logger log) {
        super("MusicChat", "Says what song you're playing in chat every so often.", category);
        this.log = log;
    }

    @Override
    protected void onEnable() {
        nextAt = System.nanoTime() + intervalNanos();
        lastSong = "";
        if (!NowPlaying.SUPPORTED) {
            log.warn("MusicChat: reading the current song only works on Windows, so nothing will be sent.");
        }
    }

    @SubscribeEvent
    public void onTick(TickStartEvent event) {
        long now = System.nanoTime();
        if (Minecraft.getInstance().player == null) {
            // Not in a world: hold off until a bit after joining, but never bring a message forward.
            if (nextAt - now < JOIN_DELAY_NANOS) nextAt = now + JOIN_DELAY_NANOS;
            return;
        }
        if (looking || nextAt - now > 0 || !NowPlaying.SUPPORTED) return;

        nextAt = now + intervalNanos();
        look(song -> {
            if (!isEnabled() || song == null || !song.playing() || !allowed(song)) return;
            String key = song.title() + "\n" + song.artist();
            if (skipRepeats.get() && key.equals(lastSong)) return;
            lastSong = key;
            say(song);
        }, error -> log.warn("MusicChat: couldn't read the current song: {}", error));
    }

    /** Looks up the song in the background, then answers on the game thread. */
    void look(Consumer<Song> found, Consumer<String> failed) {
        looking = true;
        CompletableFuture.runAsync(() -> {
            Runnable answer;
            try {
                Song song = NowPlaying.query();
                answer = () -> found.accept(song);
            } catch (Throwable e) { // errors too, or "looking" would never be cleared
                String message = e.getMessage() == null ? e.toString() : e.getMessage();
                answer = () -> failed.accept(message);
            }
            Runnable result = answer;
            Minecraft.getInstance().execute(() -> {
                looking = false;
                result.run();
            });
        });
    }

    public void say(Song song) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return; // left the server while we were looking
        mc.player.connection.sendChat(line(song));
    }

    // ── for the ClickGUI tab ─────────────────────────────────

    /** Whether this song may be posted on its own. Asking for it with a click or a command is always fine. */
    public boolean allowed(Song song) { return song.spotify() || !spotifyOnly.get(); }

    public void allowOtherApps() {
        spotifyOnly.setValue(false);
        saveContainerSettings();
    }

    public int intervalMinutes() { return interval.get(); }

    public void changeInterval(int minutes) {
        int old = interval.get();
        interval.setValue(Math.max(interval.getMin(), Math.min(interval.getMax(), old + minutes)));
        saveContainerSettings();
        nextAt += (interval.get() - old) * 60_000_000_000L; // applies to the wait already running too
    }

    /** Seconds until the next message is due. */
    public long secondsLeft() {
        return Math.max(0, (nextAt - System.nanoTime()) / 1_000_000_000L);
    }

    private long intervalNanos() { return interval.get() * 60_000_000_000L; }

    String line(Song song) {
        return song.chatLine(prefix.get(), showArtist.get());
    }
}
