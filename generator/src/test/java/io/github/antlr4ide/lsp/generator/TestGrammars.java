package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The test grammars in src/test/resources. */
final class TestGrammars {

  private TestGrammars() {}

  static Path resource(String name) {
    URL url = TestGrammars.class.getResource("/" + name);
    if (url == null) {
      throw new IllegalArgumentException("no test resource " + name);
    }
    try {
      return Path.of(url.toURI());
    } catch (URISyntaxException e) {
      throw new IllegalStateException(e);
    }
  }

  /** A combined grammar without a package in its header. */
  static List<Path> let() {
    return List.of(resource("let/Let.g4"));
  }

  /** A lexer and a parser grammar, with a package in both headers. */
  static List<Path> calc() {
    return List.of(resource("calc/CalcParser.g4"), resource("calc/CalcLexer.g4"));
  }

  /**
   * Copies grammars into {@code dir}, with the config file next to the parser grammar if there is
   * one, so that a run writes into {@code dir} only.
   */
  static List<Path> copy(Path dir, List<Path> grammars) throws IOException {
    Files.createDirectories(dir);
    var copies = new ArrayList<Path>();
    for (Path grammar : grammars) {
      copies.add(Files.copy(grammar, dir.resolve(grammar.getFileName())));
      String name = grammar.getFileName().toString().replaceFirst("(Parser)?\\.g4$", "");
      Path config = grammar.resolveSibling(name + ".antlr4ide.json");
      if (Files.exists(config) && !Files.exists(dir.resolve(config.getFileName()))) {
        Files.copy(config, dir.resolve(config.getFileName()));
      }
    }
    return copies;
  }

  /** Let.g4 in {@code dir}, with this config file next to it. */
  static List<Path> let(Path dir, String config) throws IOException {
    Files.createDirectories(dir);
    Files.writeString(dir.resolve("Let.antlr4ide.json"), config);
    return List.of(Files.copy(let().get(0), dir.resolve("Let.g4")));
  }

  /** The test settings files: {@code let/highlighting.json} and {@code let/navigation.json}. */
  static Path settings() {
    return resource("settings");
  }

  /**
   * Writes a settings file to {@code dir/settings/<id>/<name>}.
   *
   * @return {@code dir/settings}, the folder a request names
   */
  static Path settings(Path dir, String id, String name, String json) throws IOException {
    Path folder = Files.createDirectories(dir.resolve("settings").resolve(id));
    Files.writeString(folder.resolve(name), json);
    return folder.getParent();
  }

  static GrammarModel letModel() {
    return new GrammarReader().read(let());
  }

  static GrammarModel calcModel() {
    return new GrammarReader().read(calc());
  }
}
