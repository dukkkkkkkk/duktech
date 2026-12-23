package io.github.dukkkkkkkk.duktech.music;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** The track a media app reports, and how it turns into a chat line. {@code spotify} is whether that app is Spotify. */
public record Song(String title, String artist, boolean playing, long positionMs, long lengthMs, boolean spotify) {

    /** Vanilla's chat limit; servers kick for anything longer. */
    static final int MAX_CHAT = 256;

    /** Reads the JSON line printed by {@link NowPlaying}'s script. Null if nothing is open. */
    static Song parse(String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        String title = clean(string(o, "title"));
        if (title.isEmpty()) return null;
        return new Song(title, clean(string(o, "artist")), flag(o, "playing"),
                number(o, "position"), number(o, "length"), flag(o, "spotify"));
    }

    /** Whether this is the same track, wherever it is up to. */
    public boolean sameTrack(Song other) {
        return other != null && title.equals(other.title) && artist.equals(other.artist);
    }

    /** e.g. "Listening to Song by Artist", or without the "by" part if there is no artist. */
    String chatLine(String prefix, boolean withArtist) {
        String line = clean(prefix + " " + title + (withArtist && !artist.isEmpty() ? " by " + artist : ""));
        if (line.length() <= MAX_CHAT) return line;
        int end = MAX_CHAT - 3;
        if (Character.isHighSurrogate(line.charAt(end - 1))) end--; // don't cut an emoji in half
        return line.substring(0, end) + "...";
    }

    /** Drops characters servers kick for (section sign, control characters) and tidies spaces. */
    static String clean(String s) {
        return s.replaceAll("[\\u00A7\\p{Cntrl}]", " ").replaceAll("\\s+", " ").trim();
    }

    private static String string(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    private static boolean flag(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && !e.isJsonNull() && e.getAsBoolean();
    }

    private static long number(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? 0 : e.getAsLong();
    }
}
