package io.github.antlr4ide.lsp.generator;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.antlr4ide.lsp.generator.PackSettings.DefinitionConfig;
import io.github.antlr4ide.lsp.generator.PackSettings.Highlighting;
import io.github.antlr4ide.lsp.generator.PackSettings.Navigation;
import io.github.antlr4ide.lsp.generator.PackSettings.ReferenceConfig;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/**
 * Reads a pack's own {@code highlighting.json} and {@code navigation.json}. Unknown keys and wrong
 * types are errors, so that a typo never goes unnoticed; every problem is reported at once.
 */
public final class SettingsReader {

  private static final Set<String> NAVIGATION_KEYS = Set.of("definitions", "references");
  private static final Set<String> DEFINITION_KEYS =
      Set.of("rule", "name", "kind", "namePattern", "each");
  private static final Set<String> REFERENCE_KEYS = Set.of("rule", "name", "each", "to");

  /**
   * Reads the settings files in the folder; a file that is not there, or a folder that is not, is
   * left to the guesses.
   */
  public PackSettings read(Path folder) {
    if (folder == null) {
      return PackSettings.NONE;
    }
    Path highlighting = folder.resolve(PackSettings.HIGHLIGHTING);
    Path navigation = folder.resolve(PackSettings.NAVIGATION);
    return new PackSettings(
        Files.exists(highlighting)
            ? parseHighlighting(highlighting.toString(), text(highlighting))
            : null,
        Files.exists(navigation) ? parseNavigation(navigation.toString(), text(navigation)) : null);
  }

  /** Parses highlighting text; {@code source} names the file in messages. */
  public Highlighting parseHighlighting(String source, String text) {
    JsonObject top = object(source, text);
    var json = new JsonFields(source);
    var highlights = new LinkedHashMap<String, String>();
    for (var entry : top.entrySet()) {
      String value = json.string(top, entry.getKey());
      if (value != null) {
        highlights.put(entry.getKey(), value);
      }
    }
    json.failOnProblems();
    return new Highlighting(source, highlights);
  }

  /** Parses navigation text; {@code source} names the file in messages. */
  public Navigation parseNavigation(String source, String text) {
    JsonObject top = object(source, text);
    var json = new JsonFields(source);
    json.checkKeys(top, "", NAVIGATION_KEYS);
    var navigation = new Navigation(source, definitions(json, top), references(json, top));
    json.failOnProblems();
    return navigation;
  }

  private static JsonObject object(String source, String text) {
    JsonElement root;
    try {
      root = JsonParser.parseString(text);
    } catch (JsonParseException e) {
      throw new GeneratorException(source + ": not valid JSON: " + e.getMessage());
    }
    if (!root.isJsonObject()) {
      throw new GeneratorException(source + ": must be a JSON object");
    }
    return root.getAsJsonObject();
  }

  private static List<DefinitionConfig> definitions(JsonFields json, JsonObject top) {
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

  private static String text(Path file) {
    try {
      return Files.readString(file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
