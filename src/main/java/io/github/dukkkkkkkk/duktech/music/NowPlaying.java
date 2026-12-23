package io.github.dukkkkkkkk.duktech.music;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Asks Windows what is playing, using the same source as the volume-key media popup, so there is
 * no login or API key. Java can't call that API directly, so each request is one short PowerShell
 * process. It is slow (up to a few seconds): never call it on the game thread.
 *
 * <p>If several apps have something open, one that is playing beats one that is paused, and then
 * Spotify beats the rest.
 */
final class NowPlaying {

    static final boolean SUPPORTED = System.getProperty("os.name", "").toLowerCase().startsWith("windows");

    enum Control {
        PLAY_PAUSE("TryTogglePlayPauseAsync"), NEXT("TrySkipNextAsync"), PREVIOUS("TrySkipPreviousAsync");

        final String method;

        Control(String method) { this.method = method; }
    }

    private static final int TIMEOUT_SECONDS = 15;

    private static final String PROPERTIES =
            "$m=Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]);";

    private NowPlaying() {}

    /** The current track, or null if there isn't one. */
    static Song query() throws IOException, InterruptedException {
        String out = run(querySource());
        if (out.isEmpty()) throw new IOException("PowerShell printed nothing");
        return Song.parse(out);
    }

    static void control(Control control) throws IOException, InterruptedException {
        run(controlSource(control));
    }

    /** The current track's cover as image file bytes, or null if it has none. */
    static byte[] art() throws IOException, InterruptedException {
        // Through a file: image data is too big and fragile to pass through PowerShell's stdout.
        Path file = Files.createTempFile("duktech-art", ".img");
        try {
            run(artSource(file));
            byte[] bytes = Files.readAllBytes(file);
            return bytes.length == 0 ? null : bytes;
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static String run(String script) throws IOException, InterruptedException {
        if (!SUPPORTED) throw new IOException("reading the current song only works on Windows");

        // Base64 (UTF-16LE) is what -EncodedCommand takes, and avoids every quoting problem.
        String encoded = Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        Process p = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive",
                "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded)
                .redirectError(ProcessBuilder.Redirect.DISCARD) // the script reports its own errors on stdout
                .start();
        try {
            p.getOutputStream().close();
            // Read on another thread so a hung PowerShell can't block us past the timeout.
            CompletableFuture<String> out = CompletableFuture.supplyAsync(() -> readAll(p));
            if (!p.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IOException("PowerShell took longer than " + TIMEOUT_SECONDS + "s");
            }
            String text = out.join().replace("\uFEFF", "").trim();
            if (text.startsWith("ERR:")) throw new IOException(text.substring(4).trim());
            return text;
        } finally {
            p.destroyForcibly();
        }
    }

    private static String readAll(Process p) {
        try (InputStream in = p.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "ERR: " + e.getMessage();
        }
    }

    // ── PowerShell ───────────────────────────────────────────

    static String querySource() {
        return script("if(-not $s){'{}';return};" + PROPERTIES
                + "$t=$s.GetTimelineProperties();"
                + "@{title=$m.Title;artist=$m.Artist;playing=([int]$s.GetPlaybackInfo().PlaybackStatus -eq 4);"
                + "position=[int64]$t.Position.TotalMilliseconds;length=[int64]$t.EndTime.TotalMilliseconds;"
                + "spotify=($s.SourceAppUserModelId -match 'Spotify')}|ConvertTo-Json -Compress");
    }

    static String controlSource(Control control) {
        return script("if($s){$null=Await ($s." + control.method + "()) ([bool])}");
    }

    static String artSource(Path file) {
        String target = file.toString().replace("'", "''"); // the only escape a single-quoted PowerShell string has
        return script("if(-not $s){return};" + PROPERTIES
                + "if(-not $m.Thumbnail){return};"
                + "$ras=Await ($m.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage,ContentType=WindowsRuntime]);"
                // PowerShell can't pass this stream to AsStreamForRead normally (it only sees a COM object); reflection can.
                + "$open=([System.IO.WindowsRuntimeStreamExtensions].GetMethods()|Where-Object{$_.Name -eq 'AsStreamForRead' -and $_.GetParameters().Count -eq 1})[0];"
                + "$net=$open.Invoke($null,@([object]$ras));"
                + "$fs=[System.IO.File]::Create('" + target + "');"
                + "$net.CopyTo($fs);$fs.Dispose();$net.Dispose()");
    }

    /** Wraps {@code body}, which sees the media session as {@code $s} (null if there isn't one). */
    private static String script(String body) {
        return "$ProgressPreference='SilentlyContinue';$ErrorActionPreference='Stop';"
                // UTF-8 output, or non-English song names turn into '?'.
                + "[Console]::OutputEncoding=New-Object System.Text.UTF8Encoding $false;"
                + "try{"
                + "Add-Type -AssemblyName System.Runtime.WindowsRuntime;"
                // PowerShell has no 'await' for WinRT calls; this is the usual stand-in.
                + "$asTask=([System.WindowsRuntimeSystemExtensions].GetMethods()|Where-Object{$_.Name -eq 'AsTask' -and "
                + "$_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'})[0];"
                + "function Await($op,$t){$task=$asTask.MakeGenericMethod($t).Invoke($null,@($op));$task.Wait(-1)|Out-Null;$task.Result};"
                + "$TM=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime];"
                + "$mgr=Await ($TM::RequestAsync()) ($TM);"
                + "$s=$null;"
                + "$best=0;"
                + "foreach($c in $mgr.GetSessions()){"
                + "$rank=1+2*[int]([int]$c.GetPlaybackInfo().PlaybackStatus -eq 4)+[int]($c.SourceAppUserModelId -match 'Spotify');"
                + "if($rank -gt $best){$best=$rank;$s=$c}};"
                + body
                + "}catch{'ERR: '+$_.Exception.Message}";
    }
}
