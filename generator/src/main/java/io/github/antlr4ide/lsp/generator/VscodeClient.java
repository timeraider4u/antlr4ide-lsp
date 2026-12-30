package io.github.antlr4ide.lsp.generator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Writes the generated files of a VS Code extension for one or more packs, into a folder that every
 * build replaces: {@code package.json} with one language per pack and a language configuration per
 * pack. The project's own {@code package.override.json} and {@code
 * language-configuration/<id>.override.json} are merged into them (decision 22); a missing {@code
 * package.override.json} is written first. The extension's code is the generic {@code extension.js}
 * of {@code antlr4ide-lsp-vscode-client}, which reads its prefix, name and languages from this
 * {@code package.json} (decision 24).
 */
final class VscodeClient {

  static final String PACKAGE_OVERRIDE = "package.override.json";
  static final String SCHEMA = "https://json.schemastore.org/package";

  private static final Gson GSON =
      new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
  // *.g4 is an extension; .config or Kbuild a file name; anything else with * ? [ a pattern.
  private static final Pattern EXTENSION = Pattern.compile("\\*(\\.[^*?\\[\\]{}/]+)");
  private static final Pattern GLOB = Pattern.compile("[*?\\[\\]{}]");
  private static final String SNAPSHOT = "-SNAPSHOT";

  /**
   * A pack the client serves.
   *
   * @param id the language id, as in the config file
   * @param name the grammar's language name, such as {@code Kbuild}, shown in VS Code
   * @param filePatterns the pack's file patterns
   * @param hints comment markers, brackets and quotes
   */
  record Pack(String id, String name, List<String> filePatterns, EditorHints hints) {

    Pack {
      filePatterns = List.copyOf(filePatterns);
    }
  }

  private final ClientRequest request;
  private final List<Pack> packs;
  private final List<String> report = new ArrayList<>();

  private VscodeClient(ClientRequest request, List<Pack> packs) {
    this.request = request;
    this.packs = List.copyOf(packs);
  }

  /** Writes the files; returns one line per file written, and notes. */
  static List<String> write(ClientRequest request, List<Pack> packs) {
    return new VscodeClient(request, packs).write();
  }

  private List<String> write() {
    String name = packageName(request.name());
    Path overrideFile = request.overrides().resolve(PACKAGE_OVERRIDE);
    var projectFiles = new ProjectFiles();
    projectFiles.write(overrideFile, GSON.toJson(initialOverride(name)) + "\n");
    report.addAll(projectFiles.report().stream().filter(line -> line.startsWith("wrote")).toList());
    JsonObject override = readObject(overrideFile);
    write(
        request.out().resolve("package.json"),
        JsonMerge.merge(
            packageJson(name, prefix(override, name)), override, JsonMerge.PACKAGE_JSON_KEYS));
    for (Pack pack : packs) {
      String file = "language-configuration/" + pack.id();
      Path own = request.overrides().resolve(file + ".override.json");
      JsonObject generated = languageConfiguration(pack.hints());
      write(
          request.out().resolve(file + ".json"),
          Files.exists(own) ? JsonMerge.merge(generated, readObject(own), Map.of()) : generated);
    }
    if (request.version().endsWith(SNAPSHOT)) {
      report.add(
          "note: package.json has the version "
              + version()
              + " without "
              + SNAPSHOT
              + "; do not publish this extension");
    }
    return List.copyOf(report);
  }

  /** The prefix of the commands and settings: the override's, or else the name. */
  private static String prefix(JsonObject override, String name) {
    if (override.get("antlr4ide") instanceof JsonObject own
        && own.get("prefix") instanceof JsonPrimitive prefix
        && !prefix.getAsString().isEmpty()) {
      return prefix.getAsString();
    }
    return name;
  }

  /** What the configs cannot know, written once for people to change. */
  private static JsonObject initialOverride(String name) {
    var json = new JsonObject();
    json.addProperty("$schema", SCHEMA);
    json.addProperty("publisher", name);
    json.addProperty("displayName", name);
    return json;
  }

  /** npm and VS Code want a lower-case name of letters, digits and dashes. */
  static String packageName(String name) {
    String lower = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-");
    return lower.replaceAll("^[._-]+", "");
  }

  /** The Marketplace wants x.y.z, so a snapshot loses its suffix. */
  private String version() {
    String version = request.version();
    return version.endsWith(SNAPSHOT)
        ? version.substring(0, version.length() - SNAPSHOT.length())
        : version;
  }

  private JsonObject packageJson(String name, String prefix) {
    var json = new JsonObject();
    json.addProperty("name", name);
    json.addProperty("displayName", name);
    json.addProperty(
        "description",
        "Editor support for " + String.join(", ", packs.stream().map(Pack::name).toList()));
    json.addProperty("version", version());
    var engines = new JsonObject();
    engines.addProperty("vscode", Templates.versions().getProperty("npm.engine/vscode"));
    json.add("engines", engines);
    json.add("categories", strings(List.of("Programming Languages")));
    json.add("activationEvents", strings(packs.stream().map(p -> "onLanguage:" + p.id()).toList()));
    json.addProperty("main", "./extension.js");
    json.add("contributes", contributes(prefix, name));
    var antlr4ide = new JsonObject();
    antlr4ide.addProperty("prefix", prefix);
    antlr4ide.addProperty("name", name);
    json.add("antlr4ide", antlr4ide);
    return json;
  }

  private JsonObject contributes(String prefix, String title) {
    var languages = new JsonArray();
    for (Pack pack : packs) {
      languages.add(language(pack));
    }
    var commands = new JsonArray();
    commands.add(command(prefix + ".restartServer", "Restart Language Server", prefix));
    commands.add(command(prefix + ".showOutput", "Show Language Server Output", prefix));
    var properties = new JsonObject();
    var javaHome = new JsonObject();
    javaHome.addProperty("type", "string");
    javaHome.addProperty("default", "");
    javaHome.addProperty("scope", "machine-overridable");
    javaHome.addProperty(
        "markdownDescription",
        "Folder of the Java 25 (or newer) installation that runs the language server. If empty,"
            + " `JAVA_HOME` is used, then `java` on the `PATH`.");
    properties.add(prefix + ".java.home", javaHome);
    var trace = new JsonObject();
    trace.addProperty("type", "string");
    trace.add("enum", strings(List.of("off", "messages", "verbose")));
    trace.addProperty("default", "off");
    trace.addProperty("description", "Logs the messages between VS Code and the language server.");
    properties.add(prefix + ".trace.server", trace);
    var configuration = new JsonObject();
    configuration.addProperty("title", title);
    configuration.add("properties", properties);
    var contributes = new JsonObject();
    contributes.add("languages", languages);
    contributes.add("commands", commands);
    contributes.add("configuration", configuration);
    return contributes;
  }

  /** One language: VS Code splits the patterns into extensions, file names and patterns. */
  static JsonObject language(Pack pack) {
    var extensions = new ArrayList<String>();
    var filenames = new ArrayList<String>();
    var filenamePatterns = new ArrayList<String>();
    for (String pattern : pack.filePatterns()) {
      var extension = EXTENSION.matcher(pattern);
      if (extension.matches()) {
        extensions.add(extension.group(1));
      } else if (GLOB.matcher(pattern).find()) {
        filenamePatterns.add(pattern);
      } else {
        filenames.add(pattern);
      }
    }
    var json = new JsonObject();
    json.addProperty("id", pack.id());
    json.add("aliases", strings(List.of(pack.name(), pack.id())));
    if (!extensions.isEmpty()) {
      json.add("extensions", strings(extensions));
    }
    if (!filenames.isEmpty()) {
      json.add("filenames", strings(filenames));
    }
    if (!filenamePatterns.isEmpty()) {
      json.add("filenamePatterns", strings(filenamePatterns));
    }
    json.addProperty("configuration", "./language-configuration/" + pack.id() + ".json");
    return json;
  }

  /** Comment toggling, bracket matching and auto-closing, from the guessed hints. */
  static JsonObject languageConfiguration(EditorHints hints) {
    var json = new JsonObject();
    var comments = new JsonObject();
    if (hints.lineComment() != null) {
      comments.addProperty("lineComment", hints.lineComment());
    }
    if (!hints.blockComment().isEmpty()) {
      comments.add("blockComment", strings(hints.blockComment()));
    }
    if (!comments.isEmpty()) {
      json.add("comments", comments);
    }
    var brackets = new JsonArray();
    var closing = new JsonArray();
    var surrounding = new JsonArray();
    for (List<String> pair : hints.brackets()) {
      brackets.add(strings(pair));
      closing.add(pair(pair.get(0), pair.get(1), false));
      surrounding.add(strings(pair));
    }
    for (String quote : hints.quotes()) {
      closing.add(pair(quote, quote, true));
      surrounding.add(strings(List.of(quote, quote)));
    }
    if (!brackets.isEmpty()) {
      json.add("brackets", brackets);
    }
    if (!closing.isEmpty()) {
      json.add("autoClosingPairs", closing);
      json.add("surroundingPairs", surrounding);
    }
    return json;
  }

  private static JsonObject pair(String open, String close, boolean notInStringOrComment) {
    var json = new JsonObject();
    json.addProperty("open", open);
    json.addProperty("close", close);
    if (notInStringOrComment) {
      json.add("notIn", strings(List.of("string", "comment")));
    }
    return json;
  }

  private static JsonObject command(String command, String title, String category) {
    var json = new JsonObject();
    json.addProperty("command", command);
    json.addProperty("title", title);
    json.addProperty("category", category);
    return json;
  }

  private void write(Path file, JsonObject json) {
    try {
      Files.createDirectories(file.toAbsolutePath().getParent());
      Files.writeString(file, GSON.toJson(json) + "\n");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    report.add("wrote " + file);
  }

  private static JsonObject readObject(Path file) {
    try {
      JsonElement json = JsonParser.parseString(Files.readString(file));
      if (!json.isJsonObject()) {
        throw new GeneratorException(file + ": not a JSON object");
      }
      return json.getAsJsonObject();
    } catch (JsonParseException e) {
      throw new GeneratorException(file + ": " + e.getMessage());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static JsonArray strings(List<String> values) {
    var array = new JsonArray();
    values.forEach(array::add);
    return array;
  }
}
