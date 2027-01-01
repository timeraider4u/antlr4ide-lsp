package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigReaderTest {

  private static PackConfig parse(String json) {
    return new ConfigReader().parse("X.antlr4ide.json", json);
  }

  private static List<String> problems(String json) {
    return assertThrows(GeneratorException.class, () -> parse(json)).problems();
  }

  @Test
  void readsTheTestConfig() {
    PackConfig config = new ConfigReader().read(TestGrammars.resource("let/Let.antlr4ide.json"));
    assertEquals("let", config.id());
    assertEquals(List.of("*.let"), config.filePatterns());
    assertEquals("prog", config.startRule());
    assertEquals(List.of("="), config.completionTriggerCharacters());
  }

  @Test
  void onlyRequiredValues() {
    PackConfig config = parse("{\"id\": \"x\"}");
    assertEquals("x", config.id());
    assertNull(config.filePatterns());
    assertNull(config.startRule());
    assertEquals(List.of(), config.completionTriggerCharacters());
  }

  @Test
  void unknownKeys() {
    assertEquals(
        List.of(
            "X.antlr4ide.json: highlights: unknown key; expected one of"
                + " [completionTriggerCharacters, filePatterns, id, startRule]",
            "X.antlr4ide.json: startrule: unknown key; expected one of"
                + " [completionTriggerCharacters, filePatterns, id, startRule]"),
        problems("{\"highlights\": {}, \"startrule\": \"a\"}"));
  }

  @Test
  void wrongTypes() {
    assertEquals(
        List.of(
            "X.antlr4ide.json: id: must be a string",
            "X.antlr4ide.json: filePatterns: must be an array of strings",
            "X.antlr4ide.json: completionTriggerCharacters[1]: must be a string"),
        problems(
            "{\"id\": 1, \"filePatterns\": \"*.x\", \"completionTriggerCharacters\": [\"=\", 2]}"));
  }

  @Test
  void wrongShapes() {
    assertEquals(List.of("X.antlr4ide.json: must be a JSON object"), problems("[]"));
    assertTrue(problems("{").get(0).startsWith("X.antlr4ide.json: not valid JSON"));
  }

  @Test
  void nullsReadAsAbsent() {
    PackConfig config = parse("{\"id\": null, \"filePatterns\": null}");
    assertNull(config.id());
    assertNull(config.filePatterns());
  }

  @Test
  void missingFile(@TempDir Path dir) {
    Path file = dir.resolve("X.antlr4ide.json");
    var e = assertThrows(GeneratorException.class, () -> new ConfigReader().read(file));
    assertEquals(
        List.of(file + ": no config file; the next build writes one with the guesses"),
        e.problems());
  }
}
