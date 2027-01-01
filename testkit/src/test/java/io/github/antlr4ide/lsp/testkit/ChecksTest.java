package io.github.antlr4ide.lsp.testkit;

import static io.github.antlr4ide.lsp.testkit.TempSuite.failure;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.core.Diagnostics;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

/** What each ending next to an example checks, and how a failure reads. */
class ChecksTest {

  @TempDir Path dir;

  private TempSuite suite;

  @BeforeEach
  void suite() {
    suite = TempSuite.in(dir);
  }

  private Executable test(String name) throws IOException {
    Map<String, Executable> tests = suite.tests();
    assertTrue(tests.containsKey(name), tests.keySet().toString());
    return tests.get(name);
  }

  @Test
  void withoutErrorsFileTheExampleMustParse() throws IOException {
    suite.write("a.sample", "a = ;\n");
    String message = failure(test("a.sample/errors"));
    assertTrue(message.contains("must parse without syntax errors, or needs a.sample.errors.json"));
    assertTrue(message.contains("1:5 missing NUMBER at ';'"), message);
    assertTrue(message.contains(suite.actual("a.sample.errors.json").toString()), message);
  }

  @Test
  void theErrorsFileNamesExactlyTheErrors() throws IOException {
    suite.write("a.sample", "a = ;\n");
    Path expected = suite.write("a.sample.errors.json", "[{\"line\": 1, \"column\": 5}]");
    assertDoesNotThrow(test("a.sample/errors"));
    Files.writeString(expected, "[{\"line\": 1, \"column\": 5, \"message\": \"NUMBER\"}]");
    assertDoesNotThrow(test("a.sample/errors"));
    Files.writeString(expected, "[{\"line\": 1, \"column\": 5, \"message\": \"other\"}]");
    assertTrue(
        failure(test("a.sample/errors")).contains("errors do not match a.sample.errors.json"));
    Files.writeString(expected, "[]");
    failure(test("a.sample/errors"));
    Files.writeString(expected, "[{\"line\": 1, \"column\": 5}, {\"line\": 2, \"column\": 1}]");
    failure(test("a.sample/errors"));
    Files.writeString(expected, "[{\"line\": 1}]");
    assertThrows(IOException.class, test("a.sample/errors"));
  }

  @Test
  void anEmptyErrorsFileMeansNoErrors() throws IOException {
    suite.write("a.sample", "a = 1;\n");
    suite.write("a.sample.errors.json", "[]");
    assertDoesNotThrow(test("a.sample/errors"));
  }

  @Test
  void onlySyntaxErrorsCount() {
    var range = new Range(new Position(0, 0), new Position(0, 1));
    assertTrue(
        ServerLevel.isSyntaxError(
            new Diagnostic(range, "e", DiagnosticSeverity.Error, Diagnostics.SOURCE)));
    assertFalse(
        ServerLevel.isSyntaxError(
            new Diagnostic(range, "w", DiagnosticSeverity.Warning, Diagnostics.SOURCE)));
    assertFalse(
        ServerLevel.isSyntaxError(new Diagnostic(range, "e", DiagnosticSeverity.Error, "other")));
  }

  @Test
  void tokensAreComparedAsJson() throws IOException {
    suite.write("a.sample", "a = 1;\n");
    Path expected =
        suite.write(
            "a.sample.tokens.json",
            """
            [ { "column": 1, "line": 1, "text": "a", "type": "NAME" },
              { "type": "'='", "text": "=", "line": 1, "column": 3 },
              { "type": "NUMBER", "text": "1", "line": 1, "column": 5 },
              { "type": "';'", "text": ";", "line": 1, "column": 6 } ]
            """);
    // Runs on its own, before the first test of the example.
    assertDoesNotThrow(test("a.sample/tokens"));
    Files.writeString(expected, "[]");
    String message = failure(test("a.sample/tokens"));
    assertTrue(message.contains("a.sample.tokens.json does not match; the actual result is in"));
    assertTrue(message.contains("\"type\":\"NAME\""), message);
    Files.writeString(expected, "[");
    assertThrows(IOException.class, test("a.sample/tokens"));
  }

  @Test
  void treeHighlightAndOutlineAreComparedByLine() throws Throwable {
    suite.write("a.sample", "a = 1;\n");
    suite.write("a.sample.tree", "file\n  assignment\n    NAME 'a'\n    '=' '='\n    NUMBER '1'\n");
    suite.write("a.sample.highlight", "1:1 variable a\n1:5 number 1\n\n");
    suite.write("a.sample.outline", "b variable 1:1\n");
    Map<String, Executable> tests = suite.tests();
    assertEquals(
        List.of("a.sample/errors", "a.sample/tree", "a.sample/highlight", "a.sample/outline"),
        List.copyOf(tests.keySet()));
    tests.get("a.sample/errors").execute();
    String tree = failure(tests.get("a.sample/tree"));
    assertTrue(tree.contains("but was:\nfile\n  assignment"), tree);
    assertTrue(tree.contains("a.sample.tree does not match"), tree);
    assertTrue(tree.endsWith("NUMBER '1'\n    ';' ';'"), tree);
    suite.write(
        "a.sample.tree",
        "file\n  assignment\n    NAME 'a'\n    '=' '='\n    NUMBER '1'\n    ';' ';'\n");
    assertDoesNotThrow(test("a.sample/tree"));
    tests.get("a.sample/highlight").execute();
    String outline = failure(tests.get("a.sample/outline"));
    assertTrue(outline.contains("a.sample.outline does not match"), outline);
    assertTrue(outline.contains(suite.actual("a.sample.outline").toString()), outline);
    assertTrue(outline.contains("expected:\nb variable 1:1\nbut was:\na variable 1:1"), outline);
  }

  @Test
  void halfTypedExamplesCheckErrorsOnlyWithAnErrorsFile() throws Throwable {
    suite.write("a.sample", "a = ‸;\n");
    suite.write("a.sample.completion.json", "[ { \"empty\": true } ]");
    assertEquals(
        List.of("a.sample/actual results", "a.sample/completion caret 1 at 1:5"),
        List.copyOf(suite.runAll().keySet()));
    // The marker is gone before parsing: the error is at the semicolon, in column 5.
    assertTrue(Files.readString(suite.actual("a.sample.errors.json")).contains("\"column\":5"));
    assertFalse(Files.readString(suite.actual("a.sample.tokens.json")).contains("‸"));

    suite.write("a.sample.errors.json", "[{\"line\": 1, \"column\": 5}]");
    assertEquals(
        List.of("a.sample/errors", "a.sample/completion caret 1 at 1:5"),
        List.copyOf(suite.runAll().keySet()));
  }

  @Test
  void caretProblems() throws IOException {
    suite.write("no-marker.sample", "a = 1;\n");
    suite.write("no-marker.sample.completion.json", "[]");
    suite.write("too-few.sample", "a ‸= ‸1;\n");
    suite.write("too-few.sample.completion.json", "[ { \"empty\": true } ]");
    Map<String, Executable> tests = suite.tests();
    assertTrue(
        failure(tests.get("no-marker.sample/completion carets")).endsWith(": no caret marker ‸"));
    assertTrue(
        failure(tests.get("too-few.sample/completion caret 2 at 1:5"))
            .endsWith("too-few.sample.completion.json: 1 entries for 2 caret markers"));
  }

  @Test
  void completionMismatch() throws IOException {
    suite.write("a.sample", "a = ‸1;\n");
    suite.write("a.sample.completion.json", "[ { \"includes\": [\"zzz\"] } ]");
    String message = failure(test("a.sample/completion caret 1 at 1:5"));
    assertTrue(message.contains("a.sample, completion caret 1 at 1:5: "), message);
  }

  @Test
  void navigationMismatch() throws IOException {
    suite.write("a.sample", "‸a = 1;\n");
    suite.write("a.sample.navigation.json", "[ { \"definition\": [\"2:1\"] } ]");
    String message = failure(test("a.sample/navigation caret 1 at 1:1"));
    assertTrue(message.contains(": definition should be [2:1] but was "), message);
    suite.write("a.sample.navigation.json", "[ { \"references\": [\"2:1\"] } ]");
    message = failure(test("a.sample/navigation caret 1 at 1:1"));
    assertTrue(message.contains(": references should be [2:1] but was [1:1]"), message);
    suite.write(
        "a.sample.navigation.json", "[ { \"definition\": [\"1:1\"], \"references\": [\"1:1\"] } ]");
    assertDoesNotThrow(test("a.sample/navigation caret 1 at 1:1"));
  }
}
