package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
            "wrote " + out.resolve("Let.antlr4ide.resolved.json"),
            "wrote " + out.resolve("let.guesses.json"),
            "wrote " + main.resolve("LetPack.java"),
            "wrote " + out.resolve("main/resources/" + PackFilesWriter.SERVICE_FILE),
            "wrote " + out.resolve("test/java/com/example/let/LetPackTest.java"),
            ""),
        run.out().replace(System.lineSeparator(), "\n"));
  }

  @Test
  void generateWritesAMissingConfigFileAndTheExamplesFolder(@TempDir Path dir) throws IOException {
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
    assertTrue(run.out().contains("wrote " + examples.resolve("valid/.gitkeep")), run.out());
    assertTrue(
        run.out().contains("note: " + config + " holds the guesses; " + out + " holds"), run.out());
    assertEquals(
        "warning: " + examples + ": no test examples yet; add files to valid/ and invalid/",
        run.err().strip());
  }

  @Test
  void generatePrintsNotes(@TempDir Path dir) throws IOException {
    List<Path> grammars =
        TestGrammars.let(
            dir,
            "{\"id\": \"let\", \"filePatterns\": [\"*.let\"], \"startRule\": \"prog\","
                + " \"definitions\": [], \"references\": []}");
    Run run =
        run(
            "generate",
            "--package",
            "p",
            "--out",
            dir.resolve("out").toString(),
            grammars.get(0).toString());
    assertEquals(0, run.status(), run.err());
    assertTrue(run.out().contains("note: Let.antlr4ide.json: guesses that its lists"), run.out());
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
    Path client = dir.resolve("client");
    Run run =
        run("client", "vscode", "--dir", client.toString(), "--prefix", "lets", config.toString());
    assertEquals(0, run.status(), run.err());
    assertTrue(run.out().startsWith("wrote " + client.resolve("package.json") + "\n"), run.out());
    assertTrue(Files.readString(client.resolve("src/extension.ts")).contains("prefix: \"lets\""));
  }

  @Test
  void fileSystemErrorsAreReported(@TempDir Path dir) throws IOException {
    Path config = ClientTest.letPack(dir, "let", "[\"*.let\"]");
    // The client folder cannot be made inside a file.
    Path blocked = Files.writeString(dir.resolve("blocked"), "");
    Run run =
        run("client", "vscode", "--dir", blocked.resolve("client").toString(), config.toString());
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
        "generate --out o --dir d x.g4         | --dir only applies to client",
        "generate --out o --prefix p x.g4      | --prefix only applies to client",
        "generate --out o --name n x.g4        | --name only applies to client",
        "client vscode c.json                  | client needs --dir",
        "generate --out o --force x.g4         | unknown option --force",
        "generate --out o --explain x.g4       | unknown option --explain",
        "generate --out o --config c x.g4      | unknown option --config",
        "client vscode --dir d --out o c.json  | --out only applies to generate",
        "client vscode --dir d --package p c.json      | --package only applies to generate",
        "client vscode --dir d --examples e c.json     | --examples only applies to generate",
        "client vscode --dir d --own-sources s c.json  | --own-sources only applies to generate",
        "client --dir d vscode c.json          | client needs an editor, such as: client vscode",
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
