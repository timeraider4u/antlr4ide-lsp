package io.github.antlr4ide.lsp.core;

import java.net.URI;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;

import io.github.antlr4ide.lsp.pack.LanguagePack;

/** The language packs a server knows, and which file each one handles. */
public final class PackRegistry {

    private record Entry(LanguagePack pack, List<PathMatcher> matchers) {}

    private final List<Entry> entries;
    private final LanguagePack fallback;

    private PackRegistry(List<LanguagePack> packs, LanguagePack fallback) {
        this.entries = packs.stream().map(PackRegistry::entry).toList();
        this.fallback = fallback;
    }

    private static Entry entry(LanguagePack pack) {
        var fs = FileSystems.getDefault();
        var matchers = pack.filePatterns().stream().map(p -> fs.getPathMatcher("glob:" + p)).toList();
        return new Entry(pack, matchers);
    }

    /** Every pack on the class path, found through {@link ServiceLoader}. */
    public static PackRegistry fromClassPath() {
        var packs = new ArrayList<LanguagePack>();
        ServiceLoader.load(LanguagePack.class).forEach(packs::add);
        return new PackRegistry(packs, null);
    }

    /** Exactly these packs, matched by their file patterns. */
    public static PackRegistry of(LanguagePack... packs) {
        return new PackRegistry(List.of(packs), null);
    }

    /** One pack that handles every file, whatever its name. Used by the testkit. */
    public static PackRegistry single(LanguagePack pack) {
        return new PackRegistry(List.of(pack), pack);
    }

    public List<LanguagePack> packs() {
        return entries.stream().map(Entry::pack).toList();
    }

    /** The pack for a document URI, matched on the file name. */
    public Optional<LanguagePack> forUri(String uri) {
        if (fallback != null) {
            return Optional.of(fallback);
        }
        Path fileName = fileName(uri);
        if (fileName == null) {
            return Optional.empty();
        }
        return entries.stream()
                .filter(e -> e.matchers().stream().anyMatch(m -> m.matches(fileName)))
                .map(Entry::pack)
                .findFirst();
    }

    private static Path fileName(String uri) {
        try {
            String path = URI.create(uri).getPath();
            if (path == null || path.isEmpty() || path.endsWith("/")) {
                return null;
            }
            return Path.of(path.substring(path.lastIndexOf('/') + 1));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
