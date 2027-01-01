package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MainTest {

  /** What a run printed and returned. */
  private record Run(int status, String out, String err) {}

  private static Run run(String... args) {
    var out = new ByteArrayOutputStream();
    var err = new ByteArrayOutputStream();
    int status =
        Main.run(
            args,
            new PrintStream(out, true, StandardCharsets.UTF_8),
            new PrintStream(err, true, StandardCharsets.UTF_8));
    return new Run(
        status, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
  }

  private static String let(Path dir) throws IOException {
    return TestGrammars.copy(dir.resolve("antlr"), TestGrammars.let()).get(0).toString();
  }

  @Test
  void generate(@TempDir Path dir) throws IOException {
    Path out = dir.resolve("out");
    Run run = run("generate", "--package", "com.example.let", "--out", out.toString(), let(dir));
    assertEquals(0, run.status(), run.err());
    Path main = out.resolve("main/java/com/example/let");
    assertEquals(
        String.join(
            "\n",
            "wrote " + main.resolve("LetPackBase.java"),
            "wrote " + out.resolve("highlighting.json"),
            "wrote " + out.resolve("navigation.json"),
            "wrote " + main.resolve("LetPack.java"),
            "wrote " + out.resolve("main/resources/" + PackFilesWriter.SERVICE_FILE),
            "wrote " + out.resolve("test/java/com/example/let/LetPackTest.java"),
            ""),
        run.out().replace(System.lineSeparator(), "\n"));
  }

  @Test
  void generateWritesAMissingConfigFileButNothingInTheExamples(@TempDir Path dir)
      throws IOException {
    Path grammar = Files.copy(TestGrammars.let().get(0), dir.resolve("Let.g4"));
    Path out = dir.resolve("out");
    Path examples = dir.resolve("examples");
    Run run =
        run(
            "generate",
            "--package",
            "p",
            "--out",
            out.toString(),
            "--examples",
            examples.toString(),
            "--own-sources",
            dir.resolve("own").toString(),
            grammar.toString());
    assertEquals(0, run.status(), run.err());
    Path config = dir.resolve("Let.antlr4ide.json");
    assertTrue(run.out().startsWith("wrote " + config), run.out());
    assertFalse(Files.exists(examples), "the examples folder is the user's");
    assertTrue(
        run.out().contains("note: " + config + " holds the guesses; " + out + " holds"), run.out());
    assertEquals("", run.err().strip());
  }

  @Test
  void generatePrintsNotes(@TempDir Path dir) throws IOException {
    List<Path> grammars =
        TestGrammars.let(
            dir, "{\"id\": \"let\", \"filePatterns\": [\"*.let\"], \"startRule\": \"prog\"}");
    Path settings = TestGrammars.settings(dir, "let", "navigation.json", "{}");
    Run run =
        run(
            "generate",
            "--package",
            "p",
            "--out",
            dir.resolve("out").toString(),
            "--settings",
            settings.toString(),
            grammars.get(0).toString());
    assertEquals(0, run.status(), run.err());
    Path navigation = settings.resolve("let/navigation.json");
    assertTrue(
        run.out().contains("note: " + navigation + ": guesses that it leaves out"), run.out());
  }

  @Test
  void configProblemsFail(@TempDir Path dir) throws IOException {
    List<Path> grammars = TestGrammars.let(dir, "{\"id\": \"Let\"}");
    Run run =
        run("generate", "--package", "p", "--out", dir.toString(), grammars.get(0).toString());
    assertEquals(Main.FAILED, run.status());
    assertTrue(
        run.err().startsWith("error: Let.antlr4ide.json: id: must be lower case"), run.err());
    assertTrue(run.err().contains("error: Let.antlr4ide.json: startRule: missing"), run.err());
  }

  @Test
  void grammarWarningsArePrinted(@TempDir Path dir) throws IOException {
    Path grammar =
        Files.writeString(
            dir.resolve("Warn.g4"), "grammar Warn;\nstart : A EOF ;\nA : 'a' ;\nB : 'a' ;\n");
    Files.writeString(
        dir.resolve("Warn.antlr4ide.json"),
        "{\"id\": \"warn\", \"filePatterns\": [\"*.warn\"], \"startRule\": \"start\"}");
    Run run =
        run(
            "generate",
            "--package",
            "p",
            "--out",
            dir.resolve("out").toString(),
            grammar.toString());
    assertEquals(0, run.status(), run.err());
    assertTrue(run.err().startsWith("warning: "), run.err());
  }

  @Test
  void client(@TempDir Path dir) throws IOException {
    Path config = ClientTest.letPack(dir, "let", "[\"*.let\"]");
    Path out = dir.resolve("out");
    Path overrides = dir.resolve("overrides");
    Run run =
        run(
            "client",
            "vscode",
            "--out",
            out.toString(),
            "--overrides",
            overrides.toString(),
            "--name",
            "lets",
            "--version",
            "1.0.0",
            config.toString());
    assertEquals(0, run.status(), run.err());
    assertTrue(
        run.out().startsWith("wrote " + overrides.resolve("package.override.json") + "\n"),
        run.out());
    assertTrue(run.out().contains("wrote " + out.resolve("package.json") + "\n"), run.out());
    assertTrue(Files.readString(out.resolve("package.json")).contains("\"lets.java.home\""));
  }

  @Test
  void fileSystemErrorsAreReported(@TempDir Path dir) throws IOException {
    Path config = ClientTest.letPack(dir, "let", "[\"*.let\"]");
    // The output folder cannot be made inside a file.
    Path blocked = Files.writeString(dir.resolve("blocked"), "");
    Run run =
        run(
            "client",
            "vscode",
            "--out",
            blocked.resolve("out").toString(),
            "--overrides",
            dir.resolve("overrides").toString(),
            "--name",
            "x",
            "--version",
            "1",
            config.toString());
    assertEquals(Main.FAILED, run.status());
    assertTrue(run.err().startsWith("error: "), run.err());
  }

  @Test
  void missingGrammarFile(@TempDir Path dir) {
    Path missing = dir.resolve("Missing.g4");
    Run run = run("generate", "--out", dir.toString(), missing.toString());
    assertEquals(Main.FAILED, run.status());
    assertEquals("error: " + missing + ": no such grammar file", run.err().strip());
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "                                      | no command given",
        "build x.g4                            | unknown command build",
        "scaffold x.g4                         | unknown command scaffold",
        "generate --out o                      | no grammar files given",
        "generate x.g4                         | generate needs --out",
        "generate --out o --overrides d x.g4   | --overrides only applies to client",
        "generate --out o --version 1 x.g4     | --version only applies to client",
        "generate --out o --name n x.g4        | --name only applies to client",
        "generate --out o --dir d x.g4         | unknown option --dir",
        "client vscode c.json                  | client needs --out",
        "client vscode --out o --name n --version 1 c.json      | client needs --overrides",
        "client vscode --out o --overrides d --version 1 c.json | client needs --name",
        "client vscode --out o --overrides d --name n c.json    | client needs --version",
        "generate --out o --force x.g4         | unknown option --force",
        "generate --out o --explain x.g4       | unknown option --explain",
        "generate --out o --config c x.g4      | unknown option --config",
        "client vscode --out o --overrides d --name n --version 1 --package p c.json  | --package only applies to generate",
        "client vscode --out o --overrides d --name n --version 1 --examples e c.json | --examples only applies to generate",
        "client vscode --out o --overrides d --name n --version 1 --own-sources s c.json | --own-sources only applies to generate",
        "client vscode --out o --overrides d --name n --version 1 --settings s c.json | --settings only applies to generate",
        "client --out o vscode c.json          | client needs an editor, such as: client vscode",
        "client vscode                         | no config files given",
        "client                                | client needs an editor, such as: client vscode",
        "generate x.g4 --package               | --package needs a value",
      })
  void usageErrors(String args, String message) {
    List<String> argList = new ArrayList<>();
    if (args != null) {
      argList.addAll(List.of(args.trim().split("\\s+")));
    }
    Run run = run(argList.toArray(String[]::new));
    assertEquals(Main.USAGE, run.status());
    assertTrue(run.err().startsWith("error: " + message), run.err());
    assertTrue(run.err().contains("Usage: antlr4ide-lsp-generator"), run.err());
  }
}
