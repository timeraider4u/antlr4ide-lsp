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

  /** Copies grammars into {@code dir}, so that ANTLR writes next to the copies only. */
  static List<Path> copy(Path dir, List<Path> grammars) throws IOException {
    Files.createDirectories(dir);
    var copies = new ArrayList<Path>();
    for (Path grammar : grammars) {
      copies.add(Files.copy(grammar, dir.resolve(grammar.getFileName())));
    }
    return copies;
  }

  /** The let language's entry, with every setting, for these copies of its grammar. */
  static Language let(List<Path> grammars) {
    return new Language("let", grammars, List.of("*.let"), "prog", List.of("="));
  }

  /** The let language's entry for Let.g4 in src/test/resources. */
  static Language letLanguage() {
    return let(let());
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
