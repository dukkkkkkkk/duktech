package io.github.dukkkkkkkk.duktech.music;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Asks Windows what is playing, using the same source as the volume-key media popup, so there is
 * no login or API key. Java can't call that API directly, so each lookup is one short PowerShell
 * process. It is slow (up to a few seconds): never call it on the game thread.
 */
final class NowPlaying {

    static final boolean SUPPORTED = System.getProperty("os.name", "").toLowerCase().startsWith("windows");

    private static final int TIMEOUT_SECONDS = 15;

    private NowPlaying() {}

    /**
     * @param spotifyOnly only look at Spotify; otherwise Spotify first, then whatever media app is active
     * @return the current track, or null if there isn't one
     * @throws IOException if Windows couldn't be asked
     */
    static Song query(boolean spotifyOnly) throws IOException, InterruptedException {
        if (!SUPPORTED) throw new IOException("reading the current song only works on Windows");

        // Base64 (UTF-16LE) is what -EncodedCommand takes, and avoids every quoting problem.
        String encoded = Base64.getEncoder().encodeToString(script(spotifyOnly).getBytes(StandardCharsets.UTF_16LE));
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
            if (text.isEmpty()) throw new IOException("PowerShell printed nothing (exit code " + p.exitValue() + ")");
            return Song.parse(text);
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

    private static String script(boolean spotifyOnly) {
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
                + "foreach($c in $mgr.GetSessions()){if($c.SourceAppUserModelId -match 'Spotify'){$s=$c;break}};"
                + (spotifyOnly ? "" : "if(-not $s){$s=$mgr.GetCurrentSession()};")
                + "if(-not $s){'{}';return};"
                + "$m=Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]);"
                + "@{title=$m.Title;artist=$m.Artist;playing=([int]$s.GetPlaybackInfo().PlaybackStatus -eq 4)}|ConvertTo-Json -Compress"
                + "}catch{'ERR: '+$_.Exception.Message}";
    }
}
