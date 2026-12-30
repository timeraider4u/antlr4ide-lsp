package io.github.antlr4ide.lsp.generator;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Map;

/**
 * Merges a project's override file into a generated JSON file (decision 22). The override wins.
 * Objects are merged key by key; {@code null} removes a generated key. Lists are replaced, except
 * those named in the keys map, whose entries are matched by a key, such as languages by {@code id}:
 * a matched entry is merged, a new one added at the end. A top-level {@code $schema}, which gives
 * editor completion in the override file, is dropped.
 */
final class JsonMerge {

  /** The lists of a VS Code {@code package.json} whose entries are matched, and by which key. */
  static final Map<String, String> PACKAGE_JSON_KEYS =
      Map.of("contributes.languages", "id", "contributes.commands", "command");

  private static final String SCHEMA = "$schema";

  private final Map<String, String> keys;

  private JsonMerge(Map<String, String> keys) {
    this.keys = Map.copyOf(keys);
  }

  /**
   * Returns a copy of {@code generated} with {@code override} merged into it.
   *
   * @param keys the lists matched by a key: the dotted path of the list, then the key
   */
  static JsonObject merge(JsonObject generated, JsonObject override, Map<String, String> keys) {
    JsonObject merged = generated.deepCopy();
    JsonObject own = override.deepCopy();
    own.remove(SCHEMA);
    new JsonMerge(keys).into(merged, own, "");
    return merged;
  }

  private void into(JsonObject target, JsonObject override, String path) {
    for (Map.Entry<String, JsonElement> entry : override.entrySet()) {
      String key = entry.getKey();
      JsonElement value = entry.getValue();
      String childPath = path.isEmpty() ? key : path + "." + key;
      JsonElement current = target.get(key);
      if (value.isJsonNull()) {
        target.remove(key);
      } else if (value.isJsonObject() && current != null && current.isJsonObject()) {
        into(current.getAsJsonObject(), value.getAsJsonObject(), childPath);
      } else if (value.isJsonArray()
          && current != null
          && current.isJsonArray()
          && keys.containsKey(childPath)) {
        intoList(current.getAsJsonArray(), value.getAsJsonArray(), keys.get(childPath), childPath);
      } else {
        target.add(key, value);
      }
    }
  }

  private void intoList(JsonArray target, JsonArray override, String key, String path) {
    for (JsonElement entry : override) {
      JsonObject match = entry.isJsonObject() ? find(target, key, entry.getAsJsonObject()) : null;
      if (match != null) {
        into(match, entry.getAsJsonObject(), path);
      } else {
        target.add(entry);
      }
    }
  }

  private static JsonObject find(JsonArray list, String key, JsonObject entry) {
    JsonElement id = entry.get(key);
    if (id == null) {
      return null;
    }
    for (JsonElement candidate : list) {
      if (candidate.isJsonObject() && id.equals(candidate.getAsJsonObject().get(key))) {
        return candidate.getAsJsonObject();
      }
    }
    return null;
  }
}
