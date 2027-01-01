package io.github.antlr4ide.lsp.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.eclipse.lsp4j.Position;
import org.junit.jupiter.api.DynamicTest;
import org.opentest4j.AssertionFailedError;

/**
 * One test per caret marker in an example, each checked against its entry in the expectation file
 * next to the example: the shared part of the completion and navigation suites.
 */
final class CaretTests {

  /** Reads an expectation file into one entry per caret marker. */
  @FunctionalInterface
  interface Reader<E> {
    List<E> read(Path file) throws IOException;
  }

  /** Checks one caret against its entry; {@code name} identifies the caret in messages. */
  @FunctionalInterface
  interface Check<E> {
    void check(String text, Position caret, E expected, String name) throws Exception;
  }

  private CaretTests() {}

  /**
   * @param kind what is checked at the carets, such as {@code completion}, which starts each test's
   *     name
   */
  static <E> Stream<DynamicTest> of(
      Path path, String marker, String kind, String suffix, Reader<E> reader, Check<E> check) {
    CaretMarkers marked;
    try {
      marked = CaretMarkers.parse(SuiteFiles.read(path), marker);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    if (marked.carets().isEmpty()) {
      return Stream.of(
          DynamicTest.dynamicTest(
              kind + " carets",
              path.toUri(),
              () -> {
                throw new AssertionFailedError(path + ": no caret marker " + marker);
              }));
    }
    Path expectedFile = SuiteFiles.sibling(path, suffix);
    var tests = new ArrayList<DynamicTest>();
    for (int i = 0; i < marked.carets().size(); i++) {
      int index = i;
      Position caret = marked.carets().get(i);
      String name =
          kind
              + " caret "
              + (i + 1)
              + " at "
              + (caret.getLine() + 1)
              + ":"
              + (caret.getCharacter() + 1);
      tests.add(
          DynamicTest.dynamicTest(
              name,
              path.toUri(),
              () -> {
                List<E> expected = entries(path, expectedFile, reader, marked.carets().size());
                check.check(marked.text(), caret, expected.get(index), path + ", " + name);
              }));
    }
    return tests.stream();
  }

  private static <E> List<E> entries(Path path, Path expectedFile, Reader<E> reader, int carets)
      throws IOException {
    if (!Files.exists(expectedFile)) {
      throw new AssertionFailedError(path + ": needs " + expectedFile.getFileName());
    }
    List<E> expected = reader.read(expectedFile);
    if (expected.size() != carets) {
      throw new AssertionFailedError(
          expectedFile + ": " + expected.size() + " entries for " + carets + " caret markers");
    }
    return expected;
  }

  /** Fails with both lists in the message unless they are equal. */
  static void assertSame(String what, List<String> expected, List<String> actual) {
    if (!actual.equals(expected)) {
      throw new AssertionFailedError(
          what + " should be " + expected + " but was " + actual, expected, actual);
    }
  }
}
