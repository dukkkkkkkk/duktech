package io.github.dukkkkkkkk.duktech.font;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The list of every Google Fonts family (about 1,900), most popular first. It ships in the jar. */
public final class FontCatalog {

    /** {@code variant} is the weight to download, like {@code 400}, {@code 300} or {@code 400i}. */
    public record Family(String name, String category, String variant) {}

    public static final List<String> CATEGORIES = List.of("Sans Serif", "Serif", "Display", "Handwriting", "Monospace");

    private static final List<Family> FAMILIES = load();

    private FontCatalog() {}

    /** Matching families, best first: names that start with the query, then ones that contain it. Null category = all. */
    public static List<Family> search(String query, String category) {
        String q = squash(query);
        List<Family> starts = new ArrayList<>();
        List<Family> contains = new ArrayList<>();
        for (Family f : FAMILIES) {
            if (category != null && !category.equals(f.category)) continue;
            String name = squash(f.name);
            if (name.equals(q)) starts.add(0, f);
            else if (name.startsWith(q)) starts.add(f);
            else if (name.contains(q)) contains.add(f);
        }
        starts.addAll(contains);
        return starts;
    }

    static String squash(String s) {
        return s.toLowerCase(Locale.ROOT).replace(" ", "");
    }

    private static List<Family> load() {
        List<Family> out = new ArrayList<>();
        try (InputStream in = FontCatalog.class.getResourceAsStream("/duktech/google-fonts.tsv")) {
            if (in == null) throw new IOException("google-fonts.tsv is missing from the jar");
            BufferedReader lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = lines.readLine()) != null; ) {
                String[] p = line.split("\t");
                if (p.length == 3) out.add(new Family(p[0], p[1], p[2]));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return List.copyOf(out);
    }
}
