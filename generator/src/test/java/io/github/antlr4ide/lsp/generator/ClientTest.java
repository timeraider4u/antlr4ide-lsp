package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClientTest {

  /** The Let grammar with a config file, in a pack folder of its own. */
  static Path letPack(Path dir, String id, String filePatterns) throws IOException {
    Path antlr = Files.createDirectories(dir.resolve("src/main/antlr/" + id));
    Files.copy(TestGrammars.let().get(0), antlr.resolve("Let.g4"));
    return Files.writeString(
        antlr.resolve("Let.antlr4ide.json"),
        """
        {"id": "%s", "filePatterns": %s, "startRule": "prog"}
        """
            .formatted(id, filePatterns));
  }

  private static JsonObject json(Path file) throws IOException {
    return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
  }

  private static ClientRequest request(Path dir, List<Path> configs, String version) {
    return new ClientRequest(
        "vscode", configs, dir.resolve("out"), dir.resolve("overrides"), "Let LSP", version);
  }

  /** Writes a client for two packs, let and other; returns the report. */
  private static List<String> twoPacks(Path dir) throws IOException {
    Path let = letPack(dir, "let", "[\"*.let\", \"Letfile\", \"let-[0-9]*\"]");
    Path other = letPack(dir, "other", "[\"*.other\"]");
    return new Generator().client(request(dir, List.of(let, other), "1.2.0"));
  }

  @Test
  void writesTheGeneratedFilesAndTheOverrideFile(@TempDir Path dir) throws IOException {
    List<String> report = twoPacks(dir);
    Path out = dir.resolve("out");
    Path override = dir.resolve("overrides/package.override.json");
    assertEquals(
        List.of(
            "wrote " + override,
            "wrote " + out.resolve("package.json"),
            "wrote " + out.resolve("language-configuration/let.json"),
            "wrote " + out.resolve("language-configuration/other.json")),
        report);

    assertEquals(
        JsonParser.parseString(
            """
            {"$schema": "https://json.schemastore.org/package",
             "publisher": "let-lsp", "displayName": "let-lsp"}
            """),
        json(override));

    JsonObject packageJson = json(out.resolve("package.json"));
    assertEquals("let-lsp", packageJson.get("name").getAsString());
    assertEquals("let-lsp", packageJson.get("publisher").getAsString());
    assertEquals("1.2.0", packageJson.get("version").getAsString());
    assertEquals("./extension.js", packageJson.get("main").getAsString());
    assertFalse(packageJson.has("$schema"));
    assertEquals(
        JsonParser.parseString("[\"onLanguage:let\", \"onLanguage:other\"]"),
        packageJson.get("activationEvents"));
    assertEquals(
        JsonParser.parseString("{\"prefix\": \"let-lsp\", \"name\": \"let-lsp\"}"),
        packageJson.get("antlr4ide"));
    assertEquals(
        Templates.versions().getProperty("npm.engine/vscode"),
        packageJson.getAsJsonObject("engines").get("vscode").getAsString());
    JsonObject contributes = packageJson.getAsJsonObject("contributes");
    assertEquals(
        JsonParser.parseString(
            """
            [{"id": "let", "aliases": ["Let", "let"], "extensions": [".let"],
              "filenames": ["Letfile"], "filenamePatterns": ["let-[0-9]*"],
              "configuration": "./language-configuration/let.json"},
             {"id": "other", "aliases": ["Let", "other"], "extensions": [".other"],
              "configuration": "./language-configuration/other.json"}]
            """),
        contributes.get("languages"));
    assertEquals(
        "let-lsp.restartServer",
        contributes
            .getAsJsonArray("commands")
            .get(0)
            .getAsJsonObject()
            .get("command")
            .getAsString());
    JsonObject configuration = contributes.getAsJsonObject("configuration");
    assertEquals("let-lsp", configuration.get("title").getAsString());
    assertTrue(configuration.getAsJsonObject("properties").has("let-lsp.java.home"));
  }

  @Test
  void aLanguageConfigurationPerPack(@TempDir Path dir) throws IOException {
    twoPacks(dir);
    Path out = dir.resolve("out");
    // Both packs have the Let grammar, so the same hints.
    assertEquals(
        json(out.resolve("language-configuration/let.json")),
        json(out.resolve("language-configuration/other.json")));
    assertEquals(
        JsonParser.parseString(
            """
            {"comments": {"lineComment": "//"}, "brackets": [["(", ")"]],
             "autoClosingPairs": [{"open": "(", "close": ")"},
                                  {"open": "\\"", "close": "\\"", "notIn": ["string", "comment"]}],
             "surroundingPairs": [["(", ")"], ["\\"", "\\""]]}
            """),
        json(out.resolve("language-configuration/let.json")));
  }

  @Test
  void theOverridesAreMergedAndKept(@TempDir Path dir) throws IOException {
    Path let = letPack(dir, "let", "[\"*.let\"]");
    Path overrides = Files.createDirectories(dir.resolve("overrides/language-configuration"));
    String own =
        """
        {"$schema": "https://json.schemastore.org/package", "publisher": "me",
         "antlr4ide": {"prefix": "letide"}, "categories": null,
         "contributes": {"languages": [{"id": "let", "aliases": ["Let!"]}]}}
        """;
    Path override = Files.writeString(dir.resolve("overrides/package.override.json"), own);
    Files.writeString(
        overrides.resolve("let.override.json"), "{\"comments\": {\"lineComment\": \"#\"}}");

    List<String> report = new Generator().client(request(dir, List.of(let), "1.0.0"));
    assertFalse(report.contains("wrote " + override), report.toString());
    assertEquals(own, Files.readString(override));

    JsonObject packageJson = json(dir.resolve("out/package.json"));
    assertEquals("me", packageJson.get("publisher").getAsString());
    assertFalse(packageJson.has("categories"));
    // The override's prefix names the commands and settings too.
    assertEquals(
        JsonParser.parseString("{\"prefix\": \"letide\", \"name\": \"let-lsp\"}"),
        packageJson.get("antlr4ide"));
    JsonObject contributes = packageJson.getAsJsonObject("contributes");
    assertEquals(
        "letide.showOutput",
        contributes
            .getAsJsonArray("commands")
            .get(1)
            .getAsJsonObject()
            .get("command")
            .getAsString());
    JsonObject language = contributes.getAsJsonArray("languages").get(0).getAsJsonObject();
    assertEquals(JsonParser.parseString("[\"Let!\"]"), language.get("aliases"));
    assertEquals(JsonParser.parseString("[\".let\"]"), language.get("extensions"));
    assertEquals(
        "#",
        json(dir.resolve("out/language-configuration/let.json"))
            .getAsJsonObject("comments")
            .get("lineComment")
            .getAsString());
  }

  @Test
  void aSnapshotLosesItsSuffix(@TempDir Path dir) throws IOException {
    Path let = letPack(dir, "let", "[\"*.let\"]");
    List<String> report = new Generator().client(request(dir, List.of(let), "0.2.0-SNAPSHOT"));
    assertEquals("0.2.0", json(dir.resolve("out/package.json")).get("version").getAsString());
    assertEquals(
        "note: package.json has the version 0.2.0 without -SNAPSHOT; do not publish this"
            + " extension",
        report.get(report.size() - 1));
  }

  @Test
  void anOverrideWithoutAPrefixKeepsTheName(@TempDir Path dir) throws IOException {
    Path let = letPack(dir, "let", "[\"*.let\"]");
    Path override =
        Files.createDirectories(dir.resolve("overrides")).resolve("package.override.json");
    var generator = new Generator();
    for (String own :
        List.of(
            "{\"antlr4ide\": \"x\"}",
            "{\"antlr4ide\": {\"prefix\": \"\"}}",
            "{\"antlr4ide\": {\"prefix\": {}}}",
            "{\"antlr4ide\": {}}")) {
      Files.writeString(override, own);
      generator.client(request(dir, List.of(let), "1.0.0"));
      String packageJson = Files.readString(dir.resolve("out/package.json"));
      assertTrue(packageJson.contains("\"let-lsp.java.home\""), own);
    }
  }

  @Test
  void anUnreadableOverrideFails(@TempDir Path dir) throws IOException {
    Path let = letPack(dir, "let", "[\"*.let\"]");
    // A folder where the language configuration's override file would be.
    Files.createDirectories(dir.resolve("overrides/language-configuration/let.override.json"));
    assertThrows(
        UncheckedIOException.class,
        () -> new Generator().client(request(dir, List.of(let), "1.0.0")));
  }

  @Test
  void packageNames() {
    assertEquals("kefax-lsp", VscodeClient.packageName("kefax-lsp"));
    assertEquals("my-lang", VscodeClient.packageName("My Lang"));
    assertEquals("x.y_z", VscodeClient.packageName("-_x.y_z"));
  }

  @Test
  void problems(@TempDir Path dir) throws IOException {
    Path let = letPack(dir, "let", "[\"*.let\"]");
    Path broken = dir.resolve("broken");
    Files.createDirectories(broken.resolve("overrides"));
    Files.writeString(broken.resolve("overrides/package.override.json"), "[1]");
    Path invalid = dir.resolve("invalid");
    Files.createDirectories(invalid.resolve("overrides"));
    Files.writeString(invalid.resolve("overrides/package.override.json"), "{\"a\": ");
    var generator = new Generator();
    Map<ClientRequest, String> cases =
        Map.of(
            new ClientRequest("emacs", List.of(let), dir, dir, "x", "1"),
            "no client template for emacs; there is one for [vscode]",
            request(dir, List.of(), "1"),
            "no config files given",
            request(dir, List.of(let, let), "1"),
            let + ": a second pack with the id let",
            request(dir, List.of(Files.writeString(dir.resolve("X.antlr4ide.json"), "{}")), "1"),
            dir.resolve("X.antlr4ide.json") + ": no .g4 grammar next to it",
            request(broken, List.of(let), "1"),
            broken.resolve("overrides/package.override.json") + ": not a JSON object");
    cases.forEach((request, message) -> {
      var e = assertThrows(GeneratorException.class, () -> generator.client(request));
      assertEquals(List.of(message), e.problems());
    });
    var e =
        assertThrows(
            GeneratorException.class, () -> generator.client(request(invalid, List.of(let), "1")));
    assertTrue(
        e.problems().get(0).startsWith(invalid.resolve("overrides/package.override.json") + ": "),
        e.problems().toString());
  }

  @Test
  void languageWithoutAnyPattern() {
    var pack = new VscodeClient.Pack("x", "X", List.of(), EditorHints.NONE);
    assertEquals(
        JsonParser.parseString(
            """
            {"id": "x", "aliases": ["X", "x"], "configuration": "./language-configuration/x.json"}
            """),
        VscodeClient.language(pack));
    assertEquals(new JsonObject(), VscodeClient.languageConfiguration(EditorHints.NONE));
  }
}
