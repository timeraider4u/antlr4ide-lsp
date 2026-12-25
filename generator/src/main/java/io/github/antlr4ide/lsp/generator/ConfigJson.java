package io.github.antlr4ide.lsp.generator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import io.github.antlr4ide.lsp.generator.ResolvedPack.DefinitionSpec;
import io.github.antlr4ide.lsp.generator.ResolvedPack.ReferenceSpec;
import io.github.antlr4ide.lsp.pack.Highlight;
import java.util.List;

/** Writes config files: the scaffolded one, the resolved one, and suggested entries. */
final class ConfigJson {

  private static final Gson GSON =
      new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().serializeNulls().create();

  private ConfigJson() {}

  /**
   * The first config file: what every pack must say, filled with the guesses, and {@code null}
   * definitions and references, which uses the guessed ones until a person lists them.
   */
  private static String minimal(String id, List<String> filePatterns, String startRule) {
    var json = new JsonObject();
    json.addProperty("id", id);
    json.add("filePatterns", strings(filePatterns));
    json.addProperty("startRule", startRule);
    json.add("definitions", JsonNull.INSTANCE);
    json.add("references", JsonNull.INSTANCE);
    return GSON.toJson(json) + "\n";
  }

  /** The first config file for the grammar, with the guessed id, file patterns and start rule. */
  static String first(GrammarModel model) {
    return minimal(
        Guesses.id(model), Guesses.filePatterns(model), Guesses.startRule(model).orElse("file"));
  }

  /**
   * Everything the generated pack does, guesses included. It is a valid config file itself that
   * gives the same pack: every highlight is listed, and so is every guess switched off.
   */
  static String resolved(GrammarModel model, ResolvedPack pack) {
    var json = new JsonObject();
    json.addProperty("id", pack.id());
    json.add("filePatterns", strings(pack.filePatterns()));
    json.addProperty("startRule", pack.startRule());
    if (!pack.completionTriggerCharacters().isEmpty()) {
      json.add("completionTriggerCharacters", strings(pack.completionTriggerCharacters()));
    }
    var highlights = new JsonObject();
    for (TokenInfo token : model.tokens()) {
      Highlight highlight = pack.highlights().get(token);
      if (highlight != null) {
        highlights.addProperty(token.key(), configName(highlight));
      } else if (Guesses.highlight(token).isPresent()) {
        highlights.addProperty(token.key(), PackConfig.NO_HIGHLIGHT);
      }
    }
    json.add("highlights", highlights);
    json.add("definitions", definitions(pack.definitions()));
    json.add("references", references(pack.references()));
    return GSON.toJson(json) + "\n";
  }

  /** Entries to paste into the config file's {@code definitions} and {@code references}. */
  static String entries(List<DefinitionSpec> definitions, List<ReferenceSpec> references) {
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
