package io.github.antlr4ide.lsp.generator;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

/**
 * Reads a {@code <Name>.antlr4ide.json} file. Unknown keys and wrong types are errors, so that a
 * typo never goes unnoticed; every problem is reported at once.
 */
public final class ConfigReader {

  private static final Set<String> TOP_KEYS =
      Set.of("id", "filePatterns", "startRule", "completionTriggerCharacters");

  /** Reads the file; a missing one is an error that says the build writes it. */
  public PackConfig read(Path file) {
    if (!Files.exists(file)) {
      throw new GeneratorException(
          file + ": no config file; the next build writes one with the guesses");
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
    var config =
        new PackConfig(
            json.string(top, "id"),
            json.stringsOrNull(top, "filePatterns"),
            json.string(top, "startRule"),
            json.strings(top, "completionTriggerCharacters"));
    json.failOnProblems();
    return config;
  }
}
