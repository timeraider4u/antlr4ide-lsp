package io.github.antlr4ide.lsp.generator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.antlr4ide.lsp.generator.ResolvedPack.DefinitionSpec;
import io.github.antlr4ide.lsp.generator.ResolvedPack.ReferenceSpec;
import io.github.antlr4ide.lsp.pack.Highlight;
import java.util.List;
import java.util.Map;

/** Writes the first config file and the generated settings files. */
final class ConfigJson {

  private static final Gson GSON =
      new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

  private ConfigJson() {}

  /** The first config file for the grammar, with the guessed id, file patterns and start rule. */
  static String first(GrammarModel model) {
    var json = new JsonObject();
    json.addProperty("id", Guesses.id(model));
    json.add("filePatterns", strings(Guesses.filePatterns(model)));
    json.addProperty("startRule", Guesses.startRule(model).orElse("file"));
    return GSON.toJson(json) + "\n";
  }

  /** A {@code highlighting.json}: every highlighted token, in token type order. */
  static String highlighting(Map<TokenInfo, Highlight> highlights) {
    var json = new JsonObject();
    highlights.forEach((token, highlight) -> json.addProperty(token.key(), configName(highlight)));
    return GSON.toJson(json) + "\n";
  }

  /** A {@code navigation.json}, or the entries to paste into one. */
  static String navigation(List<DefinitionSpec> definitions, List<ReferenceSpec> references) {
    var json = new JsonObject();
    json.add("definitions", definitions(definitions));
    json.add("references", references(references));
    return GSON.toJson(json) + "\n";
  }

  private static JsonArray definitions(List<DefinitionSpec> definitions) {
    var array = new JsonArray();
    for (DefinitionSpec definition : definitions) {
      var item = new JsonObject();
      item.addProperty("rule", definition.rule());
      addNames(item, definition.names());
      item.addProperty("kind", configName(definition.kind()));
      if (definition.namePattern() != null) {
        item.addProperty("namePattern", definition.namePattern());
      }
      if (definition.each()) {
        item.addProperty("each", true);
      }
      array.add(item);
    }
    return array;
  }

  private static JsonArray references(List<ReferenceSpec> references) {
    var array = new JsonArray();
    for (ReferenceSpec reference : references) {
      var item = new JsonObject();
      item.addProperty("rule", reference.rule());
      addNames(item, reference.names());
      if (reference.each()) {
        item.addProperty("each", true);
      }
      if (!reference.to().isEmpty()) {
        var to = new JsonArray();
        reference.to().forEach(kind -> to.add(configName(kind)));
        item.add("to", to);
      }
      array.add(item);
    }
    return array;
  }

  /** One name as a string, several as an array, as a person would write it. */
  private static void addNames(JsonObject item, List<String> names) {
    if (names.size() == 1) {
      item.addProperty("name", names.get(0));
    } else {
      item.add("name", strings(names));
    }
  }

  private static JsonArray strings(List<String> values) {
    var array = new JsonArray();
    values.forEach(array::add);
    return array;
  }

  private static String configName(Enum<?> value) {
    return Resolver.configName(value);
  }
}
