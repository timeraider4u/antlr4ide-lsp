package io.github.antlr4ide.lsp.testkit;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.function.Executable;
import org.opentest4j.AssertionFailedError;

/**
 * One example and its tests. The files next to it say what is checked; its first test also writes
 * the actual errors, tokens, parse tree, highlighting and outline next to {@code actual}.
 *
 * @param path the example
 * @param actual where its actual results go, without their endings
 */
record Example(LanguagePack pack, ServerLevel server, String marker, Path path, Path actual) {

  /** What the pack makes of the whole example. */
  private record Results(ServerLevel.Results server, JsonArray tokens, List<String> tree) {}

  private Path expected(String suffix) {
    return SuiteFiles.sibling(path, suffix);
  }

  private Path actual(String suffix) {
    return SuiteFiles.sibling(actual, suffix);
  }

  /** Whether the example has caret markers, as it has with completion or navigation checks. */
  private boolean halfTyped() {
    return Files.exists(expected(Expectations.COMPLETION_SUFFIX))
        || Files.exists(expected(Expectations.NAVIGATION_SUFFIX));
  }

  Stream<DynamicTest> tests() {
    var tests = new ArrayList<DynamicTest>();
    // Filled by the first test; the others run after it and reuse what it found.
    var results = new Results[1];
    boolean checkErrors = !halfTyped() || Files.exists(expected(ExpectedError.SUFFIX));
    tests.add(
        test(
            checkErrors ? "errors" : "actual results",
            () -> {
              results[0] = results();
              if (checkErrors) {
                checkErrors(results[0].server().errors());
              }
            }));
    if (Files.exists(expected(Expectations.TOKENS_SUFFIX))) {
      tests.add(test("tokens", () -> checkTokens(results(results).tokens())));
    }
    if (Files.exists(expected(Expectations.TREE_SUFFIX))) {
      tests.add(test("tree", () -> compare(Expectations.TREE_SUFFIX, results(results).tree())));
    }
    if (Files.exists(expected(Expectations.HIGHLIGHT_SUFFIX))) {
      tests.add(
          test(
              "highlight",
              () -> compare(Expectations.HIGHLIGHT_SUFFIX, results(results).server().highlight())));
    }
    if (Files.exists(expected(Expectations.OUTLINE_SUFFIX))) {
      tests.add(
          test(
              "outline",
              () -> compare(Expectations.OUTLINE_SUFFIX, results(results).server().outline())));
    }
    return Stream.concat(tests.stream(), carets());
  }

  private DynamicTest test(String name, Executable body) {
    return DynamicTest.dynamicTest(name, path.toUri(), body);
  }

  /** The results the first test found, or found now if it was not run. */
  private Results results(Results[] found) throws Exception {
    if (found[0] == null) {
      found[0] = results();
    }
    return found[0];
  }

  /** Runs the pack over the example and writes what it found to the actual files. */
  private Results results() throws Exception {
    String text = SuiteFiles.read(path);
    if (halfTyped()) {
      text = CaretMarkers.parse(text, marker).text();
    }
    var results =
        new Results(
            server.results(path, text), ParseView.tokens(pack, text), ParseView.tree(pack, text));
    Path errors = actual(ExpectedError.SUFFIX);
    Files.deleteIfExists(errors);
    if (!results.server().errors().isEmpty()) {
      SuiteFiles.write(errors, ExpectedError.file(results.server().errors()));
    }
    SuiteFiles.write(actual(Expectations.TOKENS_SUFFIX), ParseView.tokensFile(results.tokens()));
    SuiteFiles.write(actual(Expectations.TREE_SUFFIX), SuiteFiles.text(results.tree()));
    SuiteFiles.write(
        actual(Expectations.HIGHLIGHT_SUFFIX), SuiteFiles.text(results.server().highlight()));
    SuiteFiles.write(
        actual(Expectations.OUTLINE_SUFFIX), SuiteFiles.text(results.server().outline()));
    return results;
  }

  /** Without an {@code .errors.json} no error is allowed; with one, exactly those errors. */
  private void checkErrors(List<ReportedError> actual) throws IOException {
    Path expectedFile = expected(ExpectedError.SUFFIX);
    if (!Files.exists(expectedFile)) {
      if (!actual.isEmpty()) {
        throw new AssertionFailedError(
            path
                + ": must parse without syntax errors, or needs "
                + expectedFile.getFileName()
                + " (see "
                + actual(ExpectedError.SUFFIX)
                + "), but got:\n"
                + lines(actual));
      }
      return;
    }
    List<ExpectedError> expected = ExpectedError.read(expectedFile);
    boolean ok = expected.size() == actual.size();
    for (int i = 0; ok && i < expected.size(); i++) {
      ok = expected.get(i).matches(actual.get(i));
    }
    if (!ok) {
      throw new AssertionFailedError(
          path
              + ": errors do not match "
              + expectedFile.getFileName()
              + "\nexpected:\n"
              + lines(expected)
              + "\nbut got:\n"
              + lines(actual),
          lines(expected),
          lines(actual));
    }
  }

  private void checkTokens(JsonArray tokens) throws IOException {
    Path expectedFile = expected(Expectations.TOKENS_SUFFIX);
    String text = SuiteFiles.read(expectedFile);
    JsonElement expected;
    try {
      expected = JsonParser.parseString(text);
    } catch (JsonParseException e) {
      throw new IOException(expectedFile + ": not valid JSON: " + e.getMessage(), e);
    }
    if (!tokens.equals(expected)) {
      String a = ParseView.tokensFile(tokens);
      throw new AssertionFailedError(
          SuiteFiles.mismatch(
              expectedFile, actual(Expectations.TOKENS_SUFFIX), text.strip(), a.strip()),
          text,
          a);
    }
  }

  private void compare(String suffix, List<String> actual) throws IOException {
    SuiteFiles.compare(expected(suffix), actual, actual(suffix));
  }

  private Stream<DynamicTest> carets() {
    Stream<DynamicTest> completion =
        !Files.exists(expected(Expectations.COMPLETION_SUFFIX))
            ? Stream.empty()
            : CaretTests.of(
                path,
                marker,
                "completion",
                Expectations.COMPLETION_SUFFIX,
                CompletionExpectation::read,
                (text, caret, expected, name) -> {
                  String problem = expected.problem(server.completion(path, text, caret));
                  if (problem != null) {
                    throw new AssertionFailedError(name + ": " + problem);
                  }
                });
    Stream<DynamicTest> navigation =
        !Files.exists(expected(Expectations.NAVIGATION_SUFFIX))
            ? Stream.empty()
            : CaretTests.of(
                path,
                marker,
                "navigation",
                Expectations.NAVIGATION_SUFFIX,
                NavigationExpectation::read,
                (text, caret, expected, name) -> {
                  if (expected.definition() != null) {
                    CaretTests.assertSame(
                        name + ": definition",
                        expected.definition(),
                        server.definition(path, text, caret));
                  }
                  if (expected.references() != null) {
                    CaretTests.assertSame(
                        name + ": references",
                        expected.references(),
                        server.references(path, text, caret));
                  }
                });
    return Stream.concat(completion, navigation);
  }

  private static String lines(List<?> items) {
    return items.stream().map(i -> "  " + i).collect(Collectors.joining("\n"));
  }
}
