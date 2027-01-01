package io.github.antlr4ide.lsp.testkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.testkit.sample.SamplePack;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which files are examples, how their tests are named, and the actual results they write. */
class ExamplesTest {

  @TempDir Path dir;

  private String printed(PackTestSuite suite) throws IOException {
    PrintStream out = System.out;
    var buffer = new ByteArrayOutputStream();
    System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
    try {
      var _ = suite.examples().toList();
    } finally {
      System.setOut(out);
    }
    return buffer.toString(StandardCharsets.UTF_8);
  }

  @Test
  void aMissingFolderHasNoTestsAndNoWarning() throws IOException {
    var suite = TempSuite.in(dir);
    assertEquals(List.of(), List.copyOf(suite.tests().keySet()));
    assertEquals("antlr4ide: 0 test examples for sample\n", printed(suite).replace("\r", ""));
  }

  @Test
  void examplesAreTheFilesThatMatchThePatternsAtAnyDepth() throws IOException {
    var suite = TempSuite.in(dir);
    suite.write("a.sample", "a = 1;\n");
    suite.write("a.sample.highlight", "1:1 variable a\n1:5 number 1\n");
    suite.write("deep/er/b.sample", "b = 2;\n");
    suite.write("deep/notes.txt", "not an example\n");
    suite.write("valid/.gitkeep", "");
    Files.createDirectories(suite.examples.resolve("empty"));
    assertEquals(
        List.of("a.sample/errors", "a.sample/highlight", "deep/er/b.sample/errors"),
        List.copyOf(suite.tests().keySet()));
    assertEquals("antlr4ide: 2 test examples for sample\n", printed(suite).replace("\r", ""));
  }

  @Test
  void oneExampleIsCountedInTheSingular() throws IOException {
    var suite = TempSuite.in(dir);
    suite.write("a.sample", "a = 1;\n");
    assertEquals("antlr4ide: 1 test example for sample\n", printed(suite).replace("\r", ""));
  }

  @Test
  void theFoldersAreNamedAfterThePack() {
    var suite =
        new PackTestSuite() {
          @Override
          protected LanguagePack pack() {
            return new SamplePack();
          }
        };
    assertEquals(Path.of("src", "test", "antlr4ide", "sample"), suite.suitesRoot());
    String property = System.getProperty(PackTestSuite.ACTUAL_PROPERTY);
    try {
      System.clearProperty(PackTestSuite.ACTUAL_PROPERTY);
      assertEquals(Path.of("build", "antlr4ide", "actual"), suite.actualRoot());
      System.setProperty(PackTestSuite.ACTUAL_PROPERTY, "/tmp/actual");
      assertEquals(Path.of("/tmp/actual"), suite.actualRoot());
    } finally {
      if (property == null) {
        System.clearProperty(PackTestSuite.ACTUAL_PROPERTY);
      } else {
        System.setProperty(PackTestSuite.ACTUAL_PROPERTY, property);
      }
    }
  }

  @Test
  void actualResultsAreWrittenUnderTheSamePaths() throws Throwable {
    var suite = TempSuite.in(dir);
    suite.write("ok/a.sample", "a = 1; # one\n");
    suite.write("bad/b.sample", "b = ;\n");
    suite.write("bad/b.sample.errors.json", "[{\"line\": 1, \"column\": 5}]");
    Path stale = suite.actual("gone.sample.tree");
    Files.createDirectories(stale.getParent());
    Files.writeString(stale, "file\n");
    suite.runAll();

    assertFalse(Files.exists(stale), "each run empties the pack's actual folder");
    assertEquals(
        """
        [
          {"type":"NAME","text":"a","line":1,"column":1},
          {"type":"'='","text":"=","line":1,"column":3},
          {"type":"NUMBER","text":"1","line":1,"column":5},
          {"type":"';'","text":";","line":1,"column":6},
          {"type":"COMMENT","text":"# one","line":1,"column":8,"channel":"HIDDEN"}
        ]
        """,
        Files.readString(suite.actual("ok/a.sample.tokens.json")));
    assertEquals(
        """
        file
          assignment
            NAME 'a'
            '=' '='
            NUMBER '1'
            ';' ';'
        """,
        Files.readString(suite.actual("ok/a.sample.tree")));
    assertEquals(
        "1:1 variable a\n1:5 number 1\n", Files.readString(suite.actual("ok/a.sample.highlight")));
    assertEquals("a variable 1:1\n", Files.readString(suite.actual("ok/a.sample.outline")));
    assertFalse(Files.exists(suite.actual("ok/a.sample.errors.json")), "no errors, no file");
    assertEquals(
        "[\n  {\"line\":1,\"column\":5,\"message\":\"missing NUMBER at ';'\"}\n]\n",
        Files.readString(suite.actual("bad/b.sample.errors.json")));
  }

  @Test
  void theTreeShowsTokensTheParserCouldNotPlace() throws Throwable {
    var suite = TempSuite.in(dir);
    suite.write("a.sample", "a = 1 1;\n");
    suite.write("a.sample.errors.json", "[{\"line\": 1, \"column\": 7}]");
    suite.runAll();
    String tree = Files.readString(suite.actual("a.sample.tree"));
    assertTrue(tree.contains("    error NUMBER '1'\n"), tree);
  }

  @Test
  void anEmptyExampleHasNoTokens() throws Throwable {
    var suite = TempSuite.in(dir);
    suite.write("empty.sample", "");
    suite.runAll();
    assertEquals("[]\n", Files.readString(suite.actual("empty.sample.tokens.json")));
    assertEquals("file\n", Files.readString(suite.actual("empty.sample.tree")));
  }

  @Test
  void noTestWritesIntoTheExamples() throws Throwable {
    var suite = TempSuite.in(dir);
    suite.write("a.sample", "a = 1;\n");
    suite.runAll();
    try (var files = Files.list(suite.examples)) {
      assertEquals(List.of(suite.examples.resolve("a.sample")), files.toList());
    }
  }

  @Test
  void dynamicTestsPointAtTheirFiles() throws IOException {
    var suite = TempSuite.in(dir);
    Path example = suite.write("s/a.sample", "a = 1;\n");
    DynamicNode folder = suite.examples().findFirst().orElseThrow();
    assertEquals(example.getParent().toUri(), folder.getTestSourceUri().orElseThrow());
    DynamicNode file = ((DynamicContainer) folder).getChildren().findFirst().orElseThrow();
    assertEquals(example.toUri(), file.getTestSourceUri().orElseThrow());
    DynamicNode test = ((DynamicContainer) file).getChildren().findFirst().orElseThrow();
    assertEquals(example.toUri(), test.getTestSourceUri().orElseThrow());
  }
}
