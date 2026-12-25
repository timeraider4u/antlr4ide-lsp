package io.github.antlr4ide.lsp.generator;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.antlr4ide.lsp.generator.PackConfig.DefinitionConfig;
import io.github.antlr4ide.lsp.generator.PackConfig.ReferenceConfig;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads a {@code <Name>.antlr4ide.json} file. Unknown keys and wrong types are errors, so that a
 * typo never goes unnoticed; every problem is reported at once. {@code "definitions": null} and
 * {@code "references": null} mean the guessed ones; a missing key means the same, with a warning.
 */
public final class ConfigReader {

  private static final Set<String> TOP_KEYS =
      Set.of(
          "id",
          "filePatterns",
          "startRule",
          "completionTriggerCharacters",
          "highlights",
          "definitions",
          "references");
  private static final Set<String> DEFINITION_KEYS =
      Set.of("rule", "name", "kind", "namePattern", "each");
  private static final Set<String> REFERENCE_KEYS = Set.of("rule", "name", "each", "to");

  /** Reads the file; a missing one is an error that points to the scaffold command. */
  public PackConfig read(Path file) {
    if (!Files.exists(file)) {
      throw new GeneratorException(
          file + ": no config file; scaffold, or generate --write-config, writes one");
    }
    try {
      return parse(file.toString(), Files.readString(file));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Parses config text; {@code source} names the file in messages. */
  public PackConfig parse(String source, String text) {
    JsonElement root;
    try {
      root = JsonParser.parseString(text);
    } catch (JsonParseException e) {
      throw new GeneratorException(source + ": not valid JSON: " + e.getMessage());
    }
    var json = new JsonFields(source);
    if (!root.isJsonObject()) {
      throw new GeneratorException(source + ": must be a JSON object");
    }
    JsonObject top = root.getAsJsonObject();
    json.checkKeys(top, "", TOP_KEYS);
    var warnings = new ArrayList<String>();
    for (String key : List.of("definitions", "references")) {
      if (!top.has(key)) {
        warnings.add(
            source
                + ": "
                + key
                + ": missing, so the guessed ones are used; write \""
                + key
                + "\": null to say so, or list them");
      }
    }
    var config =
        new PackConfig(
            json.string(top, "id"),
            json.stringsOrNull(top, "filePatterns"),
            json.string(top, "startRule"),
            json.strings(top, "completionTriggerCharacters"),
            highlights(json, top),
            definitions(json, top),
            references(json, top),
            warnings);
    json.failOnProblems();
    return config;
  }

  /** Whether the key is missing or {@code null}: the pack then uses the guessed entries. */
  private static boolean guessed(JsonObject top, String key) {
    return !top.has(key) || top.get(key).isJsonNull();
  }

  private static Map<String, String> highlights(JsonFields json, JsonObject top) {
    var highlights = new LinkedHashMap<String, String>();
    JsonObject object = json.object(top, "highlights");
    if (object != null) {
      for (var entry : object.entrySet()) {
        String value = json.string(object, entry.getKey(), "highlights.");
        if (value != null) {
          highlights.put(entry.getKey(), value);
        }
      }
    }
    return highlights;
  }

  private static List<DefinitionConfig> definitions(JsonFields json, JsonObject top) {
    if (guessed(top, "definitions")) {
      return null;
    }
    var definitions = new ArrayList<DefinitionConfig>();
    List<JsonObject> items = json.objects(top, "definitions");
    for (int i = 0; i < items.size(); i++) {
      JsonObject item = items.get(i);
      String path = "definitions[" + i + "].";
      json.checkKeys(item, path, DEFINITION_KEYS);
      definitions.add(
          new DefinitionConfig(
              json.string(item, "rule", path),
              json.stringOrStrings(item, "name", path),
              json.string(item, "kind", path),
              json.string(item, "namePattern", path),
              json.bool(item, "each", path)));
    }
    return definitions;
  }

  private static List<ReferenceConfig> references(JsonFields json, JsonObject top) {
    if (guessed(top, "references")) {
      return null;
    }
    var references = new ArrayList<ReferenceConfig>();
    List<JsonObject> items = json.objects(top, "references");
    for (int i = 0; i < items.size(); i++) {
      JsonObject item = items.get(i);
      String path = "references[" + i + "].";
      json.checkKeys(item, path, REFERENCE_KEYS);
      references.add(
          new ReferenceConfig(
              json.string(item, "rule", path),
              json.stringOrStrings(item, "name", path),
              json.bool(item, "each", path),
              json.strings(item, "to", path)));
    }
    return references;
  }
}
