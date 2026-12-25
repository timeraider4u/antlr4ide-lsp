package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScaffoldTest {

  private static Generator.ScaffoldResult scaffold(
      List<Path> grammars,
      Path dir,
      String packageName,
      List<Path> libs,
      boolean bundle,
      boolean force) {
    return new Generator()
        .scaffold(new ScaffoldRequest(grammars, dir, packageName, libs, bundle, force));
  }

  @Test
  void writesAProject(@TempDir Path dir) throws IOException {
    Generator.ScaffoldResult result =
        scaffold(TestGrammars.calc(), dir, null, List.of(), false, false);
    List<String> expected =
        List.of(
            "src/main/antlr/CalcParser.g4",
            "src/main/antlr/CalcLexer.g4",
            "src/main/antlr/Calc.antlr4ide.json",
            "src/main/java/com/example/calc/CalcPack.java",
            "src/main/resources/META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack",
            "build.gradle.kts",
            "src/test/java/com/example/calc/CalcPackTest.java",
            "src/test/suites/calc/valid/.gitkeep");
    assertEquals(expected.stream().map(f -> "wrote " + dir.resolve(f)).toList(), result.report());
    assertEquals(
        """
        {
          "id": "calc",
          "filePatterns": [
            "*.calc"
          ],
          "startRule": "sums",
          "definitions": null,
          "references": null
        }
        """,
        read(dir, "src/main/antlr/Calc.antlr4ide.json"));
    assertTrue(
        read(dir, "src/main/java/com/example/calc/CalcPack.java")
            .contains("public final class CalcPack extends CalcPackBase {}"));
    assertEquals(
        "com.example.calc.CalcPack\n",
        read(
            dir, "src/main/resources/META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack"));
    String build = read(dir, "build.gradle.kts");
    // The grammar's @header sets the package, so neither ANTLR nor the generator is told.
    assertTrue(
        build.contains(
            "    id(\"io.github.antlr4ide.pack\") version \""
                + Templates.versions().getProperty("version")
                + "\"\n"),
        build);
    // Nothing to set: no antlr4ide block.
    assertFalse(build.contains("antlr4ide {"), build);
    assertTrue(
        read(dir, "src/test/java/com/example/calc/CalcPackTest.java").contains("new CalcPack()"));
  }

  @Test
  void packageAndLibsAndBundle(@TempDir Path dir) throws IOException {
    Path lib = Files.writeString(dir.resolve("LetBase.java"), "// a lexer superclass\n");
    Path project = dir.resolve("let-pack");
    scaffold(TestGrammars.let(), project, "com.example.let", List.of(lib), true, false);
    assertEquals(
        "// a lexer superclass\n", read(project, "src/main/java/com/example/let/LetBase.java"));
    String build = read(project, "build.gradle.kts");
    assertTrue(build.contains("    packageName = \"com.example.let\"\n"), build);
    assertTrue(build.contains("    server = true\n"), build);
  }

  @Test
  void keepsFilesUnlessForced(@TempDir Path dir) throws IOException {
    scaffold(TestGrammars.calc(), dir, null, List.of(), false, false);
    Path config = dir.resolve("src/main/antlr/Calc.antlr4ide.json");
    Files.writeString(config, "{\"edited\": true}");
    Generator.ScaffoldResult again =
        scaffold(TestGrammars.calc(), dir, null, List.of(), false, false);
    assertTrue(
        again.report().contains("skipped " + config + " (it exists; --force overwrites it)"),
        again.report().toString());
    assertEquals("{\"edited\": true}", Files.readString(config));
    scaffold(TestGrammars.calc(), dir, null, List.of(), false, true);
    assertTrue(Files.readString(config).contains("\"id\": \"calc\""));
  }

  @Test
  void grammarsAlreadyInPlaceAreNotCopied(@TempDir Path dir) throws IOException {
    scaffold(TestGrammars.calc(), dir, null, List.of(), false, false);
    List<Path> inPlace =
        List.of(
            dir.resolve("src/main/antlr/CalcParser.g4"),
            dir.resolve("src/main/antlr/CalcLexer.g4"));
    Generator.ScaffoldResult again = scaffold(inPlace, dir, null, List.of(), false, true);
    assertTrue(
        again.report().stream().noneMatch(line -> line.contains(".g4")), again.report().toString());
  }

  @Test
  void printsSuggestions(@TempDir Path dir) {
    Generator.ScaffoldResult result =
        scaffold(TestGrammars.let(), dir, "com.example.let", List.of(), false, false);
    assertTrue(result.suggestions().contains("\"rule\": \"letDecl\""), result.suggestions());
  }

  private static String read(Path dir, String file) throws IOException {
    return Files.readString(dir.resolve(file));
  }

  @Test
  void projectFolderThatIsAFileFails(@TempDir Path dir) throws IOException {
    Path file = Files.writeString(dir.resolve("not-a-folder"), "");
    assertThrows(
        UncheckedIOException.class,
        () -> scaffold(TestGrammars.let(), file, "com.example.let", List.of(), false, false));
  }

  @Test
  void noBuildFileWhenThePluginRunsTheScaffold(@TempDir Path dir) throws IOException {
    var request =
        new ScaffoldRequest(
            TestGrammars.calc(), dir, null, List.of(), false, false, List.of(), false);
    List<String> report = new Generator().scaffold(request).report();
    assertFalse(Files.exists(dir.resolve("build.gradle.kts")));
    assertTrue(
        report.stream().noneMatch(line -> line.contains("build.gradle.kts")), report.toString());
    assertTrue(Files.exists(dir.resolve("src/main/antlr/Calc.antlr4ide.json")));
    assertTrue(Files.exists(dir.resolve("src/test/suites/calc/valid/.gitkeep")));
  }

  @Test
  void noEmptySuiteWhenThePackHasSuites(@TempDir Path dir) throws IOException {
    Files.createDirectories(dir.resolve("src/test/suites/basic/valid"));
    scaffold(TestGrammars.calc(), dir, null, List.of(), false, false);
    assertFalse(Files.exists(dir.resolve("src/test/suites/calc")));
  }
}
