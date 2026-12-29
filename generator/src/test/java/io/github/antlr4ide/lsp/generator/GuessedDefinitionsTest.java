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

/** {@code "definitions": null}, the guesses file and the config file a run writes (decision 21). */
class GuessedDefinitionsTest {

  private static final String LET_PACKAGE = "com.example.let";

  /** Let.g4 alone in a folder, so that its config file is written there. */
  private static List<Path> letIn(Path dir) throws IOException {
    Files.createDirectories(dir);
    return List.of(Files.copy(TestGrammars.let().get(0), dir.resolve("Let.g4")));
  }

  private static Generator.GenerateResult generate(List<Path> grammars, Path dir) {
    return new Generator().generate(new GenerateRequest(grammars, LET_PACKAGE, dir.resolve("out")));
  }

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
          "startRule": "prog",
          "definitions": null,
          "references": null
        }
        """,
        Files.readString(config));
    assertTrue(first.pack().definitionsGuessed());
    assertTrue(first.pack().referencesGuessed());
    assertEquals(List.of(), first.warnings());

    Files.writeString(config, Files.readString(config).replace("*.let", "*.lets"));
    Generator.GenerateResult second = generate(grammars, dir);
    assertNull(second.writtenConfig());
    assertEquals(List.of("*.lets"), second.pack().filePatterns());
  }

  @Test
  void nullUsesTheGuesses(@TempDir Path dir) throws Exception {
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
  void writesTheGuessesFile(@TempDir Path dir) throws IOException {
    List<Path> grammars = letIn(dir);
    Path config = dir.resolve("Let.antlr4ide.json");
    Files.writeString(
        config,
        "{\"id\": \"let\", \"filePatterns\": [\"*.let\"], \"startRule\": \"prog\","
            + " \"definitions\": [], \"references\": []}");
    Generator.GenerateResult result = generate(grammars, dir);
    assertEquals(dir.resolve("out/let.guesses.json"), result.guesses());
    String guesses = Files.readString(result.guesses());
    assertTrue(guesses.contains("\"rule\": \"letDecl\""), guesses);
    assertTrue(guesses.contains("\"rule\": \"varRef\""), guesses);
    // Confirmed lists, even empty ones, are used as written.
    assertFalse(result.pack().definitionsGuessed());
    assertEquals(List.of(), result.pack().definitions());
  }

  @Test
  void notesGuessesThatAConfirmedListLeavesOut(@TempDir Path dir) throws IOException {
    List<Path> grammars = letIn(dir);
    Path config = dir.resolve("Let.antlr4ide.json");
    Files.writeString(
        config,
        "{\"id\": \"let\", \"filePatterns\": [\"*.let\"], \"startRule\": \"prog\","
            + " \"definitions\": [], \"references\": [{\"rule\": \"varRef\", \"name\": \"ID\"}]}");
    Generator.GenerateResult result = generate(grammars, dir);
    assertEquals(1, result.notes().size());
    String note = result.notes().get(0);
    assertTrue(note.startsWith("Let.antlr4ide.json: guesses that its lists leave out"), note);
    assertTrue(note.contains("\"rule\": \"letDecl\""), note);
    assertTrue(note.contains("\"rule\": \"expr\""), note);
    assertFalse(note.contains("\"rule\": \"varRef\""), note);
  }

  @Test
  void aMissingKeyIsAWarning(@TempDir Path dir) throws IOException {
    List<Path> grammars = letIn(dir);
    Path config = dir.resolve("Let.antlr4ide.json");
    Files.writeString(
        config,
        "{\"id\": \"let\", \"filePatterns\": [\"*.let\"], \"startRule\": \"prog\","
            + " \"definitions\": []}");
    Generator.GenerateResult result = generate(grammars, dir);
    assertEquals(
        List.of(
            config
                + ": references: missing, so the guessed ones are used; write"
                + " \"references\": null to say so, or list them"),
        result.warnings());
    assertTrue(result.pack().referencesGuessed());
    // Guessed references are in use, so only the definition the empty list leaves out is noted.
    String note = String.join("\n", result.notes());
    assertTrue(note.contains("\"rule\": \"letDecl\""), note);
    assertFalse(note.contains("\"rule\": \"varRef\""), note);
  }
}
