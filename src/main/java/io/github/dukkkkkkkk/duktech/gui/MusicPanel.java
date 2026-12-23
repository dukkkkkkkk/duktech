package io.github.dukkkkkkkk.duktech.gui;

import java.io.IOException;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.dukkkkkkkk.duktech.music.MusicChatModule;
import io.github.dukkkkkkkk.duktech.music.MusicWatcher;
import io.github.dukkkkkkkk.duktech.music.Song;

/** The song that's playing, with controls, and the MusicChat switches. */
final class MusicPanel {

    private static final int ART = 44;

    private final MusicChatModule chat;
    private final MusicWatcher watcher;
    private final ImageTexture cover = new ImageTexture("album_art");
    private byte[] coverBytes;

    MusicPanel(MusicChatModule chat, MusicWatcher watcher) {
        this.chat = chat;
        this.watcher = watcher;
    }

    void render(Ui ui, int x, int y, int w, int h) {
        watcher.update();
        updateCover();
        Song song = watcher.song();

        ui.panel(x, y, w, h, "Music");
        int left = x + 8;
        int inner = w - 16;

        // Song
        int top = y + 25;
        ui.round(left, top, ART, ART, Ui.alpha(ui.text(), 0x14));
        if (cover.isLoaded()) cover.draw(ui.g, left, top, ART, ART);
        else ui.centered("\u266A", left + ART / 2, top + ART / 2 - 4, ui.dim());

        int textX = left + ART + 7;
        int textW = inner - ART - 7;
        if (song == null) {
            int line = top + 4;
            for (var part : ui.font.split(net.minecraft.network.chat.Component.literal(watcher.status()), textW)) {
                if (line > top + ART - 8) break;
                ui.g.drawString(ui.font, part, textX, line, ui.dim(), false);
                line += 10;
            }
        } else {
            ui.text(ui.fit(song.title(), textW), textX, top + 4, ui.text());
            ui.text(ui.fit(song.artist(), textW), textX, top + 16, ui.dim());
            if (!song.playing()) ui.text("Paused", textX, top + 30, ui.dim());
        }

        // Progress
        int bar = top + ART + 7;
        ui.g.fill(left, bar, left + inner, bar + 2, Ui.alpha(ui.text(), 0x28));
        if (song != null && song.lengthMs() > 0) {
            long pos = watcher.positionMs();
            ui.g.fill(left, bar, left + (int) (inner * pos / song.lengthMs()), bar + 2, ui.accent());
            String length = time(song.lengthMs());
            ui.text(time(pos), left, bar + 6, ui.dim());
            ui.text(length, left + inner - ui.font.width(length), bar + 6, ui.dim());
        }

        // Controls
        int cy = bar + 14;
        int cx = x + w / 2;
        control(ui, cx - 24, cy, -1, watcher::previous);
        control(ui, cx, cy, song != null && song.playing() ? 2 : 0, watcher::playPause);
        control(ui, cx + 24, cy, 1, watcher::next);

        // MusicChat
        int row = cy + 17;
        ui.g.fill(left, row, left + inner, row + 1, Ui.alpha(ui.text(), 0x20));
        row += 7;
        boolean on = chat.isEnabled();
        ui.text("Say it in chat", left, row + 3, ui.text());
        ui.button(left + inner - 28, row, 28, 13, on ? "On" : "Off", on, chat::toggle);

        row += 18;
        int minutes = chat.intervalMinutes();
        ui.text(minutes == 1 ? "Every minute" : "Every " + minutes + " min", left, row + 3, ui.text());
        ui.button(left + inner - 28, row, 13, 13, "-", false, () -> chat.changeInterval(-1));
        ui.button(left + inner - 13, row, 13, 13, "+", false, () -> chat.changeInterval(1));

        row += 18;
        String button = song == null ? "Nothing to say" : "Say it now";
        ui.button(left, row, inner, 14, button, false, () -> {
            if (song != null) chat.say(song);
        });
        if (on && song != null && !chat.allowed(song)) {
            ui.button(left, row + 17, inner, 13, "Allow non-Spotify in chat", false, chat::allowOtherApps);
        } else if (on) ui.centered("Next message in " + time(chat.secondsLeft() * 1000), cx, row + 19, ui.dim());
    }

    void close() {
        cover.clear();
        coverBytes = null;
    }

    private void updateCover() {
        byte[] bytes = watcher.art();
        if (bytes == coverBytes) return;
        coverBytes = bytes;
        cover.clear();
        if (bytes == null) return;
        try {
            cover.set(NativeImage.read(bytes));
        } catch (IOException e) {
            // not an image format Minecraft reads: keep the placeholder
        }
    }

    /** -1 = previous, 0 = play, 1 = next, 2 = pause. */
    private static void control(Ui ui, int cx, int cy, int kind, Runnable action) {
        int size = 16;
        boolean hover = ui.over(cx - size / 2, cy - size / 2, size, size);
        if (hover) ui.round(cx - size / 2, cy - size / 2, size, size, Ui.alpha(ui.text(), 0x28));
        int c = hover ? ui.accent() : ui.text();
        if (kind == 2) {
            ui.g.fill(cx - 3, cy - 4, cx - 1, cy + 4, c);
            ui.g.fill(cx + 1, cy - 4, cx + 3, cy + 4, c);
        } else {
            int dir = kind == -1 ? -1 : 1;
            for (int i = 0; i < 4; i++) { // a triangle, one pixel column pair at a time
                int from = cx + dir * (i * 2 - 4);
                ui.g.fill(Math.min(from, from + dir * 2), cy - 4 + i, Math.max(from, from + dir * 2), cy + 4 - i, c);
            }
            if (kind != 0) ui.g.fill(Math.min(cx + dir * 4, cx + dir * 5), cy - 4, Math.max(cx + dir * 4, cx + dir * 5), cy + 4, c);
        }
        ui.clickable(cx - size / 2, cy - size / 2, size, size, action);
    }

    private static String time(long ms) {
        long s = ms / 1000;
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }
}
