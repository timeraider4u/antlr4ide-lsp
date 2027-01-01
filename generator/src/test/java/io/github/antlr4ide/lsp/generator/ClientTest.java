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

  /** A language with the Let grammar. */
  static Language letPack(String id, String... filePatterns) {
    return new Language(id, TestGrammars.let(), List.of(filePatterns));
  }

  private static JsonObject json(Path file) throws IOException {
    return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
  }

  private static ClientRequest request(Path dir, List<Language> languages, String version) {
    return new ClientRequest(
        "vscode",
        languages,
        dir.resolve("out"),
        dir.resolve("settings"),
        "Let LSP",
        version,
        null,
        null,
        null);
  }

  /** Writes a client for two packs, let and other; returns the report. */
  private static List<String> twoPacks(Path dir) {
    Language let = letPack("let", "*.let", "Letfile", "let-[0-9]*");
    Language other = letPack("other", "*.other");
    return new Generator().client(request(dir, List.of(let, other), "1.2.0"));
  }

  @Test
  void writesTheGeneratedFilesOnly(@TempDir Path dir) throws IOException {
    List<String> report = twoPacks(dir);
    Path out = dir.resolve("out");
    assertEquals(
        List.of(
            "wrote " + out.resolve("package.json"),
            "wrote " + out.resolve("language-configuration/let.json"),
            "wrote " + out.resolve("language-configuration/other.json"),
            "warning: antlr4ide.vscode sets no publisher, so the extension's publisher is"
                + " undefined-publisher; set yours before you publish it"),
        report);

    // The build writes nothing into the project.
    assertFalse(Files.exists(dir.resolve("settings")));

    JsonObject packageJson = json(out.resolve("package.json"));
    assertEquals("let-lsp", packageJson.get("name").getAsString());
    assertEquals("undefined-publisher", packageJson.get("publisher").getAsString());
    assertEquals("let-lsp", packageJson.get("displayName").getAsString());
    assertFalse(packageJson.has("icon"));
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
  void publisherDisplayNameAndIcon(@TempDir Path dir) throws IOException {
    Language let = letPack("let", "*.let");
    Path icon = Files.writeString(dir.resolve("logo.png"), "png");
    var request =
        new ClientRequest(
            "vscode",
            List.of(let),
            dir.resolve("out"),
            null,
            "Let LSP",
            "1.0.0",
            "me",
            "Let!",
            icon);
    List<String> report = new Generator().client(request);
    assertTrue(report.contains("wrote " + dir.resolve("out/icon.png")), report.toString());
    assertTrue(report.stream().noneMatch(line -> line.startsWith("warning: ")), report.toString());

    JsonObject packageJson = json(dir.resolve("out/package.json"));
    assertEquals("me", packageJson.get("publisher").getAsString());
    assertEquals("Let!", packageJson.get("displayName").getAsString());
    assertEquals("icon.png", packageJson.get("icon").getAsString());
    assertEquals(
        "Let!",
        packageJson
            .getAsJsonObject("contributes")
            .getAsJsonObject("configuration")
            .get("title")
            .getAsString());
    // The name stays the prefix of the commands and settings.
    assertEquals(
        JsonParser.parseString("{\"prefix\": \"let-lsp\", \"name\": \"let-lsp\"}"),
        packageJson.get("antlr4ide"));
    assertEquals("png", Files.readString(dir.resolve("out/icon.png")));
  }

  @Test
  void anIconWithoutAnEnding(@TempDir Path dir) throws IOException {
    Path icon = Files.writeString(dir.resolve("logo"), "png");
    var request =
        new ClientRequest(
            "vscode",
            List.of(letPack("let", "*.let")),
            dir.resolve("out"),
            null,
            "x",
            "1",
            "me",
            null,
            icon);
    new Generator().client(request);
    assertEquals("icon", json(dir.resolve("out/package.json")).get("icon").getAsString());
    assertEquals("png", Files.readString(dir.resolve("out/icon")));
  }

  @Test
  void anOwnLanguageConfigurationReplacesTheGuess(@TempDir Path dir) throws IOException {
    Language let = letPack("let", "*.let");
    Language other = letPack("other", "*.other");
    // Comments are allowed, as in VS Code; the file is copied as it is.
    String own = "// mine\n{\"comments\": {\"lineComment\": \"#\"}}\n";
    Path file =
        Files.writeString(
            Files.createDirectories(dir.resolve("settings/let/vscode"))
                .resolve("language-configuration.json"),
            own);

    new Generator().client(request(dir, List.of(let, other), "1.0.0"));
    assertEquals(own, Files.readString(dir.resolve("out/language-configuration/let.json")));
    assertEquals(own, Files.readString(file));
    // The other pack keeps its guess.
    assertEquals(
        "//",
        json(dir.resolve("out/language-configuration/other.json"))
            .getAsJsonObject("comments")
            .get("lineComment")
            .getAsString());
  }

  @Test
  void aSnapshotLosesItsSuffix(@TempDir Path dir) throws IOException {
    Language let = letPack("let", "*.let");
    List<String> report = new Generator().client(request(dir, List.of(let), "0.2.0-SNAPSHOT"));
    assertEquals("0.2.0", json(dir.resolve("out/package.json")).get("version").getAsString());
    assertEquals(
        "note: package.json has the version 0.2.0 without -SNAPSHOT; do not publish this"
            + " extension",
        report.get(report.size() - 1));
  }

  @Test
  void anUnreadableLanguageConfigurationFails(@TempDir Path dir) throws IOException {
    Language let = letPack("let", "*.let");
    // A folder where the pack's own language configuration would be.
    Files.createDirectories(dir.resolve("settings/let/vscode/language-configuration.json"));
    assertThrows(
        UncheckedIOException.class,
        () -> new Generator().client(request(dir, List.of(let), "1.0.0")));
  }

  @Test
  void anIconThatCannotBeCopiedFails(@TempDir Path dir) throws IOException {
    Path icon = Files.writeString(dir.resolve("logo.png"), "png");
    // A folder, not empty, where the icon would go.
    Files.createDirectories(dir.resolve("out/icon.png/x"));
    var request =
        new ClientRequest(
            "vscode",
            List.of(letPack("let", "*.let")),
            dir.resolve("out"),
            null,
            "x",
            "1",
            "me",
            null,
            icon);
    assertThrows(UncheckedIOException.class, () -> new Generator().client(request));
  }

  @Test
  void packageNames() {
    assertEquals("kefax-lsp", VscodeClient.packageName("kefax-lsp"));
    assertEquals("my-lang", VscodeClient.packageName("My Lang"));
    assertEquals("x.y_z", VscodeClient.packageName("-_x.y_z"));
  }

  @Test
  void problems(@TempDir Path dir) throws IOException {
    Language let = letPack("let", "*.let");
    String file = "settings/let/vscode/language-configuration.json";
    Path broken = dir.resolve("broken");
    Files.createDirectories(broken.resolve(file).getParent());
    Files.writeString(broken.resolve(file), "[1]");
    Path invalid = dir.resolve("invalid");
    Files.createDirectories(invalid.resolve(file).getParent());
    Files.writeString(invalid.resolve(file), "{\"a\": ");
    Path missing = dir.resolve("missing.png");
    var generator = new Generator();
    Map<ClientRequest, String> cases =
        Map.of(
            new ClientRequest("emacs", List.of(let), dir, "x", "1"),
            "no client template for emacs; there is one for [vscode]",
            request(dir, List.of(), "1"),
            "no languages given",
            request(dir, List.of(let, let), "1"),
            "antlr4ide.languages.let: a second language with this id",
            request(
                dir, List.of(new Language("x", List.of(dir.resolve("X.g4")), List.of("*.x"))), "1"),
            dir.resolve("X.g4") + ": no such grammar file",
            request(broken, List.of(let), "1"),
            broken.resolve(file) + ": not a JSON object",
            new ClientRequest("vscode", List.of(let), dir, null, "x", "1", null, null, missing),
            "antlr4ide.vscode.icon: " + missing + ": no such file");
    cases.forEach((request, message) -> {
      var e = assertThrows(GeneratorException.class, () -> generator.client(request));
      assertEquals(List.of(message), e.problems());
    });
    var e =
        assertThrows(
            GeneratorException.class, () -> generator.client(request(invalid, List.of(let), "1")));
    assertTrue(
        e.problems().get(0).startsWith(invalid.resolve(file) + ": "), e.problems().toString());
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
