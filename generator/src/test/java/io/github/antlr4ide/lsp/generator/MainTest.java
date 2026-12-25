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

  private static String let() {
    return TestGrammars.let().get(0).toString();
  }

  @Test
  void generate(@TempDir Path dir) {
    Run run = run("generate", "--package", "com.example.let", "--out", dir.toString(), let());
    assertEquals(0, run.status(), run.err());
    Path baseClass = dir.resolve("com/example/let/LetPackBase.java");
    assertEquals(
        "wrote "
            + baseClass
            + "\nwrote "
            + dir.resolve("Let.antlr4ide.resolved.json")
            + "\nwrote "
            + dir.resolve("let.guesses.json")
            + "\n",
        run.out().replace(System.lineSeparator(), "\n"));
    assertTrue(Files.exists(baseClass));
  }

  @Test
  void generateWritesAMissingConfigFile(@TempDir Path dir) throws IOException {
    Path grammar = Files.copy(Path.of(let()), dir.resolve("Let.g4"));
    Path guesses = dir.resolve("guesses");
    Run run =
        run(
            "generate",
            "--write-config",
            "--guesses-dir",
            guesses.toString(),
            "--package",
            "p",
            "--out",
            dir.resolve("out").toString(),
            grammar.toString());
    assertEquals(0, run.status(), run.err());
    assertTrue(run.out().startsWith("wrote " + dir.resolve("Let.antlr4ide.json")), run.out());
    assertTrue(run.out().contains("wrote " + guesses.resolve("let.guesses.json")), run.out());
  }

  @Test
  void generatePrintsNotes(@TempDir Path dir) throws IOException {
    Path config =
        Files.writeString(
            dir.resolve("Let.antlr4ide.json"),
            "{\"id\": \"let\", \"filePatterns\": [\"*.let\"], \"startRule\": \"prog\","
                + " \"definitions\": [], \"references\": []}");
    Run run =
        run(
            "generate",
            "--config",
            config.toString(),
            "--package",
            "p",
            "--out",
            dir.resolve("out").toString(),
            let());
    assertEquals(0, run.status(), run.err());
    assertTrue(run.out().contains("note: Let.antlr4ide.json: guesses that its lists"), run.out());
  }

  @Test
  void generateExplain(@TempDir Path dir) {
    Run run = run("generate", "--explain", "--package", "p", "--out", dir.toString(), let());
    assertEquals(0, run.status(), run.err());
    assertTrue(run.out().contains("Resolved config, guesses included:"), run.out());
  }

  @Test
  void configProblemsFail(@TempDir Path dir) throws IOException {
    Path config = Files.writeString(dir.resolve("bad.json"), "{\"id\": \"Let\"}");
    Run run =
        run(
            "generate",
            "--config",
            config.toString(),
            "--package",
            "p",
            "--out",
            dir.toString(),
            let());
    assertEquals(Main.FAILED, run.status());
    assertTrue(run.err().startsWith("error: bad.json: id: must be lower case"), run.err());
    assertTrue(run.err().contains("error: bad.json: startRule: missing"), run.err());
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
  void scaffold(@TempDir Path dir) {
    Run run =
        run("scaffold", "--dir", dir.toString(), "--package", "com.example.let", "--bundle", let());
    assertEquals(0, run.status(), run.err());
    assertTrue(run.out().contains("wrote " + dir.resolve("build.gradle.kts")), run.out());
    assertTrue(run.out().contains("Guessed definitions"), run.out());
    Run again = run("scaffold", "--dir", dir.toString(), "--package", "com.example.let", let());
    assertTrue(again.out().contains("skipped " + dir.resolve("build.gradle.kts")), again.out());
    Run forced =
        run("scaffold", "--dir", dir.toString(), "--package", "com.example.let", "--force", let());
    assertTrue(forced.out().contains("wrote " + dir.resolve("build.gradle.kts")), forced.out());
  }

  @Test
  void scaffoldWithClient(@TempDir Path dir) {
    Run run =
        run(
            "scaffold",
            "--dir",
            dir.toString(),
            "--package",
            "com.example.let",
            "--client",
            "vscode",
            let());
    assertEquals(0, run.status(), run.err());
    assertTrue(run.out().contains("wrote " + dir.resolve("vscode/package.json")), run.out());
    assertTrue(run.out().contains("add include(\"vscode\")"), run.out());
    Run unknown =
        run("scaffold", "--dir", dir.toString(), "--package", "p", "--client", "emacs", let());
    assertEquals(Main.FAILED, unknown.status());
    assertEquals(
        "error: no client template for emacs; there is one for [vscode]", unknown.err().strip());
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
        "                                     | no command given",
        "build x.g4                           | unknown command build",
        "generate --out o                     | no grammar files given",
        "generate x.g4                        | generate needs --out",
        "generate --out o --force x.g4        | --dir and --force do not apply to generate",
        "generate --out o --dir d x.g4        | --dir and --force do not apply to generate",
        "generate --out o --lib l x.g4        | --lib only applies to scaffold",
        "scaffold --explain x.g4              | --explain only applies to generate",
        "scaffold --write-config x.g4         | --write-config only applies to generate",
        "scaffold --guesses-dir g x.g4        | --guesses-dir only applies to generate",
        "scaffold --pack-class x.g4           | --pack-class only applies to generate",
        "scaffold --service-file f x.g4       | --service-file only applies to generate",
        "scaffold --test-out t x.g4           | --test-out only applies to generate",
        "scaffold --suites s x.g4             | --suites only applies to generate",
        "scaffold --own-sources s x.g4        | --own-sources only applies to generate",
        "scaffold --out o x.g4                | --out only applies to generate",
        "scaffold --name n x.g4               | --name only applies to client",
        "client vscode --no-build-file c.json | --no-build-file only applies to scaffold",
        "client --dir d vscode c.json         | client needs an editor, such as: client vscode",
        "client vscode --prefix p --bundle c  | --bundle only applies to scaffold",
        "client vscode --client vscode c.json | --client only applies to scaffold",
        "client vscode --package p c.json     | --config and --package do not apply to client",
        "client vscode                        | no config files given",
        "client                               | client needs an editor, such as: client vscode",
        "scaffold --verbose x.g4              | unknown option --verbose",
        "scaffold x.g4 --package              | --package needs a value",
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
