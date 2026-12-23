package io.github.dukkkkkkkk.duktech.music;

import java.util.List;

import me.hackware.api.command.Command;

/**
 * {@code .song}      shows only you what MusicChat can see right now.
 * {@code .song say}  sends it to chat straight away.
 */
public final class SongCommand extends Command {

    private final MusicChatModule module;

    public SongCommand(MusicChatModule module) {
        super("song", "Shows or sends the song you're playing.", "song [say]");
        this.module = module;
    }

    @Override
    public void execute(String[] args) {
        boolean say = args.length > 0 && args[0].equalsIgnoreCase("say");
        module.look(song -> {
            if (song == null) {
                warn("Nothing is playing.");
            } else if (say) {
                module.say(song);
            } else {
                info(module.line(song) + (song.playing() ? "" : " (paused)"));
            }
        }, error -> warn("Couldn't read the current song: " + error));
    }

    @Override
    public List<String> getSuggestions(String[] args) {
        return args.length <= 1 ? List.of("say") : List.of();
    }
}
