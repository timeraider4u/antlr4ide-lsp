package io.github.antlr4ide.lsp.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.opentest4j.AssertionFailedError;

import io.github.antlr4ide.lsp.pack.LanguagePack;

/**
 * Runs a pack's test suites. Extend it once per pack:
 *
 * <pre>
 * class DotconfigPackTest extends PackTestSuite {
 *     &#64;Override
 *     protected LanguagePack pack() {
 *         return new DotconfigPack();
 *     }
 * }
 * </pre>
 *
 * <p>Suites live in {@code src/test/suites/<suite>/}, one example file per test:
 * <ul>
 * <li>{@code valid/}: must parse without errors.</li>
 * <li>{@code invalid/}: must produce errors. If {@code foo.config.errors.json} lies next to the
 * file, the errors must match it in order (see {@link ExpectedError}).</li>
 * <li>Next to any example, {@code foo.config.highlight} and {@code foo.config.outline} hold the
 * expected highlighting and outline (see {@link Expectations}). Run the tests with
 * {@code -Dantlr4ide.updateExpected=true} to write them from the current output: this rewrites
 * those that exist and creates them for every file in {@code valid/}. Review the diff before
 * committing.</li>
 * <li>{@code completion/}: examples with caret markers ({@code ‸} unless {@link #caretMarker()}
 * says otherwise), each with a {@code foo.config.completion.json} that says what must and must
 * not be offered at each marker (see {@link CompletionExpectation}). These files may contain
 * errors; half-typed text usually does.</li>
 * <li>{@code navigation/}: examples with caret markers, each with a {@code foo.g4.navigation.json}
 * that says where go to definition must lead and which references must be found (see
 * {@link NavigationExpectation}).</li>
 * </ul>
 *
 * <p>Every check runs at two levels: the core functions directly, and through the server, which
 * is what an editor receives.
 *
 * <p>Gradle does not pass system properties to tests, and does not know the suites are inputs.
 * Add this to the pack's build file:
 *
 * <pre>
 * tasks.test {
 *     inputs.files(fileTree("src/test/suites")).withPathSensitivity(PathSensitivity.RELATIVE)
 *     val update = providers.systemProperty("antlr4ide.updateExpected")
 *     if (update.isPresent) {
 *         systemProperty("antlr4ide.updateExpected", update.get())
 *         outputs.upToDateWhen { false }
 *     }
 * }
 * </pre>
 */
public abstract class PackTestSuite {

    /** The system property that turns on writing the golden files. */
    public static final String UPDATE_PROPERTY = "antlr4ide.updateExpected";

    /** The pack under test. */
    protected abstract LanguagePack pack();

    /** The folder that holds the suites. Relative paths start at the module folder. */
    protected Path suitesRoot() {
        return Path.of("src", "test", "suites");
    }

    /** How long the server level waits for an answer. */
    protected long timeoutSeconds() {
        return 10;
    }

    /** The caret marker in completion examples. Choose one the language never uses. */
    protected String caretMarker() {
        return "‸";
    }

    /** Whether to write golden files instead of comparing them. */
    protected boolean updateExpected() {
        return Boolean.parseBoolean(System.getProperty(UPDATE_PROPERTY));
    }

    @TestFactory
    Stream<DynamicNode> parser() {
        return suites(new Level.Direct(pack()));
    }

    @TestFactory
    Stream<DynamicNode> server() {
        return suites(new Level.Server(pack(), timeoutSeconds()));
    }

    private Stream<DynamicNode> suites(Level level) {
        Path root = suitesRoot();
        if (!Files.isDirectory(root)) {
            return Stream.of(DynamicTest.dynamicTest("suites folder exists", () -> {
                throw new AssertionFailedError("No suites folder at " + root.toAbsolutePath());
            }));
        }
        return list(root).filter(Files::isDirectory).map(suite -> DynamicContainer.dynamicContainer(
                suite.getFileName().toString(), suite.toUri(),
                Stream.of(examples(suite, true, level), examples(suite, false, level), completion(suite, level),
                        navigation(suite, level))
                        .flatMap(Stream::ofNullable)));
    }

    private DynamicNode examples(Path suite, boolean valid, Level level) {
        Path dir = suite.resolve(valid ? "valid" : "invalid");
        if (!Files.isDirectory(dir)) {
            return null;
        }
        var files = list(dir).filter(Files::isRegularFile).filter(PackTestSuite::isExample)
                .map(p -> DynamicContainer.dynamicContainer(p.getFileName().toString(), p.toUri(),
                        checks(new ExampleFile(p, valid), level)));
        return DynamicContainer.dynamicContainer(dir.getFileName().toString(), dir.toUri(), files);
    }

    private Stream<DynamicTest> checks(ExampleFile file, Level level) {
        Path path = file.path();
        var tests = new ArrayList<DynamicTest>();
        tests.add(DynamicTest.dynamicTest("errors", path.toUri(),
                () -> file.check(level.errors(path, read(path)))));

        Path highlight = sibling(path, Expectations.HIGHLIGHT_SUFFIX);
        if (Files.exists(highlight) || (updateExpected() && file.valid())) {
            tests.add(DynamicTest.dynamicTest("highlight", highlight.toUri(),
                    () -> golden(highlight, level.highlight(path, read(path)))));
        }
        Path outline = sibling(path, Expectations.OUTLINE_SUFFIX);
        if (Files.exists(outline) || (updateExpected() && file.valid())) {
            tests.add(DynamicTest.dynamicTest("outline", outline.toUri(),
                    () -> golden(outline, level.outline(path, read(path)))));
        }
        return tests.stream();
    }

    private DynamicNode completion(Path suite, Level level) {
        Path dir = suite.resolve("completion");
        if (!Files.isDirectory(dir)) {
            return null;
        }
        var files = list(dir).filter(Files::isRegularFile).filter(PackTestSuite::isExample)
                .map(p -> DynamicContainer.dynamicContainer(p.getFileName().toString(), p.toUri(),
                        carets(p, level)));
        return DynamicContainer.dynamicContainer("completion", dir.toUri(), files);
    }

    private DynamicNode navigation(Path suite, Level level) {
        Path dir = suite.resolve("navigation");
        if (!Files.isDirectory(dir)) {
            return null;
        }
        var files = list(dir).filter(Files::isRegularFile).filter(PackTestSuite::isExample)
                .map(p -> DynamicContainer.dynamicContainer(p.getFileName().toString(), p.toUri(),
                        navigationCarets(p, level)));
        return DynamicContainer.dynamicContainer("navigation", dir.toUri(), files);
    }

    private Stream<DynamicTest> navigationCarets(Path path, Level level) {
        CaretMarkers marked;
        try {
            marked = CaretMarkers.parse(read(path), caretMarker());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Path expectedFile = sibling(path, Expectations.NAVIGATION_SUFFIX);
        if (marked.carets().isEmpty()) {
            return Stream.of(DynamicTest.dynamicTest("carets", path.toUri(), () -> {
                throw new AssertionFailedError(path + ": no caret marker " + caretMarker());
            }));
        }
        var tests = new ArrayList<DynamicTest>();
        for (int i = 0; i < marked.carets().size(); i++) {
            int index = i;
            var caret = marked.carets().get(i);
            String name = "caret " + (i + 1) + " at " + (caret.getLine() + 1) + ":" + (caret.getCharacter() + 1);
            tests.add(DynamicTest.dynamicTest(name, path.toUri(), () -> {
                if (!Files.exists(expectedFile)) {
                    throw new AssertionFailedError(path + ": needs " + expectedFile.getFileName());
                }
                List<NavigationExpectation> expected = NavigationExpectation.read(expectedFile);
                if (expected.size() != marked.carets().size()) {
                    throw new AssertionFailedError(expectedFile + ": " + expected.size() + " entries for "
                            + marked.carets().size() + " caret markers");
                }
                var e = expected.get(index);
                if (e.definition() != null) {
                    var actual = level.definition(path, marked.text(), caret);
                    if (!actual.equals(e.definition())) {
                        throw new AssertionFailedError(path + ", " + name + ": definition should be " + e.definition()
                                + " but was " + actual, e.definition(), actual);
                    }
                }
                if (e.references() != null) {
                    var actual = level.references(path, marked.text(), caret);
                    if (!actual.equals(e.references())) {
                        throw new AssertionFailedError(path + ", " + name + ": references should be " + e.references()
                                + " but was " + actual, e.references(), actual);
                    }
                }
            }));
        }
        return tests.stream();
    }

    private Stream<DynamicTest> carets(Path path, Level level) {
        CaretMarkers marked;
        try {
            marked = CaretMarkers.parse(read(path), caretMarker());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Path expectedFile = sibling(path, Expectations.COMPLETION_SUFFIX);
        if (marked.carets().isEmpty()) {
            return Stream.of(DynamicTest.dynamicTest("carets", path.toUri(), () -> {
                throw new AssertionFailedError(path + ": no caret marker " + caretMarker());
            }));
        }
        var tests = new ArrayList<DynamicTest>();
        for (int i = 0; i < marked.carets().size(); i++) {
            int index = i;
            var caret = marked.carets().get(i);
            String name = "caret " + (i + 1) + " at " + (caret.getLine() + 1) + ":" + (caret.getCharacter() + 1);
            tests.add(DynamicTest.dynamicTest(name, path.toUri(), () -> {
                if (!Files.exists(expectedFile)) {
                    throw new AssertionFailedError(path + ": needs " + expectedFile.getFileName());
                }
                List<CompletionExpectation> expected = CompletionExpectation.read(expectedFile);
                if (expected.size() != marked.carets().size()) {
                    throw new AssertionFailedError(expectedFile + ": " + expected.size() + " entries for "
                            + marked.carets().size() + " caret markers");
                }
                List<String> offered = level.completion(path, marked.text(), caret);
                String problem = expected.get(index).problem(offered);
                if (problem != null) {
                    throw new AssertionFailedError(path + ", " + name + ": " + problem);
                }
            }));
        }
        return tests.stream();
    }

    private void golden(Path expectedFile, List<String> actual) throws IOException {
        if (updateExpected()) {
            Files.writeString(expectedFile, actual.stream().map(l -> l + "\n").collect(Collectors.joining()),
                    StandardCharsets.UTF_8);
            return;
        }
        List<String> expected = Files.readAllLines(expectedFile, StandardCharsets.UTF_8);
        while (!expected.isEmpty() && expected.getLast().isEmpty()) {
            expected = expected.subList(0, expected.size() - 1);
        }
        if (!expected.equals(actual)) {
            String e = String.join("\n", expected);
            String a = String.join("\n", actual);
            throw new AssertionFailedError(expectedFile + " does not match. Run with -D" + UPDATE_PROPERTY
                    + "=true to update it if the change is intended.\nexpected:\n" + e + "\nbut was:\n" + a, e, a);
        }
    }

    private static boolean isExample(Path p) {
        String name = p.getFileName().toString();
        return !name.endsWith(ExpectedError.SUFFIX) && !name.endsWith(Expectations.HIGHLIGHT_SUFFIX)
                && !name.endsWith(Expectations.OUTLINE_SUFFIX) && !name.endsWith(Expectations.COMPLETION_SUFFIX)
                && !name.endsWith(Expectations.NAVIGATION_SUFFIX);
    }

    private static Path sibling(Path path, String suffix) {
        return path.resolveSibling(path.getFileName() + suffix);
    }

    private static Stream<Path> list(Path dir) {
        try (var entries = Files.list(dir)) {
            return new ArrayList<>(entries.sorted().toList()).stream();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
