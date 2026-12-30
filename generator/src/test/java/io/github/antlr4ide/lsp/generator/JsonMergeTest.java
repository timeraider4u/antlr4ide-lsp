package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonMergeTest {

  private static JsonObject json(String text) {
    return JsonParser.parseString(text).getAsJsonObject();
  }

  private static JsonObject merge(String generated, String override) {
    return JsonMerge.merge(json(generated), json(override), JsonMerge.PACKAGE_JSON_KEYS);
  }

  @Test
  void theOverrideWinsAndObjectsMerge() {
    assertEquals(
        json("{\"a\": 2, \"o\": {\"x\": 1, \"y\": 3}, \"n\": \"new\"}"),
        merge(
            "{\"a\": 1, \"o\": {\"x\": 1, \"y\": 2}}",
            "{\"a\": 2, \"o\": {\"y\": 3}, \"n\": \"new\"}"));
  }

  @Test
  void nullRemovesAKeyAndTheSchemaIsDropped() {
    assertEquals(
        json("{\"o\": {}}"),
        merge(
            "{\"a\": 1, \"o\": {\"x\": 1}}",
            "{\"$schema\": \"s\", \"a\": null, \"o\": {\"x\": null}, \"gone\": null}"));
  }

  @Test
  void listsAreReplacedUnlessMatchedByAKey() {
    assertEquals(
        json("{\"categories\": [\"Other\"], \"o\": {\"l\": [2]}}"),
        merge(
            "{\"categories\": [\"Programming Languages\"], \"o\": {\"l\": [1]}}",
            "{\"categories\": [\"Other\"], \"o\": {\"l\": [2]}}"));
    // A list in place of an object, and an object in place of a list, replace it too.
    assertEquals(
        json("{\"a\": [1], \"b\": {\"x\": 1}}"),
        merge("{\"a\": {\"x\": 1}, \"b\": [1]}", "{\"a\": [1], \"b\": {\"x\": 1}}"));
  }

  @Test
  void languagesAndCommandsAreMatched() {
    String generated =
        """
        {"contributes": {
          "languages": [{"id": "a", "aliases": ["A"], "extensions": [".a"]}, {"id": "b"}],
          "commands": [{"command": "p.restart", "title": "Restart"}]}}
        """;
    String override =
        """
        {"contributes": {
          "languages": [{"id": "a", "aliases": ["Ay"], "icon": null}, {"id": "c"}, {"x": 1}, 5],
          "commands": [{"command": "p.restart", "title": "Restart the server"}]}}
        """;
    assertEquals(
        json(
            """
            {"contributes": {
              "languages": [{"id": "a", "aliases": ["Ay"], "extensions": [".a"]}, {"id": "b"},
                            {"id": "c"}, {"x": 1}, 5],
              "commands": [{"command": "p.restart", "title": "Restart the server"}]}}
            """),
        merge(generated, override));
  }

  @Test
  void theInputsStayUnchanged() {
    JsonObject generated = json("{\"o\": {\"x\": 1}}");
    JsonObject override = json("{\"$schema\": \"s\", \"o\": {\"x\": 2}}");
    JsonMerge.merge(generated, override, Map.of());
    assertEquals(json("{\"o\": {\"x\": 1}}"), generated);
    assertEquals(json("{\"$schema\": \"s\", \"o\": {\"x\": 2}}"), override);
  }

  @Test
  void newObjectsAndListsAreAdded() {
    assertEquals(
        json(
            """
            {"o": {"x": 1}, "contributes": {"languages": [{"id": "a"}], "commands": [1, {"command": "c"}]}}
            """),
        merge(
            "{\"contributes\": {\"commands\": [1]}}",
            """
            {"o": {"x": 1}, "contributes": {"languages": [{"id": "a"}], "commands": [{"command": "c"}]}}
            """));
  }
}
