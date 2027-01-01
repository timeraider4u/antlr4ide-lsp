package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The pack class, service entry and test class that every run writes into its output folder. */
class PackFilesTest {

  private static final String LET_PACKAGE = "com.example.let";

  private static Generator.GenerateResult generate(Path dir, Path examples, List<Path> own)
      throws IOException {
    List<Path> grammars = TestGrammars.copy(dir.resolve("antlr"), TestGrammars.let());
    return new Generator()
        .generate(
            new GenerateRequest(
                TestGrammars.let(grammars),
                LET_PACKAGE,
                dir.resolve("out"),
                examples,
                own,
                TestGrammars.settings(),
                false));
  }

  @Test
  void writesThePackClassServiceEntryAndTestClass(@TempDir Path dir) throws Exception {
    Path examples = Files.createDirectories(dir.resolve("examples/let/valid"));
    Files.writeString(examples.resolve("a.let"), "let x = 1;\n");
    Generator.GenerateResult result = generate(dir, examples.getParent(), List.of());
    Path out = dir.resolve("out");
    Path packClass = out.resolve("main/java/com/example/let/LetPack.java");
    Path service = out.resolve("main/resources/" + PackFilesWriter.SERVICE_FILE);
    Path testClass = out.resolve("test/java/com/example/let/LetPackTest.java");
    assertEquals(List.of(packClass, service, testClass), result.packFiles());
    assertEquals("com.example.let.LetPack\n", Files.readString(service));
    String test = Files.readString(testClass);
    assertTrue(test.contains("return new LetPack();"), test);
    String root = examples.getParent().toString().replace('\\', '/');
    assertTrue(test.contains("return Path.of(\"" + root + "\");"), test);
    assertEquals(List.of(), result.warnings());
    LanguagePack pack =
        Compiled.pack(TestGrammars.let(), LET_PACKAGE, out.resolve("main/java"), "LetPack");
    assertEquals("let", pack.id());
  }

  @Test
  void withoutExamplesTheTestKitsFolder(@TempDir Path dir) throws IOException {
    generate(dir, null, List.of());
    String test = Files.readString(dir.resolve("out/test/java/com/example/let/LetPackTest.java"));
    assertTrue(!test.contains("suitesRoot") && !test.contains("import java.nio"), test);
  }

  @Test
  void ownClassesReplaceTheGeneratedOnes(@TempDir Path dir) throws IOException {
    Path own = dir.resolve("own");
    Files.createDirectories(own.resolve("com/example/let"));
    Files.writeString(own.resolve("com/example/let/LetPack.java"), "// mine\n");
    Files.writeString(own.resolve("com/example/let/LetPackTest.java"), "// mine\n");
    Generator.GenerateResult result = generate(dir, null, List.of(own));
    // The service entry names the class either way.
    assertEquals(
        List.of(dir.resolve("out/main/resources/" + PackFilesWriter.SERVICE_FILE)),
        result.packFiles());
  }

  @Test
  void theCommandLineTakesTheOptions() {
    var line =
        CommandLine.parse(
            new String[] {
              "generate",
              "--out",
              "o",
              "--package",
              "p",
              "--examples",
              "src/test/antlr4ide/x",
              "--own-sources",
              "a",
              "--own-sources",
              "b",
              "--language",
              "x",
              "--file-pattern",
              "*.x",
              "--file-pattern",
              "X",
              "--start-rule",
              "file",
              "--open-completion-after",
              "=",
              "x.g4"
            });
    assertEquals(Path.of("o"), line.out());
    assertEquals("p", line.packageName());
    assertEquals(Path.of("src/test/antlr4ide/x"), line.examples());
    assertEquals(List.of(Path.of("a"), Path.of("b")), line.ownSources());
    assertEquals(
        List.of(
            new Language("x", List.of(Path.of("x.g4")), List.of("*.x", "X"), "file", List.of("="))),
        line.languages());
  }

  @Test
  void aServiceFileThatCannotBeWrittenFails(@TempDir Path dir) throws Exception {
    Path resources = dir.resolve("out/main/resources");
    Files.createDirectories(resources.getParent());
    Files.writeString(resources, "a file, not a folder\n");
    assertThrows(UncheckedIOException.class, () -> generate(dir, null, List.of()));
  }
}
