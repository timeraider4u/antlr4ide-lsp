package io.github.antlr4ide.lsp.testkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Reads the testkit's expectation files: a JSON array of objects with known keys. Every mistake
 * becomes an {@link IOException} that names the file, so a broken file fails its test clearly.
 */
final class JsonEntries {

  /** Turns one entry into a value; it may throw {@link IOException} with what is wrong. */
  @FunctionalInterface
  interface EntryReader<T> {
    T read(JsonObject entry) throws IOException;
  }

  private JsonEntries() {}

  /**
   * @param file the file to read
   * @param shape what the array holds, for the error message, such as "one entry per caret marker"
   * @param keys the keys an entry may have
   */
  static <T> List<T> read(Path file, String shape, Set<String> keys, EntryReader<T> reader)
      throws IOException {
    JsonElement root;
    try {
      root = JsonParser.parseString(Files.readString(file));
    } catch (JsonParseException e) {
      throw new IOException(file + ": not valid JSON: " + e.getMessage(), e);
    }
    if (!root.isJsonArray()) {
      throw new IOException(file + ": expected a JSON array with " + shape);
    }
    var result = new ArrayList<T>();
    for (JsonElement element : root.getAsJsonArray()) {
      if (!element.isJsonObject()) {
        throw new IOException(file + ": every entry must be an object");
      }
      JsonObject entry = element.getAsJsonObject();
      for (String key : entry.keySet()) {
        if (!keys.contains(key)) {
          throw new IOException(file + ": unknown key '" + key + "' in " + entry);
        }
      }
      try {
        result.add(reader.read(entry));
      } catch (IOException | RuntimeException e) {
        throw new IOException(file + ": " + e.getMessage() + " in " + entry, e);
      }
    }
    return List.copyOf(result);
  }

  /** The strings under a key, or null if the key is missing. */
  static List<String> strings(JsonObject entry, String key) {
    if (!entry.has(key)) {
      return null;
    }
    var list = new ArrayList<String>();
    entry.getAsJsonArray(key).forEach(e -> list.add(e.getAsString()));
    return List.copyOf(list);
  }
}
