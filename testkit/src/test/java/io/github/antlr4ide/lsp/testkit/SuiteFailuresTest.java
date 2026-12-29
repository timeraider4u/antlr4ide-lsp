package io.github.antlr4ide.lsp.testkit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.testkit.sample.SamplePack;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.opentest4j.AssertionFailedError;

/** What a pack author sees when a suite is wrong: each problem fails one test with a message. */
class SuiteFailuresTest {

  @TempDir Path dir;

  /** A suite runner over the folder {@code dir}, for the sample pack. */
  private static final class Suites extends PackTestSuite {
    private final Path root;
    private final boolean update;

    Suites(Path root, boolean update) {
      this.root = root;
      this.update = update;
    }

    @Override
    protected LanguagePack pack() {
      return new SamplePack();
    }

    @Override
    protected Path suitesRoot() {
      return root;
    }

    @Override
    protected boolean updateExpected() {
      return update;
    }
  }

  /**
   * Every test of the parser level, by its path of display names, such as {@code s/valid/a/errors}.
   */
  private static Map<String, Executable> tests(PackTestSuite suites) {
    var tests = new LinkedHashMap<String, Executable>();
    suites.parser().forEach(node -> collect("", node, tests));
    return tests;
  }

  private static void collect(String prefix, DynamicNode node, Map<String, Executable> tests) {
    String name = prefix + node.getDisplayName();
    if (node instanceof DynamicContainer container) {
      container.getChildren().forEach(child -> collect(name + "/", child, tests));
    } else {
      tests.put(name, ((DynamicTest) node).getExecutable());
    }
  }

  private Path write(String file, String text) throws IOException {
    Path path = dir.resolve(file);
    Files.createDirectories(path.getParent());
    return Files.writeString(path, text);
  }

  private static String failure(Executable test) {
    return assertThrows(AssertionFailedError.class, test).getMessage();
  }

  @Test
  void noSuitesFolder() {
    Map<String, Executable> tests = tests(new Suites(dir.resolve("missing"), false));
    assertEquals(List.of("suites folder exists"), List.copyOf(tests.keySet()));
    assertTrue(failure(tests.get("suites folder exists")).startsWith("No suites folder at "));
  }

  @Test
  void examplesNeedNoGroupAndOtherFoldersAreGroups() throws IOException {
    write("valid/a.sample", "a = 1;\n");
    write("half-typed/invalid/b.sample", "a = ;\n");
    write("typo/a.sample", "a = 1;\n");
    assertEquals(
        List.of("valid/a.sample/errors", "half-typed/invalid/b.sample/errors"),
        List.copyOf(tests(new Suites(dir, false)).keySet()));
  }

  @Test
  void theDefaultFolderIsNamedAfterThePack() {
    var suites =
        new PackTestSuite() {
          @Override
          protected LanguagePack pack() {
            return new SamplePack();
          }
        };
    assertEquals(Path.of("src", "test", "antlr4ide", "sample"), suites.suitesRoot());
  }

  @Test
  void goldenFilesAreComparedOrWritten() throws Throwable {
    write("s/valid/a.sample", "a = 1;\n");
    write("s/valid/a.sample.outline", "b variable 1:1\n\n\n");
    Map<String, Executable> compared = tests(new Suites(dir, false));
    assertEquals(
        List.of("s/valid/a.sample/errors", "s/valid/a.sample/outline"),
        List.copyOf(compared.keySet()));
    compared.get("s/valid/a.sample/errors").execute();
    String message = failure(compared.get("s/valid/a.sample/outline"));
    assertTrue(message.contains("a.sample.outline does not match"), message);
    assertTrue(message.contains("expected:\nb variable 1:1\nbut was:\na variable 1:1"), message);

    // In update mode a valid example gets both golden files, written from what the pack does.
    Map<String, Executable> updated = tests(new Suites(dir, true));
    for (Executable test : updated.values()) {
      test.execute();
    }
    assertEquals("a variable 1:1\n", Files.readString(dir.resolve("s/valid/a.sample.outline")));
    assertTrue(Files.exists(dir.resolve("s/valid/a.sample.highlight")));
    tests(new Suites(dir, false)).values().forEach(test -> assertDoesNotThrow(test));
  }

  @Test
  void invalidExamplesGetNoGoldenFilesInUpdateMode() throws Throwable {
    write("s/invalid/b.sample", "a = ;\n");
    Map<String, Executable> tests = tests(new Suites(dir, true));
    assertEquals(List.of("s/invalid/b.sample/errors"), List.copyOf(tests.keySet()));
    tests.get("s/invalid/b.sample/errors").execute();
  }

  @Test
  void caretProblems() throws IOException {
    write("s/completion/no-marker.sample", "a = 1;\n");
    write("s/completion/no-expectations.sample", "a = ‸1;\n");
    write("s/completion/too-few.sample", "a ‸= ‸1;\n");
    write("s/completion/too-few.sample.completion.json", "[ { \"empty\": true } ]");
    Map<String, Executable> tests = tests(new Suites(dir, false));
    assertTrue(
        failure(tests.get("s/completion/no-marker.sample/carets")).endsWith(": no caret marker ‸"));
    assertTrue(
        failure(tests.get("s/completion/no-expectations.sample/caret 1 at 1:5"))
            .endsWith(": needs no-expectations.sample.completion.json"));
    assertTrue(
        failure(tests.get("s/completion/too-few.sample/caret 2 at 1:5"))
            .endsWith("too-few.sample.completion.json: 1 entries for 2 caret markers"));
  }

  @Test
  void navigationMismatch() throws IOException {
    write("s/navigation/a.sample", "‸a = 1;\n");
    write("s/navigation/a.sample.navigation.json", "[ { \"definition\": [\"2:1\"] } ]");
    Map<String, Executable> tests = tests(new Suites(dir, false));
    Executable caret = tests.values().iterator().next();
    String message = failure(caret);
    assertTrue(message.contains(": definition should be [2:1] but was "), message);
  }

  @Test
  void missingFolder() {
    assertThrows(UncheckedIOException.class, () -> SuiteFiles.list(dir.resolve("missing")));
  }

  @Test
  void dynamicTestsPointAtTheirFiles() throws IOException {
    Path example = write("s/valid/a.sample", "a = 1;\n");
    DynamicNode suite = new Suites(dir, false).parser().findFirst().orElseThrow();
    DynamicNode valid = ((DynamicContainer) suite).getChildren().findFirst().orElseThrow();
    Stream<? extends DynamicNode> files = ((DynamicContainer) valid).getChildren();
    assertEquals(example.toUri(), files.findFirst().orElseThrow().getTestSourceUri().orElseThrow());
  }
}
