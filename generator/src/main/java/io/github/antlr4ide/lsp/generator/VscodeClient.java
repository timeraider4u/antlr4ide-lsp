package io.github.antlr4ide.lsp.generator;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;

/**
 * Writes a VS Code extension project for one or more packs, on top of the shared client library
 * {@code antlr4ide-lsp-vscode-client}: {@code package.json} with one language per pack, a language
 * configuration per pack, a short {@code extension.ts} and a Gradle build that copies the server
 * jars. It never runs npm or Gradle; building and publishing are the consumer's job.
 */
final class VscodeClient {

  private static final Gson GSON =
      new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
  // *.g4 is an extension; .config or Kbuild a file name; anything else with * ? [ a pattern.
  private static final Pattern EXTENSION = Pattern.compile("\\*(\\.[^*?\\[\\]{}/]+)");
  private static final Pattern GLOB = Pattern.compile("[*?\\[\\]{}]");

  /**
   * A pack the client serves.
   *
   * @param id the language id, as in the config file
   * @param name the grammar's language name, such as {@code Kbuild}, shown in VS Code
   * @param filePatterns the pack's file patterns
   * @param hints comment markers, brackets and quotes
   * @param gradleProject the pack's Gradle project, such as {@code :kefax-pack-kbuild}
   */
  record Pack(
      String id, String name, List<String> filePatterns, EditorHints hints, String gradleProject) {

    Pack {
      filePatterns = List.copyOf(filePatterns);
    }
  }

  private final ClientRequest request;
  private final List<Pack> packs;
  private final ProjectFiles files;

  private VscodeClient(ClientRequest request, List<Pack> packs) {
    this.request = request;
    this.packs = List.copyOf(packs);
    this.files = new ProjectFiles(request.force());
  }

  /** Writes the project; returns one line per file written or skipped. */
  static List<String> write(ClientRequest request, List<Pack> packs) {
    return new VscodeClient(request, packs).write();
  }

  private List<String> write() {
    Path dir = request.dir();
    files.write(dir.resolve("package.json"), GSON.toJson(packageJson()) + "\n");
    for (Pack pack : packs) {
      files.write(
          dir.resolve("language-configuration").resolve(pack.id() + ".json"),
          GSON.toJson(languageConfiguration(pack.hints())) + "\n");
    }
    var languages = packs.stream().map(p -> JavaNames.quote(p.id())).toList();
    Properties versions = Templates.versions();
    files.write(
        dir.resolve("src/extension.ts"),
        template(
            "extension",
            Map.of(
                "prefix",
                JavaNames.quote(request.prefix()),
                "name",
                JavaNames.quote(request.name()),
                "languages",
                languages)));
    files.write(
        dir.resolve("build.gradle.kts"),
        template(
            "buildGradle",
            Map.of(
                "version",
                versions.getProperty("version"),
                "projects",
                packs.stream().map(Pack::gradleProject).distinct().toList())));
    files.write(dir.resolve("tsconfig.json"), template("tsconfig", Map.of()));
    files.write(dir.resolve(".vscodeignore"), template("vscodeignore", Map.of()));
    files.write(dir.resolve(".gitignore"), template("gitignore", Map.of()));
    files.write(
        dir.resolve("README.md"),
        template(
            "readme",
            Map.of(
                "name",
                request.name(),
                "prefix",
                request.prefix(),
                "languages",
                packs.stream().map(Pack::name).toList())));
    return files.report();
  }

  private JsonObject packageJson() {
    Properties versions = Templates.versions();
    var json = new JsonObject();
    json.addProperty("name", request.name());
    json.addProperty("displayName", request.name());
    json.addProperty(
        "description",
        "Editor support for " + String.join(", ", packs.stream().map(Pack::name).toList()));
    json.addProperty("version", "0.1.0");
    json.addProperty("publisher", request.prefix());
    json.addProperty("private", true);
    var engines = new JsonObject();
    engines.addProperty("vscode", versions.getProperty("npm.engine/vscode"));
    json.add("engines", engines);
    json.add("categories", strings(List.of("Programming Languages")));
    json.addProperty("main", "./dist/extension.js");
    json.add("contributes", contributes());
    var scripts = new JsonObject();
    scripts.addProperty("check", "tsc --noEmit");
    scripts.addProperty(
        "compile",
        "esbuild src/extension.ts --bundle --platform=node --format=cjs --target=node22"
            + " --external:vscode --sourcemap --outfile=dist/extension.js");
    scripts.addProperty("vscode:prepublish", "npm run check && npm run compile -- --minify");
    scripts.addProperty(
        "package",
        "vsce package --no-dependencies --allow-missing-repository --skip-license --out dist/"
            + request.name()
            + ".vsix");
    json.add("scripts", scripts);
    var dependencies = new JsonObject();
    dependencies.addProperty(
        "antlr4ide-lsp-vscode-client",
        "^" + versions.getProperty("npm.antlr4ide-lsp-vscode-client"));
    json.add("dependencies", dependencies);
    var devDependencies = new JsonObject();
    for (String name : List.of("@types/node", "@types/vscode", "@vscode/vsce", "esbuild")) {
      devDependencies.addProperty(name, versions.getProperty("npm." + name));
    }
    devDependencies.addProperty("typescript", versions.getProperty("npm.typescript"));
    json.add("devDependencies", devDependencies);
    return json;
  }

  private JsonObject contributes() {
    var languages = new JsonArray();
    for (Pack pack : packs) {
      languages.add(language(pack));
    }
    String prefix = request.prefix();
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
    configuration.addProperty("title", request.name());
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

  private static String template(String name, Map<String, ?> attributes) {
    return Templates.render("vscode.stg", name, attributes);
  }

  private static JsonArray strings(List<String> values) {
    var array = new JsonArray();
    values.forEach(array::add);
    return array;
  }
}
