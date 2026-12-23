package io.github.antlr4ide.lsp.generator;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Typed access to JSON fields that notes every wrong type instead of stopping at the first. */
final class JsonFields {

  private final String source;
  private final List<String> problems = new ArrayList<>();

  JsonFields(String source) {
    this.source = source;
  }

  void checkKeys(JsonObject object, String path, Set<String> allowed) {
    for (String key : object.keySet()) {
      if (!allowed.contains(key)) {
        problem(path + key, "unknown key; expected one of " + new TreeSet<>(allowed));
      }
    }
  }

  String string(JsonObject object, String key) {
    return string(object, key, "");
  }

  String string(JsonObject object, String key, String path) {
    JsonElement value = object.get(key);
    if (value == null || value.isJsonNull()) {
      return null;
    }
    if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
      return value.getAsString();
    }
    problem(path + key, "must be a string");
    return null;
  }

  boolean bool(JsonObject object, String key, String path) {
    JsonElement value = object.get(key);
    if (value == null || value.isJsonNull()) {
      return false;
    }
    if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) {
      return value.getAsBoolean();
    }
    problem(path + key, "must be true or false");
    return false;
  }

  List<String> strings(JsonObject object, String key) {
    return strings(object, key, "");
  }

  List<String> strings(JsonObject object, String key, String path) {
    List<String> values = stringsOrNull(object, key, path);
    return values == null ? List.of() : values;
  }

  List<String> stringsOrNull(JsonObject object, String key) {
    return stringsOrNull(object, key, "");
  }

  private List<String> stringsOrNull(JsonObject object, String key, String path) {
    JsonElement value = object.get(key);
    if (value == null || value.isJsonNull()) {
      return null;
    }
    if (!value.isJsonArray()) {
      problem(path + key, "must be an array of strings");
      return null;
    }
    return arrayStrings(value.getAsJsonArray(), path + key);
  }

  /** A single string or an array of strings, as in {@code "name": "ID"}. */
  List<String> stringOrStrings(JsonObject object, String key, String path) {
    JsonElement value = object.get(key);
    if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
      return List.of(value.getAsString());
    }
    if (value != null && !value.isJsonNull() && !value.isJsonArray()) {
      problem(path + key, "must be a string or an array of strings");
      return List.of();
    }
    return strings(object, key, path);
  }

  private List<String> arrayStrings(JsonArray array, String path) {
    var values = new ArrayList<String>();
    for (int i = 0; i < array.size(); i++) {
      JsonElement item = array.get(i);
      if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()) {
        values.add(item.getAsString());
      } else {
        problem(path + "[" + i + "]", "must be a string");
      }
    }
    return List.copyOf(values);
  }

  JsonObject object(JsonObject parent, String key) {
    JsonElement value = parent.get(key);
    if (value == null || value.isJsonNull()) {
      return null;
    }
    if (value.isJsonObject()) {
      return value.getAsJsonObject();
    }
    problem(key, "must be an object");
    return null;
  }

  List<JsonObject> objects(JsonObject parent, String key) {
    JsonElement value = parent.get(key);
    if (value == null || value.isJsonNull()) {
      return List.of();
    }
    if (!value.isJsonArray()) {
      problem(key, "must be an array of objects");
      return List.of();
    }
    var objects = new ArrayList<JsonObject>();
    JsonArray array = value.getAsJsonArray();
    for (int i = 0; i < array.size(); i++) {
      if (array.get(i).isJsonObject()) {
        objects.add(array.get(i).getAsJsonObject());
      } else {
        problem(key + "[" + i + "]", "must be an object");
      }
    }
    return List.copyOf(objects);
  }

  private void problem(String path, String message) {
    problems.add(source + ": " + path + ": " + message);
  }

  void failOnProblems() {
    if (!problems.isEmpty()) {
      throw new GeneratorException(problems);
    }
  }
}
