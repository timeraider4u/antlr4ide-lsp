package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Guessed definitions and references, the generated navigation file and the written config file.
 */
class GuessedDefinitionsTest {

  private static final String LET_PACKAGE = "com.example.let";

  /** Let.g4 alone in a folder, so that its config file is written there. */
  private static List<Path> letIn(Path dir) throws IOException {
    Files.createDirectories(dir);
    return List.of(Files.copy(TestGrammars.let().get(0), dir.resolve("Let.g4")));
  }

  private static Generator.GenerateResult generate(List<Path> grammars, Path dir) {
    return new Generator()
        .generate(
            new GenerateRequest(
                grammars,
                LET_PACKAGE,
                dir.resolve("out"),
                null,
                List.of(),
                dir.resolve("settings")));
  }

  private static final String CONFIG =
      "{\"id\": \"let\", \"filePatterns\": [\"*.let\"], \"startRule\": \"prog\"}";

  @Test
  void writesAMissingConfigFileOnce(@TempDir Path dir) throws IOException {
    List<Path> grammars = letIn(dir.resolve("antlr"));
    Generator.GenerateResult first = generate(grammars, dir);
    Path config = dir.resolve("antlr/Let.antlr4ide.json");
    assertEquals(config, first.writtenConfig());
    assertEquals(
        """
        {
          "id": "let",
          "filePatterns": [
            "*.let"
          ],
          "startRule": "prog"
        }
        """,
        Files.readString(config));
    assertTrue(first.pack().navigationGuessed());
    assertEquals(List.of(), first.warnings());

    Files.writeString(config, Files.readString(config).replace("*.let", "*.lets"));
    Generator.GenerateResult second = generate(grammars, dir);
    assertNull(second.writtenConfig());
    assertEquals(List.of("*.lets"), second.pack().filePatterns());
  }

  @Test
  void withoutANavigationFileTheGuesses(@TempDir Path dir) throws Exception {
    Generator.GenerateResult result = generate(letIn(dir.resolve("antlr")), dir);
    GrammarModel model = TestGrammars.letModel();
    assertEquals(Suggestions.definitions(model), result.pack().definitions());
    assertEquals(Suggestions.references(model), result.pack().references());
    Path sources = dir.resolve("out/main/java");
    LanguagePack pack = Compiled.pack(TestGrammars.let(), LET_PACKAGE, sources, "LetPack");
    assertEquals(1, pack.definitions().size());
    assertEquals(2, pack.references().size());
  }

  @Test
  void theGeneratedNavigationFileHoldsTheGuesses(@TempDir Path dir) throws IOException {
    List<Path> grammars = letIn(dir);
    Files.writeString(dir.resolve("Let.antlr4ide.json"), CONFIG);
    TestGrammars.settings(
        dir, "let", "navigation.json", "{\"definitions\": [], \"references\": []}");
    Generator.GenerateResult result = generate(grammars, dir);
    assertEquals(dir.resolve("out/navigation.json"), result.navigation());
    String guesses = Files.readString(result.navigation());
    assertTrue(guesses.contains("\"rule\": \"letDecl\""), guesses);
    assertTrue(guesses.contains("\"rule\": \"varRef\""), guesses);
    // The pack's own file, even with empty lists, is used as written.
    assertFalse(result.pack().navigationGuessed());
    assertEquals(List.of(), result.pack().definitions());
  }

  @Test
  void notesGuessesThatTheNavigationFileLeavesOut(@TempDir Path dir) throws IOException {
    List<Path> grammars = letIn(dir);
    Files.writeString(dir.resolve("Let.antlr4ide.json"), CONFIG);
    Path settings =
        TestGrammars.settings(
            dir,
            "let",
            "navigation.json",
            "{\"references\": [{\"rule\": \"varRef\", \"name\": \"ID\"}]}");
    Generator.GenerateResult result = generate(grammars, dir);
    assertEquals(1, result.notes().size());
    String note = result.notes().get(0);
    assertTrue(
        note.startsWith(settings.resolve("let/navigation.json") + ": guesses that it leaves out"),
        note);
    assertTrue(note.contains("\"rule\": \"letDecl\""), note);
    assertTrue(note.contains("\"rule\": \"expr\""), note);
    assertFalse(note.contains("\"rule\": \"varRef\""), note);
  }

  @Test
  void noNoteWhenTheNavigationFileListsEveryGuess(@TempDir Path dir) throws IOException {
    List<Path> grammars = letIn(dir);
    Files.writeString(dir.resolve("Let.antlr4ide.json"), CONFIG);
    Generator.GenerateResult guessed = generate(grammars, dir);
    Path folder = Files.createDirectories(dir.resolve("settings/let"));
    Files.copy(guessed.navigation(), folder.resolve("navigation.json"));
    assertEquals(List.of(), generate(grammars, dir).notes());
  }
}
