package io.github.antlr4ide.lsp.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.opentest4j.AssertionFailedError;

/** Files in the suites: examples, the expectation files next to them, and golden files. */
final class SuiteFiles {

  private static final List<String> EXPECTATION_SUFFIXES =
      List.of(
          ExpectedError.SUFFIX,
          Expectations.HIGHLIGHT_SUFFIX,
          Expectations.OUTLINE_SUFFIX,
          Expectations.COMPLETION_SUFFIX,
          Expectations.NAVIGATION_SUFFIX);

  private SuiteFiles() {}

  /** The examples in a folder, sorted: every file that is not an expectation file. */
  static Stream<Path> examples(Path dir) {
    return list(dir).filter(Files::isRegularFile).filter(SuiteFiles::isExample);
  }

  static boolean isExample(Path p) {
    String name = p.getFileName().toString();
    // Dot-files such as .gitkeep only keep a folder in git.
    return !name.startsWith(".") && EXPECTATION_SUFFIXES.stream().noneMatch(name::endsWith);
  }

  /** The file next to an example that holds one of its expectations. */
  static Path sibling(Path path, String suffix) {
    return path.resolveSibling(path.getFileName() + suffix);
  }

  /** A folder's entries, sorted. */
  static Stream<Path> list(Path dir) {
    try (var entries = Files.list(dir)) {
      return entries.sorted().toList().stream();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static String read(Path path) throws IOException {
    return Files.readString(path, StandardCharsets.UTF_8);
  }

  /**
   * Compares output with a golden file, or writes the file from it in update mode.
   *
   * @param update whether to write the file instead of comparing
   */
  static void golden(Path expectedFile, List<String> actual, boolean update) throws IOException {
    if (update) {
      Files.writeString(
          expectedFile,
          actual.stream().map(l -> l + "\n").collect(Collectors.joining()),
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
      throw new AssertionFailedError(
          expectedFile
              + " does not match. Run with -D"
              + PackTestSuite.UPDATE_PROPERTY
              + "=true to update it if the change is intended.\nexpected:\n"
              + e
              + "\nbut was:\n"
              + a,
          e,
          a);
    }
  }
}
