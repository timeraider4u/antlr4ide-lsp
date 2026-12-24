package io.github.antlr4ide.lsp.pack;

import java.util.List;
import java.util.Map;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;

/**
 * Everything that differs between languages. The core does the rest.
 *
 * <p>A pack registers itself for {@link java.util.ServiceLoader} in {@code
 * META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack}. The core finds every pack on its
 * class path at startup.
 *
 * <p>This interface is stable: four packs use it, two converted from hand-written code and two
 * created with the generator, and the generator's packs needed no change to it. New methods come
 * only as default methods, so a pack written against it keeps compiling and working.
 */
public interface LanguagePack {

  /** A short, unique, lower-case id, for example {@code dotconfig} or {@code antlr4}. */
  String id();

  /**
   * File names or glob patterns this pack handles, matched against the file name only, for example
   * {@code .config} or {@code *.g4}.
   */
  List<String> filePatterns();

  /** Creates the generated lexer for the given input. */
  Lexer createLexer(CharStream input);

  /** Creates the generated parser for the given tokens. */
  Parser createParser(TokenStream tokens);

  /** The name of the parser rule that matches a whole file, for example {@code grammarSpec}. */
  String startRule();

  /**
   * How tokens are highlighted, by token type, for example {@code DotconfigLexer.NAME}. Tokens of
   * other types keep the editor's default colour. Put comments on a hidden channel rather than
   * skipping them, or they cannot be highlighted.
   */
  default Map<Integer, Highlight> highlights() {
    return Map.of();
  }

  /** The rules that define names. Without them the outline stays empty. */
  default List<Definition> definitions() {
    return List.of();
  }

  /**
   * The rules that use names. With them, go to definition, find references and rename work, and
   * completion offers defined names where a use may come next.
   */
  default List<Reference> references() {
    return List.of();
  }

  /**
   * Characters after which the editor asks for completion without being prompted, for example
   * {@code =} so that values are offered right after {@code CONFIG_FOO=}. Typing a letter always
   * asks.
   */
  default List<String> completionTriggerCharacters() {
    return List.of();
  }
}
