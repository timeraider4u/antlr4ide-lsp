package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * What the generator knows about a language's grammars.
 *
 * @param name the language's name: the parser grammar's name without a {@code Parser} ending, such
 *     as {@code Dotconfig} for {@code DotconfigParser}
 * @param parserGrammar the parser or combined grammar file; the config file lies next to it
 * @param parserClass the generated parser class, such as {@code DotconfigParser}
 * @param lexerClass the generated lexer class, such as {@code DotconfigLexer}
 * @param headerPackage the package from the grammar's {@code @header}, or {@code null}
 * @param rules the parser rules, in grammar order
 * @param tokens the token types, in type order, without {@code EOF}
 * @param warnings what ANTLR warned about
 * @param editorHints comment markers, brackets and quotes for editor clients
 */
public record GrammarModel(
    String name,
    Path parserGrammar,
    String parserClass,
    String lexerClass,
    String headerPackage,
    List<ParserRule> rules,
    List<TokenInfo> tokens,
    List<String> warnings,
    EditorHints editorHints) {

  public GrammarModel {
    rules = List.copyOf(rules);
    tokens = List.copyOf(tokens);
    warnings = List.copyOf(warnings);
  }

  public Optional<ParserRule> rule(String ruleName) {
    return rules.stream().filter(r -> r.name().equals(ruleName)).findFirst();
  }

  /** A token by name, or by literal such as {@code 'let'}. */
  public Optional<TokenInfo> token(String key) {
    return tokens.stream().filter(t -> t.name().equals(key) || key.equals(t.literal())).findFirst();
  }

  /** The config file's default place: {@code <name>.antlr4ide.json} next to the parser grammar. */
  public Path defaultConfigFile() {
    return parserGrammar.resolveSibling(name + ".antlr4ide.json");
  }
}
