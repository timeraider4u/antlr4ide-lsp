package io.github.antlr4ide.lsp.generator;

import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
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

  static GrammarModel letModel() {
    return new GrammarReader().read(let());
  }

  static GrammarModel calcModel() {
    return new GrammarReader().read(calc());
  }
}
