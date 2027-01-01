package io.github.antlr4ide.lsp.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.opentest4j.AssertionFailedError;

/** Files of the examples: finding them, the expected files next to them, and actual results. */
final class SuiteFiles {

  private SuiteFiles() {}

  /**
   * Every file below a folder whose name matches one of the patterns, at any depth, sorted. A
   * missing folder has none.
   */
  static List<Path> examples(Path root, List<String> filePatterns) throws IOException {
    if (!Files.isDirectory(root)) {
      return List.of();
    }
    var fs = FileSystems.getDefault();
    List<PathMatcher> matchers =
        filePatterns.stream().map(p -> fs.getPathMatcher("glob:" + p)).toList();
    try (Stream<Path> files = Files.walk(root)) {
      return files
          .filter(Files::isRegularFile)
          .filter(p -> matchers.stream().anyMatch(m -> m.matches(p.getFileName())))
          .sorted()
          .toList();
    }
  }

  /** The file next to an example, or next to its actual results, with an ending added. */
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

  /** Writes a file, with the folders it needs. */
  static void write(Path path, String text) throws IOException {
    Files.createDirectories(path.toAbsolutePath().getParent());
    Files.writeString(path, text, StandardCharsets.UTF_8);
  }

  /** Lines as a file's text: each line ends in {@code \n}. */
  static String text(List<String> lines) {
    return lines.stream().map(l -> l + "\n").collect(Collectors.joining());
  }

  /** Deletes a folder with everything in it, if it exists. */
  static void deleteTree(Path dir) throws IOException {
    if (!Files.exists(dir)) {
      return;
    }
    try (Stream<Path> paths = Files.walk(dir)) {
      for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(p);
      }
    }
  }

  /**
   * Compares output with an expected file line by line; trailing empty lines do not count.
   *
   * @param actualFile where the actual result was written, for the message
   */
  static void compare(Path expectedFile, List<String> actual, Path actualFile) throws IOException {
    List<String> expected = Files.readAllLines(expectedFile, StandardCharsets.UTF_8);
    while (!expected.isEmpty() && expected.getLast().isEmpty()) {
      expected = expected.subList(0, expected.size() - 1);
    }
    if (!expected.equals(actual)) {
      String e = String.join("\n", expected);
      String a = String.join("\n", actual);
      throw new AssertionFailedError(mismatch(expectedFile, actualFile, e, a), e, a);
    }
  }

  static String mismatch(Path expectedFile, Path actualFile, String expected, String actual) {
    return expectedFile
        + " does not match; the actual result is in "
        + actualFile
        + "\nexpected:\n"
        + expected
        + "\nbut was:\n"
        + actual;
  }
}
