package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.generator.PackConfig.DefinitionConfig;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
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
    assertEquals(Map.of("'print'", "function", "'='", "none"), config.highlights());
    assertEquals(
        List.of(new DefinitionConfig("letDecl", List.of("ID"), "variable", null, false)),
        config.definitions());
    assertEquals(List.of("variable"), config.references().get(0).to());
    assertEquals(List.of(), config.references().get(1).to());
  }

  @Test
  void onlyRequiredValues() {
    PackConfig config = parse("{\"id\": \"x\"}");
    assertEquals("x", config.id());
    assertNull(config.filePatterns());
    assertNull(config.startRule());
    assertTrue(config.highlights().isEmpty());
    assertNull(config.definitions());
    assertNull(config.references());
    assertEquals(
        List.of(
            "X.antlr4ide.json: definitions: missing, so the guessed ones are used; write"
                + " \"definitions\": null to say so, or list them",
            "X.antlr4ide.json: references: missing, so the guessed ones are used; write"
                + " \"references\": null to say so, or list them"),
        config.warnings());
  }

  @Test
  void nullDefinitionsAndReferencesMeanTheGuessedOnes() {
    PackConfig config = parse("{\"definitions\": null, \"references\": null}");
    assertNull(config.definitions());
    assertNull(config.references());
    assertEquals(List.of(), config.warnings());
  }

  @Test
  void emptyListsAreKept() {
    PackConfig config = parse("{\"definitions\": [], \"references\": []}");
    assertEquals(List.of(), config.definitions());
    assertEquals(List.of(), config.references());
    assertEquals(List.of(), config.warnings());
  }

  @Test
  void nameAsArrayAndEach() {
    PackConfig config =
        parse(
            "{\"definitions\": [{\"rule\": \"r\", \"name\": [\"A\", \"B\"], \"kind\": \"class\","
                + " \"each\": true, \"namePattern\": \"x(y)\"}]}");
    DefinitionConfig definition = config.definitions().get(0);
    assertEquals(List.of("A", "B"), definition.names());
    assertTrue(definition.each());
    assertEquals("x(y)", definition.namePattern());
    assertFalse(
        parse("{\"references\": [{\"rule\": \"r\", \"name\": \"A\"}]}").references().get(0).each());
  }

  @Test
  void unknownKeys() {
    assertEquals(
        List.of(
            "X.antlr4ide.json: startrule: unknown key; expected one of [completionTriggerCharacters,"
                + " definitions, filePatterns, highlights, id, references, startRule]",
            "X.antlr4ide.json: definitions[0].nam: unknown key; expected one of [each, kind, name,"
                + " namePattern, rule]",
            "X.antlr4ide.json: references[0].kind: unknown key; expected one of [each, name, rule,"
                + " to]"),
        problems(
            "{\"startrule\": \"a\", \"definitions\": [{\"nam\": \"A\"}],"
                + " \"references\": [{\"kind\": \"x\"}]}"));
  }

  @Test
  void wrongTypes() {
    assertEquals(
        List.of(
            "X.antlr4ide.json: id: must be a string",
            "X.antlr4ide.json: filePatterns: must be an array of strings",
            "X.antlr4ide.json: completionTriggerCharacters[1]: must be a string",
            "X.antlr4ide.json: highlights.A: must be a string",
            "X.antlr4ide.json: definitions[0].name: must be a string or an array of strings",
            "X.antlr4ide.json: definitions[0].each: must be true or false",
            "X.antlr4ide.json: references: must be an array of objects"),
        problems(
            "{\"id\": 1, \"filePatterns\": \"*.x\", \"completionTriggerCharacters\": [\"=\", 2],"
                + " \"highlights\": {\"A\": 1}, \"definitions\": [{\"name\": 1, \"each\": \"yes\"}],"
                + " \"references\": {}}"));
  }

  @Test
  void wrongShapes() {
    assertEquals(List.of("X.antlr4ide.json: must be a JSON object"), problems("[]"));
    assertEquals(
        List.of("X.antlr4ide.json: highlights: must be an object"),
        problems("{\"highlights\": []}"));
    assertEquals(
        List.of("X.antlr4ide.json: definitions[0]: must be an object"),
        problems("{\"definitions\": [\"r\"]}"));
    assertTrue(problems("{").get(0).startsWith("X.antlr4ide.json: not valid JSON"));
  }

  @Test
  void nullsReadAsAbsent() {
    PackConfig config = parse("{\"id\": null, \"highlights\": null, \"definitions\": null}");
    assertNull(config.id());
    assertTrue(config.highlights().isEmpty());
  }

  @Test
  void missingFile(@TempDir Path dir) {
    Path file = dir.resolve("X.antlr4ide.json");
    var e = assertThrows(GeneratorException.class, () -> new ConfigReader().read(file));
    assertEquals(
        List.of(file + ": no config file; scaffold, or generate --write-config, writes one"),
        e.problems());
  }
}
