package io.github.antlr4ide.lsp.testkit;

import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.testkit.sample.SamplePack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.function.Executable;
import org.opentest4j.AssertionFailedError;

/**
 * The sample pack's suite over {@code <dir>/examples}, with its actual results in {@code
 * <dir>/actual}: what a pack author sees, test by test. Abstract, so that JUnit does not run it as
 * a test class of its own; {@link #in} makes one.
 */
abstract class TempSuite extends PackTestSuite {

  final Path examples;
  final Path actual;

  static TempSuite in(Path dir) {
    return new TempSuite(dir) {};
  }

  private TempSuite(Path dir) {
    examples = dir.resolve("examples");
    actual = dir.resolve("actual");
  }

  @Override
  protected LanguagePack pack() {
    return new SamplePack();
  }

  @Override
  protected Path suitesRoot() {
    return examples;
  }

  @Override
  protected Path actualRoot() {
    return actual;
  }

  /** Writes a file below the examples folder. */
  Path write(String file, String text) throws IOException {
    Path path = examples.resolve(file);
    Files.createDirectories(path.getParent());
    return Files.writeString(path, text);
  }

  /** A file of the sample pack's actual results. */
  Path actual(String file) {
    return actual.resolve("sample").resolve(file);
  }

  /** Every test, by its path of display names, such as {@code valid/a.sample/errors}. */
  Map<String, Executable> tests() throws IOException {
    var tests = new LinkedHashMap<String, Executable>();
    examples().forEach(node -> collect("", node, tests));
    return tests;
  }

  /** Runs every test, in order, and fails at the first that fails. */
  Map<String, Executable> runAll() throws Throwable {
    Map<String, Executable> tests = tests();
    for (Executable test : tests.values()) {
      test.execute();
    }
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

  static String failure(Executable test) {
    return assertThrows(AssertionFailedError.class, test).getMessage();
  }
}
