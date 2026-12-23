package io.github.antlr4ide.lsp.testkit;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.opentest4j.AssertionFailedError;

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
 *
 * <ul>
 *   <li>{@code valid/}: must parse without errors.
 *   <li>{@code invalid/}: must produce errors. If {@code foo.config.errors.json} lies next to the
 *       file, the errors must match it in order (see {@link ExpectedError}).
 *   <li>Next to any example, {@code foo.config.highlight} and {@code foo.config.outline} hold the
 *       expected highlighting and outline (see {@link Expectations}). Run the tests with {@code
 *       -Dantlr4ide.updateExpected=true} to write them from the current output: this rewrites those
 *       that exist and creates them for every file in {@code valid/}. Review the diff before
 *       committing.
 *   <li>{@code completion/}: examples with caret markers ({@code ‸} unless {@link #caretMarker()}
 *       says otherwise), each with a {@code foo.config.completion.json} that says what must and
 *       must not be offered at each marker (see {@link CompletionExpectation}). These files may
 *       contain errors; half-typed text usually does.
 *   <li>{@code navigation/}: examples with caret markers, each with a {@code
 *       foo.g4.navigation.json} that says where go to definition must lead and which references
 *       must be found (see {@link NavigationExpectation}).
 * </ul>
 *
 * <p>Every check runs at two levels: the core functions directly, and through the server, which is
 * what an editor receives.
 *
 * <p>Gradle does not pass system properties to tests, and does not know the suites are inputs. Add
 * this to the pack's build file:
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
    return suites(new DirectLevel(pack()));
  }

  @TestFactory
  Stream<DynamicNode> server() {
    return suites(new ServerLevel(pack(), timeoutSeconds()));
  }

  private Stream<DynamicNode> suites(Level level) {
    Path root = suitesRoot();
    if (!Files.isDirectory(root)) {
      return Stream.of(
          DynamicTest.dynamicTest(
              "suites folder exists",
              () -> {
                throw new AssertionFailedError("No suites folder at " + root.toAbsolutePath());
              }));
    }
    return SuiteFiles.list(root)
        .filter(Files::isDirectory)
        .map(suite ->
            DynamicContainer.dynamicContainer(
                suite.getFileName().toString(),
                suite.toUri(),
                Stream.of(
                        folder(suite, "valid", p -> checks(new ExampleFile(p, true), level)),
                        folder(suite, "invalid", p -> checks(new ExampleFile(p, false), level)),
                        folder(suite, "completion", p -> completion(p, level)),
                        folder(suite, "navigation", p -> navigation(p, level)))
                    .flatMap(Stream::ofNullable)));
  }

  /**
   * A container with the tests of each example in a suite folder, or null if there is no such
   * folder.
   */
  private static DynamicNode folder(
      Path suite, String name, Function<Path, Stream<DynamicTest>> tests) {
    Path dir = suite.resolve(name);
    if (!Files.isDirectory(dir)) {
      return null;
    }
    return DynamicContainer.dynamicContainer(
        name,
        dir.toUri(),
        SuiteFiles.examples(dir)
            .map(p ->
                DynamicContainer.dynamicContainer(
                    p.getFileName().toString(), p.toUri(), tests.apply(p))));
  }

  private Stream<DynamicTest> checks(ExampleFile file, Level level) {
    Path path = file.path();
    var tests = new ArrayList<DynamicTest>();
    tests.add(
        DynamicTest.dynamicTest(
            "errors", path.toUri(), () -> file.check(level.errors(path, SuiteFiles.read(path)))));
    Path highlight = SuiteFiles.sibling(path, Expectations.HIGHLIGHT_SUFFIX);
    if (Files.exists(highlight) || (updateExpected() && file.valid())) {
      tests.add(
          DynamicTest.dynamicTest(
              "highlight",
              highlight.toUri(),
              () ->
                  SuiteFiles.golden(
                      highlight, level.highlight(path, SuiteFiles.read(path)), updateExpected())));
    }
    Path outline = SuiteFiles.sibling(path, Expectations.OUTLINE_SUFFIX);
    if (Files.exists(outline) || (updateExpected() && file.valid())) {
      tests.add(
          DynamicTest.dynamicTest(
              "outline",
              outline.toUri(),
              () ->
                  SuiteFiles.golden(
                      outline, level.outline(path, SuiteFiles.read(path)), updateExpected())));
    }
    return tests.stream();
  }

  private Stream<DynamicTest> completion(Path path, Level level) {
    return CaretTests.of(
        path,
        caretMarker(),
        Expectations.COMPLETION_SUFFIX,
        CompletionExpectation::read,
        (text, caret, expected, name) -> {
          String problem = expected.problem(level.completion(path, text, caret));
          if (problem != null) {
            throw new AssertionFailedError(name + ": " + problem);
          }
        });
  }

  private Stream<DynamicTest> navigation(Path path, Level level) {
    return CaretTests.of(
        path,
        caretMarker(),
        Expectations.NAVIGATION_SUFFIX,
        NavigationExpectation::read,
        (text, caret, expected, name) -> {
          if (expected.definition() != null) {
            CaretTests.assertSame(
                name + ": definition", expected.definition(), level.definition(path, text, caret));
          }
          if (expected.references() != null) {
            CaretTests.assertSame(
                name + ": references", expected.references(), level.references(path, text, caret));
          }
        });
  }
}
