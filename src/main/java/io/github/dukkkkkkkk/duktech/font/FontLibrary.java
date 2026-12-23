package io.github.dukkkkkkkk.duktech.font;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import me.hackware.api.command.CommandHandler;
import me.hackware.api.module.Module;
import me.hackware.api.module.ModuleManager;
import me.hackware.api.plugin.PluginContext;
import me.hackware.api.setting.Setting;
import me.hackware.api.setting.SettingGroup;
import me.hackware.api.setting.impl.FontFamilySetting;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;

/**
 * Downloads Google Fonts into {@code config/duktech/fonts}, hands every font in that folder to
 * Hackware, and sets Hackware's own font settings.
 *
 * <p>Hackware only accepts fonts while a plugin is loading. So using a font that was downloaded since
 * then means remembering it, reloading this plugin, and picking it once we're back.
 */
public final class FontLibrary {

    /** One of Hackware's font settings, e.g. the Fonts module's. */
    public record Target(Module module, FontFamilySetting setting) {
        public String label() { return module.getName() + ": " + setting.getDisplayName(); }
    }

    private static final String CSS = "https://fonts.googleapis.com/css2?family=";
    private static final Pattern FONT_URL = Pattern.compile("url\\((https://fonts\\.gstatic\\.com/[^)\\s]+)\\)");
    /** The biggest real families (Chinese, Japanese, Korean) are 10-20 MB. */
    private static final int MAX_BYTES = 40 << 20;

    private static final String PENDING = "use-after-reload";
    private static final String SKIPPED = "skipped-settings";

    private final Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("config/duktech/fonts");
    private final Path stateFile = dir.resolveSibling("fonts.properties");
    private final Properties state = new Properties();
    private final Logger log;

    /** File name (without extension) → file, for everything in the folder. */
    private final Map<String, Path> files = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    /** File name → the family name Hackware knows it by. */
    private final Map<String, String> registered = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final Set<String> downloading = ConcurrentHashMap.newKeySet();
    private HttpClient http;

    public FontLibrary(Logger log) {
        this.log = log;
    }

    /** Only call from the plugin's onEnable: the context stops working after that. */
    public void registerAll(PluginContext ctx) {
        loadState();
        findFiles();
        for (Map.Entry<String, Path> e : files.entrySet()) {
            try {
                Font font = Font.createFont(Font.TRUETYPE_FONT, e.getValue().toFile());
                String family = ctx.registerFont(font);
                if (family != null) registered.put(e.getKey(), family);
                else log.warn("Hackware didn't accept the font {}", e.getValue().getFileName());
            } catch (IOException | FontFormatException ex) {
                log.warn("Couldn't load the font {}: {}", e.getValue().getFileName(), ex.getMessage());
            }
        }
    }

    /** The font to switch to now that we've been reloaded, or null. Forgets it. */
    public String takePending() {
        String name = (String) state.remove(PENDING);
        if (name != null) saveState();
        return name;
    }

    // ── what's available ─────────────────────────────────────

    public boolean isDownloading(String name) { return downloading.contains(name); }

    /** Whether it can be used without downloading: it's in our folder or installed on this PC. */
    public boolean isAvailable(String name) { return files.containsKey(fileName(name)) || familyOf(name) != null; }

    /** Everything that can be used without downloading, in alphabetical order. */
    public List<String> availableNames() {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        names.addAll(files.keySet());
        names.addAll(FontFamilySetting.families());
        return List.copyOf(names);
    }

    /** The name Hackware knows this font by, or null if it doesn't have it (yet). */
    private String familyOf(String name) {
        String family = registered.get(fileName(name));
        if (family != null) return family;
        return FontFamilySetting.families().contains(name) ? name : null;
    }

    /** A font to draw previews with, or null if it isn't available. Can be slow: not on the game thread. */
    Font previewFont(String name) throws IOException, FontFormatException {
        Path file;
        synchronized (files) {
            file = files.get(fileName(name));
        }
        if (file != null) return Font.createFont(Font.TRUETYPE_FONT, file.toFile());
        Font font = new Font(name, Font.PLAIN, 1);
        // Java silently hands back its default font for a name it doesn't know.
        return font.getFamily(Locale.ROOT).equalsIgnoreCase(name) ? font : null;
    }

    // ── Hackware's font settings ─────────────────────────────

    /** Every font setting in Hackware's modules. */
    public List<Target> targets() {
        List<Target> out = new ArrayList<>();
        for (Module m : ModuleManager.get().getModules()) {
            collect(m, m.getSettings(), out);
        }
        return out;
    }

    private static void collect(Module module, List<Setting<?>> settings, List<Target> out) {
        for (Setting<?> s : settings) {
            if (s instanceof FontFamilySetting font) {
                // getSettings() may list a group's children next to the group as well.
                if (out.stream().noneMatch(t -> t.setting == font)) out.add(new Target(module, font));
            } else if (s instanceof SettingGroup group) {
                collect(module, group.getChildren(), out);
            }
        }
    }

    /** Whether picking a font changes this setting. */
    public boolean isOn(Target t) { return !skipped().contains(t.label()); }

    public void toggle(Target t) {
        Set<String> skipped = skipped();
        if (!skipped.remove(t.label())) skipped.add(t.label());
        state.setProperty(SKIPPED, String.join("\n", skipped));
        saveState();
    }

    private Set<String> skipped() {
        return new HashSet<>(Arrays.asList(state.getProperty(SKIPPED, "").split("\n")));
    }

    /** Switches Hackware to this font. Returns what happened, to show the player. */
    public String use(String name) {
        if (familyOf(name) == null) {
            state.setProperty(PENDING, name);
            saveState();
            // Not now: this unloads us, so let the click that got here finish first.
            Minecraft.getInstance().execute(() -> {
                CommandHandler commands = CommandHandler.get();
                commands.dispatch(commands.getPrefix() + "reload duktech");
            });
            return "Loading " + name + "...";
        }
        return apply(name);
    }

    /** Like {@link #use}, but never reloads, so a font Hackware won't take can't make us reload forever. */
    public String apply(String name) {
        String family = familyOf(name);
        if (family == null) return "Hackware couldn't load " + name;
        List<Target> on = targets().stream().filter(this::isOn).toList();
        if (on.isEmpty()) return "No Hackware font setting to change";
        for (Target t : on) {
            t.setting.setValue(family);
            t.module.saveContainerSettings();
            // A module that only does fonts has to be on to do anything. Leave any other module alone.
            if (t.module.getName().toLowerCase(Locale.ROOT).contains("font") && !t.module.isEnabled()) {
                t.module.setEnabled(true);
            }
        }
        return "Now using " + name;
    }

    /** Puts the font settings back to Hackware's defaults. */
    public String reset() {
        for (Target t : targets()) {
            if (!isOn(t)) continue;
            t.setting.resetToDefault();
            t.module.saveContainerSettings();
        }
        return "Back to the default font";
    }

    // ── downloading ──────────────────────────────────────────

    /** Finishes on the game thread. Fails with a readable message. */
    public CompletableFuture<Void> download(FontCatalog.Family family) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        if (!downloading.add(family.name())) return done; // already on its way; the first caller hears about it
        CompletableFuture.supplyAsync(() -> fetch(family)).whenComplete((file, error) ->
                Minecraft.getInstance().execute(() -> {
                    downloading.remove(family.name());
                    if (error == null) {
                        synchronized (files) {
                            files.put(fileName(family.name()), file);
                        }
                        done.complete(null);
                    } else {
                        Throwable cause = error.getCause() == null ? error : error.getCause();
                        log.warn("Couldn't download the font {}", family.name(), cause);
                        done.completeExceptionally(cause);
                    }
                }));
        return done;
    }

    private Path fetch(FontCatalog.Family family) {
        try {
            Matcher m = FONT_URL.matcher(new String(get(cssUrl(family)), StandardCharsets.UTF_8));
            if (!m.find()) throw new IOException("Google has no file for it");
            byte[] bytes = get(m.group(1));
            // Don't keep anything that isn't a working font. From memory, because Java holds a font's
            // file open and Windows won't rename an open file.
            Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(bytes));
            Files.createDirectories(dir);
            Path file = dir.resolve(fileName(family.name()) + ".ttf");
            Path part = file.resolveSibling(file.getFileName() + ".part");
            Files.write(part, bytes);
            Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (FontFormatException e) {
            throw new UncheckedIOException(new IOException("the file isn't a font", e));
        } catch (InterruptedException e) {
            throw new UncheckedIOException(new IOException("interrupted", e));
        }
    }

    static String cssUrl(FontCatalog.Family family) {
        String url = CSS + URLEncoder.encode(family.name(), StandardCharsets.UTF_8);
        String v = family.variant();
        if (v.endsWith("i")) return url + ":ital,wght@1," + v.substring(0, v.length() - 1);
        return v.equals("400") ? url : url + ":wght@" + v;
    }

    private byte[] get(String url) throws IOException, InterruptedException {
        // Google sends plain .ttf links to clients it doesn't recognise as a browser.
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60))
                .header("User-Agent", "Java").build();
        HttpResponse<InputStream> r = http().send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = r.body()) {
            if (r.statusCode() != 200) throw new IOException("Google answered HTTP " + r.statusCode());
            byte[] bytes = in.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException("the file is too big");
            return bytes;
        }
    }

    private synchronized HttpClient http() {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        return http;
    }

    // ── files ────────────────────────────────────────────────

    private static String fileName(String family) {
        return family.replaceAll("[\\\\/:*?\"<>|]", "");
    }

    private void findFiles() {
        if (!Files.isDirectory(dir)) return;
        try (var list = Files.list(dir)) {
            list.forEach(f -> {
                String name = f.getFileName().toString();
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.endsWith(".ttf") || lower.endsWith(".otf")) files.put(name.substring(0, name.length() - 4), f);
            });
        } catch (IOException e) {
            log.warn("Couldn't read {}: {}", dir, e.toString());
        }
    }

    private void loadState() {
        if (!Files.isRegularFile(stateFile)) return;
        try (InputStream in = Files.newInputStream(stateFile)) {
            state.load(in);
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Couldn't read {}: {}", stateFile, e.toString());
        }
    }

    private void saveState() {
        try {
            Files.createDirectories(stateFile.getParent());
            try (OutputStream out = Files.newOutputStream(stateFile)) {
                state.store(out, null);
            }
        } catch (IOException e) {
            log.warn("Couldn't save {}: {}", stateFile, e.toString());
        }
    }
}
