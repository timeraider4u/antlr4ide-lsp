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

/** The pack class, service entry and test class that {@code generate} writes for a build. */
class PackFilesTest {

  private static final String LET_PACKAGE = "com.example.let";

  private static Generator.GenerateResult generate(Path dir, PackFiles files) {
    var request =
        new GenerateRequest(
            TestGrammars.let(), null, LET_PACKAGE, dir.resolve("src"), dir, false, files);
    return new Generator().generate(request);
  }

  @Test
  void writesThePackClassServiceEntryAndTestClass(@TempDir Path dir) throws Exception {
    Path service = dir.resolve("let.service");
    Path tests = dir.resolve("test");
    Generator.GenerateResult result =
        generate(dir, new PackFiles(true, service, tests, "src/test/suites/let", List.of()));
    Path packClass = dir.resolve("src/com/example/let/LetPack.java");
    Path testClass = tests.resolve("com/example/let/LetPackTest.java");
    assertEquals(List.of(packClass, service, testClass), result.packFiles());
    assertEquals("com.example.let.LetPack\n", Files.readString(service));
    String test = Files.readString(testClass);
    assertTrue(test.contains("return new LetPack();"), test);
    assertTrue(test.contains("return Path.of(\"src/test/suites/let\");"), test);
    // The generated pack class compiles with the base class.
    LanguagePack pack =
        Compiled.pack(TestGrammars.let(), LET_PACKAGE, dir.resolve("src"), "LetPack");
    assertEquals("let", pack.id());
  }

  @Test
  void theTestKitsSuitesFolderByDefault(@TempDir Path dir) throws IOException {
    Path tests = dir.resolve("test");
    generate(dir, new PackFiles(false, null, tests, null, List.of()));
    String test = Files.readString(tests.resolve("com/example/let/LetPackTest.java"));
    assertTrue(!test.contains("suitesRoot") && !test.contains("import java.nio"), test);
    assertTrue(Files.notExists(dir.resolve("src/com/example/let/LetPack.java")));
  }

  @Test
  void ownClassesReplaceTheGeneratedOnes(@TempDir Path dir) throws IOException {
    Path own = dir.resolve("own");
    Files.createDirectories(own.resolve("com/example/let"));
    Files.writeString(own.resolve("com/example/let/LetPack.java"), "// mine\n");
    Files.writeString(own.resolve("com/example/let/LetPackTest.java"), "// mine\n");
    Path service = dir.resolve("let.service");
    Generator.GenerateResult result =
        generate(dir, new PackFiles(true, service, dir.resolve("test"), null, List.of(own)));
    // The service entry names the class either way.
    assertEquals(List.of(service), result.packFiles());
  }

  @Test
  void theCommandLineTakesTheOptions(@TempDir Path dir) {
    var line =
        CommandLine.parse(
            new String[] {
              "generate",
              "--out",
              "o",
              "--pack-class",
              "--service-file",
              "s",
              "--test-out",
              "t",
              "--suites",
              "src/test/suites/x",
              "--own-sources",
              "a",
              "--own-sources",
              "b",
              "x.g4"
            });
    assertEquals(
        new PackFiles(
            true,
            Path.of("s"),
            Path.of("t"),
            "src/test/suites/x",
            List.of(Path.of("a"), Path.of("b"))),
        line.packFiles());
  }

  @Test
  void aServiceFileThatCannotBeWrittenFails(@TempDir Path dir) throws Exception {
    Path blocker = dir.resolve("blocker");
    Files.writeString(blocker, "a file, not a folder\n");
    var files = new PackFiles(true, blocker.resolve("let.service"), null, null, List.of());
    assertThrows(UncheckedIOException.class, () -> generate(dir, files));
  }

  @Test
  void noPackFilesMeansNone(@TempDir Path dir) {
    var request =
        new GenerateRequest(
            TestGrammars.let(), null, LET_PACKAGE, dir.resolve("src"), dir, false, null);
    assertEquals(PackFiles.NONE, request.packFiles());
  }
}
