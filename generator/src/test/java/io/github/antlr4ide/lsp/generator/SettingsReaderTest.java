package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.generator.PackSettings.DefinitionConfig;
import io.github.antlr4ide.lsp.generator.PackSettings.Navigation;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsReaderTest {

  private static final SettingsReader READER = new SettingsReader();

  private static Navigation navigation(String json) {
    return READER.parseNavigation("navigation.json", json);
  }

  private static List<String> navigationProblems(String json) {
    return assertThrows(GeneratorException.class, () -> navigation(json)).problems();
  }

  private static List<String> highlightingProblems(String json) {
    return assertThrows(
            GeneratorException.class, () -> READER.parseHighlighting("highlighting.json", json))
        .problems();
  }

  @Test
  void readsTheTestSettings() {
    Path folder = TestGrammars.resource("settings/let");
    PackSettings settings = READER.read(folder);
    assertEquals(folder.resolve("highlighting.json").toString(), settings.highlighting().source());
    assertEquals("function", settings.highlighting().highlights().get("'print'"));
    assertEquals(
        List.of("'let'", "'delete'", "'print'", "ID", "NUMBER", "STRING", "LINE_COMMENT"),
        List.copyOf(settings.highlighting().highlights().keySet()));
    Navigation navigation = settings.navigation();
    assertEquals(folder.resolve("navigation.json").toString(), navigation.source());
    assertEquals(
        List.of(new DefinitionConfig("letDecl", List.of("ID"), "variable", null, false)),
        navigation.definitions());
    assertEquals(List.of("variable"), navigation.references().get(0).to());
    assertEquals(List.of(), navigation.references().get(1).to());
  }

  @Test
  void aMissingFileIsLeftToTheGuesses(@TempDir Path dir) throws IOException {
    assertSame(PackSettings.NONE, READER.read(null));
    assertEquals(PackSettings.NONE, READER.read(dir.resolve("none")));
    Files.writeString(dir.resolve("navigation.json"), "{}");
    PackSettings settings = READER.read(dir);
    assertNull(settings.highlighting());
    assertEquals(List.of(), settings.navigation().definitions());
    assertEquals(List.of(), settings.navigation().references());
  }

  @Test
  void nameAsArrayAndEach() {
    Navigation navigation =
        navigation(
            "{\"definitions\": [{\"rule\": \"r\", \"name\": [\"A\", \"B\"], \"kind\": \"class\","
                + " \"each\": true, \"namePattern\": \"x(y)\"}],"
                + " \"references\": [{\"rule\": \"r\", \"name\": \"A\"}]}");
    DefinitionConfig definition = navigation.definitions().get(0);
    assertEquals(List.of("A", "B"), definition.names());
    assertTrue(definition.each());
    assertEquals("x(y)", definition.namePattern());
    assertFalse(navigation.references().get(0).each());
  }

  @Test
  void unknownKeys() {
    assertEquals(
        List.of(
            "navigation.json: definition: unknown key; expected one of [definitions, references]",
            "navigation.json: definitions[0].nam: unknown key; expected one of [each, kind, name,"
                + " namePattern, rule]",
            "navigation.json: references[0].kind: unknown key; expected one of [each, name, rule,"
                + " to]"),
        navigationProblems(
            "{\"definition\": [], \"definitions\": [{\"nam\": \"A\"}],"
                + " \"references\": [{\"kind\": \"x\"}]}"));
  }

  @Test
  void wrongTypes() {
    assertEquals(
        List.of(
            "navigation.json: definitions[0].name: must be a string or an array of strings",
            "navigation.json: definitions[0].each: must be true or false",
            "navigation.json: references: must be an array of objects"),
        navigationProblems(
            "{\"definitions\": [{\"name\": 1, \"each\": \"yes\"}], \"references\": {}}"));
    assertEquals(
        List.of("navigation.json: definitions[0]: must be an object"),
        navigationProblems("{\"definitions\": [\"r\"]}"));
    assertEquals(
        List.of("highlighting.json: A: must be a string"), highlightingProblems("{\"A\": 1}"));
  }

  @Test
  void wrongShapes() {
    assertEquals(List.of("highlighting.json: must be a JSON object"), highlightingProblems("[]"));
    assertEquals(List.of("navigation.json: must be a JSON object"), navigationProblems("1"));
    assertTrue(navigationProblems("{").get(0).startsWith("navigation.json: not valid JSON"));
  }

  @Test
  void anUnreadableFile(@TempDir Path dir) throws IOException {
    Files.createDirectories(dir.resolve("highlighting.json"));
    assertThrows(UncheckedIOException.class, () -> READER.read(dir));
  }

  @Test
  void aNullHighlightIsLeftOut() {
    var highlighting = READER.parseHighlighting("highlighting.json", "{\"A\": null}");
    assertTrue(highlighting.highlights().isEmpty());
  }
}
