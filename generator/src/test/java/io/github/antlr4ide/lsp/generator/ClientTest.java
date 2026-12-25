package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClientTest {

  /** The Let grammar with a config file, in a pack project laid out as the scaffold does. */
  static Path letPack(Path dir, String id, String filePatterns) throws IOException {
    Path antlr = Files.createDirectories(dir.resolve("pack-" + id + "/src/main/antlr"));
    Files.copy(TestGrammars.let().get(0), antlr.resolve("Let.g4"));
    return Files.writeString(
        antlr.resolve("Let.antlr4ide.json"),
        """
        {"id": "%s", "filePatterns": %s, "startRule": "prog"}
        """
            .formatted(id, filePatterns));
  }

  private static JsonObject json(Path dir, String file) throws IOException {
    return JsonParser.parseString(Files.readString(dir.resolve(file))).getAsJsonObject();
  }

  /** Writes a client for two packs, let and other, into dir/client; returns the report. */
  private static List<String> twoPacks(Path dir) throws IOException {
    Path let = letPack(dir, "let", "[\"*.let\", \"Letfile\", \"let-[0-9]*\"]");
    Path other = letPack(dir, "other", "[\"*.other\"]");
    return new Generator()
        .client(
            new ClientRequest(
                "vscode", List.of(let, other), dir.resolve("client"), null, null, false));
  }

  @Test
  void writesAClientForSeveralPacks(@TempDir Path dir) throws IOException {
    List<String> report = twoPacks(dir);
    Path client = dir.resolve("client");
    List<String> expected =
        List.of(
            "package.json",
            "language-configuration/let.json",
            "language-configuration/other.json",
            "src/extension.ts",
            "build.gradle.kts",
            "tsconfig.json",
            ".vscodeignore",
            ".gitignore",
            "README.md");
    assertEquals(expected.stream().map(f -> "wrote " + client.resolve(f)).toList(), report);

    JsonObject packageJson = json(client, "package.json");
    assertEquals("let-vscode", packageJson.get("name").getAsString());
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
        "let.restartServer",
        contributes
            .getAsJsonArray("commands")
            .get(0)
            .getAsJsonObject()
            .get("command")
            .getAsString());
    assertTrue(
        contributes
            .getAsJsonObject("configuration")
            .getAsJsonObject("properties")
            .has("let.java.home"));
    String clientVersion =
        packageJson
            .getAsJsonObject("dependencies")
            .get("antlr4ide-lsp-vscode-client")
            .getAsString();
    assertEquals(
        "^" + Templates.versions().getProperty("npm.antlr4ide-lsp-vscode-client"), clientVersion);
    assertEquals(
        Templates.versions().getProperty("npm.typescript"),
        packageJson.getAsJsonObject("devDependencies").get("typescript").getAsString());
  }

  @Test
  void languageConfigurationExtensionAndBuild(@TempDir Path dir) throws IOException {
    twoPacks(dir);
    Path client = dir.resolve("client");
    assertEquals(
        JsonParser.parseString(
            """
            {"comments": {"lineComment": "//"}, "brackets": [["(", ")"]],
             "autoClosingPairs": [{"open": "(", "close": ")"},
                                  {"open": "\\"", "close": "\\"", "notIn": ["string", "comment"]}],
             "surroundingPairs": [["(", ")"], ["\\"", "\\""]]}
            """),
        json(client, "language-configuration/let.json"));

    String extension = Files.readString(client.resolve("src/extension.ts"));
    assertTrue(extension.contains("    prefix: \"let\",\n"), extension);
    assertTrue(extension.contains("    languages: [\"let\", \"other\"],\n"), extension);
    String build = Files.readString(client.resolve("build.gradle.kts"));
    assertTrue(
        build.contains(
            "    server(project(\":pack-let\"))\n    server(project(\":pack-other\"))\n"),
        build);
    assertTrue(
        build.contains("antlr4ide-lsp-core:" + Templates.versions().getProperty("version")), build);
  }

  @Test
  void nameAndPrefixAndSkippedFiles(@TempDir Path dir) throws IOException {
    Path let = letPack(dir, "let", "[\"*.let\"]");
    Path client = dir.resolve("client");
    var generator = new Generator();
    generator.client(new ClientRequest("vscode", List.of(let), client, "lets", "letide", false));
    assertEquals("lets", json(client, "package.json").get("name").getAsString());
    assertTrue(Files.readString(client.resolve("src/extension.ts")).contains("prefix: \"letide\""));
    Files.writeString(client.resolve("src/extension.ts"), "// edited\n");

    List<String> again =
        generator.client(new ClientRequest("vscode", List.of(let), client, null, null, false));
    assertTrue(again.stream().allMatch(line -> line.startsWith("skipped ")), again.toString());
    assertEquals("// edited\n", Files.readString(client.resolve("src/extension.ts")));

    generator.client(new ClientRequest("vscode", List.of(let), client, null, null, true));
    assertEquals("let-vscode", json(client, "package.json").get("name").getAsString());
  }

  @Test
  void problems(@TempDir Path dir) throws IOException {
    Path let = letPack(dir, "let", "[\"*.let\"]");
    var generator = new Generator();
    Map<ClientRequest, String> cases =
        Map.of(
            new ClientRequest("emacs", List.of(let), dir, null, null, false),
            "no client template for emacs; there is one for [vscode]",
            new ClientRequest("vscode", List.of(), dir, null, null, false),
            "no config files given",
            new ClientRequest("vscode", List.of(let, let), dir, null, null, false),
            let + ": a second pack with the id let",
            new ClientRequest(
                "vscode",
                List.of(Files.writeString(dir.resolve("X.antlr4ide.json"), "{}")),
                dir,
                null,
                null,
                false),
            dir.resolve("X.antlr4ide.json") + ": no .g4 grammar next to it");
    cases.forEach((request, message) -> {
      var e = assertThrows(GeneratorException.class, () -> generator.client(request));
      assertEquals(List.of(message), e.problems());
    });
  }

  @Test
  void gradleProject() {
    assertEquals(
        ":calc", Generator.gradleProject(Path.of("/r/calc/src/main/antlr/Calc.antlr4ide.json")));
    assertEquals(
        ":kefax-lsp",
        Generator.gradleProject(
            Path.of("/r/kefax-lsp/src/main/antlr/kbuild/Kbuild.antlr4ide.json")));
    assertEquals(":", Generator.gradleProject(Path.of("/r/grammars/Kbuild.antlr4ide.json")));
    assertEquals(":", Generator.gradleProject(Path.of("/Kbuild.antlr4ide.json")));
    assertEquals(":", Generator.gradleProject(Path.of("/src/main/antlr/Kbuild.antlr4ide.json")));
  }

  @Test
  void languageWithoutAnyPattern() {
    var pack = new VscodeClient.Pack("x", "X", List.of(), EditorHints.NONE, ":");
    assertEquals(
        JsonParser.parseString(
            """
            {"id": "x", "aliases": ["X", "x"], "configuration": "./language-configuration/x.json"}
            """),
        VscodeClient.language(pack));
    assertEquals(new JsonObject(), VscodeClient.languageConfiguration(EditorHints.NONE));
  }
}
