package io.github.antlr4ide.lsp.testkit;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.TestFactory;

/**
 * Runs a pack's test examples. Extend it once per pack:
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
 * <p>Any file below {@code src/test/antlr4ide/<pack id>/} whose name matches one of the pack's
 * {@link LanguagePack#filePatterns() file patterns} is an example. Folders only sort, at any depth.
 * A file named like an example plus one of these endings says what is checked; other files are
 * ignored:
 *
 * <ul>
 *   <li>none: the example parses without syntax errors.
 *   <li>{@code .errors.json}: it has exactly these syntax errors (see {@link ExpectedError}).
 *   <li>{@code .tokens.json} and {@code .tree}: its tokens and its parse tree (see {@link
 *       ParseView}).
 *   <li>{@code .highlight} and {@code .outline}: its highlighting and outline (see {@link
 *       Expectations}).
 *   <li>{@code .completion.json}: what must and must not be offered at each caret marker ({@code ‸}
 *       unless {@link #caretMarker()} says otherwise; see {@link CompletionExpectation}).
 *   <li>{@code .navigation.json}: where go to definition leads and which references are found at
 *       each marker (see {@link NavigationExpectation}).
 * </ul>
 *
 * <p>With a {@code .completion.json} or {@code .navigation.json}, the example is half-typed: its
 * caret markers are removed before parsing, and its syntax errors are checked only if it has an
 * {@code .errors.json}. Warnings are never checked. Each example runs through the server, as an
 * editor gets it; the tokens and the tree come from the pack's lexer and parser.
 *
 * <p>Each run empties {@code build/antlr4ide/actual/<pack id>/} and writes each example's actual
 * errors (where it has any), tokens, parse tree, highlighting and outline there, under the same
 * paths as the examples. Copy what you want to keep next to the example; nothing writes into {@code
 * src/test/}. The run prints the number of examples; a pack without examples has no tests.
 */
public abstract class PackTestSuite {

  /** The system property that names the folder of actual results. */
  public static final String ACTUAL_PROPERTY = "antlr4ide.actualDir";

  /** The pack under test. */
  protected abstract LanguagePack pack();

  /**
   * The pack's folder of examples, {@code src/test/antlr4ide/<pack id>} unless overridden. Relative
   * paths start at the module folder.
   */
  protected Path suitesRoot() {
    return Path.of("src", "test", "antlr4ide", pack().id());
  }

  /**
   * The folder of actual results of all packs: the system property {@value #ACTUAL_PROPERTY}, or
   * else {@code build/antlr4ide/actual}. The pack's results go into its sub-folder named after its
   * id.
   */
  protected Path actualRoot() {
    String dir = System.getProperty(ACTUAL_PROPERTY);
    return dir == null ? Path.of("build", "antlr4ide", "actual") : Path.of(dir);
  }

  /** How long the server waits for an answer. */
  protected long timeoutSeconds() {
    return 10;
  }

  /** The caret marker in half-typed examples. Choose one the language never uses. */
  protected String caretMarker() {
    return "‸";
  }

  @TestFactory
  Stream<DynamicNode> examples() throws IOException {
    LanguagePack pack = pack();
    Path root = suitesRoot();
    Path actual = actualRoot().resolve(pack.id());
    List<Path> examples = SuiteFiles.examples(root, pack.filePatterns());
    System.out.println(
        "antlr4ide: "
            + examples.size()
            + (examples.size() == 1 ? " test example for " : " test examples for ")
            + pack.id());
    SuiteFiles.deleteTree(actual);
    if (examples.isEmpty()) {
      return Stream.empty();
    }
    var server = new ServerLevel(pack, timeoutSeconds());
    return children(
        root,
        examples,
        p -> new Example(pack, server, caretMarker(), p, actual.resolve(root.relativize(p))));
  }

  /** Makes an example's tests from its path. */
  @FunctionalInterface
  private interface Examples {
    Example of(Path path);
  }

  /** A folder's sub-folders that hold examples and its examples, sorted, as containers. */
  private static Stream<DynamicNode> children(Path dir, List<Path> examples, Examples make) {
    return SuiteFiles.list(dir)
        .flatMap(p -> {
          String name = p.getFileName().toString();
          if (Files.isDirectory(p)) {
            if (examples.stream().noneMatch(e -> e.startsWith(p))) {
              return Stream.empty();
            }
            return Stream.of(
                DynamicContainer.dynamicContainer(name, p.toUri(), children(p, examples, make)));
          }
          if (!examples.contains(p)) {
            return Stream.empty();
          }
          return Stream.of(DynamicContainer.dynamicContainer(name, p.toUri(), make.of(p).tests()));
        });
  }
}
