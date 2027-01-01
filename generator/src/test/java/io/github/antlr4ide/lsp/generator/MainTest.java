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
    Run run =
        run(
            "generate",
            "--package",
            "com.example.let",
            "--out",
            out.toString(),
            "--language",
            "let",
            "--file-pattern",
            "*.let",
            let(dir));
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
  void generateWithVscode(@TempDir Path dir) throws IOException {
    Path out = dir.resolve("out");
    Run run =
        run(
            "generate",
            "--package",
            "p",
            "--out",
            out.toString(),
            "--vscode",
            "--language",
            "let",
            "--file-pattern",
            "*.let",
            let(dir));
    assertEquals(0, run.status(), run.err());
    Path configuration = out.resolve("vscode/language-configuration.json");
    assertTrue(run.out().contains("wrote " + configuration + "\n"), run.out());
    assertTrue(Files.readString(configuration).contains("\"lineComment\": \"//\""));
  }

  @Test
  void generateWritesNothingNextToTheGrammarOrInTheExamples(@TempDir Path dir) throws IOException {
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
            "--language",
            "let",
            "--file-pattern",
            "*.let",
            grammar.toString());
    assertEquals(0, run.status(), run.err());
    try (var files = Files.list(dir)) {
      assertEquals(
          List.of("Let.g4", "out"), files.map(f -> f.getFileName().toString()).sorted().toList());
    }
    assertFalse(Files.exists(examples), "the examples folder is the user's");
    assertFalse(run.out().contains("note: "), run.out());
    assertEquals("", run.err().strip());
  }

  @Test
  void generatePrintsNotes(@TempDir Path dir) throws IOException {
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
            "--language",
            "let",
            "--file-pattern",
            "*.let",
            let(dir));
    assertEquals(0, run.status(), run.err());
    Path navigation = settings.resolve("let/navigation.json");
    assertTrue(
        run.out().contains("note: " + navigation + ": guesses that it leaves out"), run.out());
  }

  @Test
  void entryProblemsFail(@TempDir Path dir) throws IOException {
    Run run =
        run(
            "generate",
            "--package",
            "p",
            "--out",
            dir.resolve("out").toString(),
            "--language",
            "Let",
            "--start-rule",
            "program",
            let(dir));
    assertEquals(Main.FAILED, run.status());
    assertTrue(
        run.err().startsWith("error: antlr4ide.languages.Let: name: must be lower case"),
        run.err());
    assertTrue(
        run.err().contains("error: antlr4ide.languages.Let: filePatterns: missing"), run.err());
    assertTrue(
        run.err().contains("error: antlr4ide.languages.Let: startRule: no parser rule program"),
        run.err());
  }

  @Test
  void grammarWarningsArePrinted(@TempDir Path dir) throws IOException {
    Path grammar =
        Files.writeString(
            dir.resolve("Warn.g4"), "grammar Warn;\nstart : A EOF ;\nA : 'a' ;\nB : 'a' ;\n");
    Run run =
        run(
            "generate",
            "--package",
            "p",
            "--out",
            dir.resolve("out").toString(),
            "--language",
            "warn",
            "--file-pattern",
            "*.warn",
            grammar.toString());
    assertEquals(0, run.status(), run.err());
    assertTrue(run.err().startsWith("warning: "), run.err());
  }

  @Test
  void client(@TempDir Path dir) throws IOException {
    Path out = dir.resolve("out");
    Path settings = dir.resolve("settings");
    Path icon = Files.writeString(dir.resolve("logo.png"), "png");
    Run run =
        run(
            "client",
            "vscode",
            "--out",
            out.toString(),
            "--settings",
            settings.toString(),
            "--name",
            "lets",
            "--version",
            "1.0.0",
            "--publisher",
            "me",
            "--display-name",
            "Lets",
            "--icon",
            icon.toString(),
            "--language",
            "let",
            "--file-pattern",
            "*.let",
            let(dir),
            "--language",
            "other",
            "--file-pattern",
            "*.other",
            let(dir.resolve("other")));
    assertEquals(0, run.status(), run.err());
    assertTrue(run.out().startsWith("wrote " + out.resolve("package.json") + "\n"), run.out());
    assertFalse(Files.exists(settings));
    assertFalse(run.out().contains("warning: "), run.out());
    String packageJson = Files.readString(out.resolve("package.json"));
    assertTrue(packageJson.contains("\"lets.java.home\""), packageJson);
    assertTrue(packageJson.contains("\"publisher\": \"me\""), packageJson);
    assertTrue(packageJson.contains("\"displayName\": \"Lets\""), packageJson);
    assertEquals("png", Files.readString(out.resolve("icon.png")));
  }

  @Test
  void fileSystemErrorsAreReported(@TempDir Path dir) throws IOException {
    // The output folder cannot be made inside a file.
    Path blocked = Files.writeString(dir.resolve("blocked"), "");
    Run run =
        run(
            "client",
            "vscode",
            "--out",
            blocked.resolve("out").toString(),
            "--name",
            "x",
            "--version",
            "1",
            "--language",
            "let",
            "--file-pattern",
            "*.let",
            let(dir));
    assertEquals(Main.FAILED, run.status());
    assertTrue(run.err().startsWith("error: "), run.err());
  }

  @Test
  void missingGrammarFile(@TempDir Path dir) {
    Path missing = dir.resolve("Missing.g4");
    Run run = run("generate", "--out", dir.toString(), "--language", "x", missing.toString());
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
        "generate --out o                      | no --language given",
        "generate --out o x.g4                 | x.g4 needs a --language before it",
        "generate --out o --file-pattern *.x   | --file-pattern needs a --language before it",
        "generate --out o --start-rule r       | --start-rule needs a --language before it",
        "generate --out o --open-completion-after = | --open-completion-after needs a --language before it",
        "generate --out o --language x         | --language x: no grammar files given",
        "generate --out o --language x x.g4 --language y y.g4 | generate takes one --language",
        "generate --language x x.g4            | generate needs --out",
        "generate --out o --overrides d --language x x.g4 | unknown option --overrides",
        "generate --out o --publisher p --language x x.g4 | --publisher only applies to client",
        "generate --out o --display-name n --language x x.g4 | --display-name only applies to client",
        "generate --out o --icon i --language x x.g4      | --icon only applies to client",
        "generate --out o --version 1 --language x x.g4   | --version only applies to client",
        "generate --out o --name n --language x x.g4      | --name only applies to client",
        "generate --out o --dir d x.g4         | unknown option --dir",
        "client vscode --language x x.g4       | client needs --out",
        "client vscode --out o --version 1 --language x x.g4 | client needs --name",
        "client vscode --out o --name n --language x x.g4    | client needs --version",
        "generate --out o --force x.g4         | unknown option --force",
        "generate --out o --config c x.g4      | unknown option --config",
        "client vscode --out o --name n --version 1 --package p --language x x.g4  | --package only applies to generate",
        "client vscode --out o --name n --version 1 --examples e --language x x.g4 | --examples only applies to generate",
        "client vscode --out o --name n --version 1 --own-sources s --language x x.g4 | --own-sources only applies to generate",
        "client vscode --out o --name n --version 1 --vscode --language x x.g4 | --vscode only applies to generate",
        "client --out o vscode x.g4            | client needs an editor, such as: client vscode",
        "client vscode                         | no --language given",
        "client                                | client needs an editor, such as: client vscode",
        "generate --language x x.g4 --package  | --package needs a value",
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
