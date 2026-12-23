package io.github.antlr4ide.lsp.pack.antlr4;

import io.github.antlr4ide.lsp.pack.Definition;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.Highlight;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.pack.Reference;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;

/** ANTLR 4 grammar files, with the official grammar from grammars-v4. */
public final class Antlr4Pack implements LanguagePack {

  @Override
  public String id() {
    return "antlr4";
  }

  @Override
  public List<String> filePatterns() {
    return List.of("*.g4");
  }

  @Override
  public Lexer createLexer(CharStream input) {
    return new ANTLRv4Lexer(input);
  }

  @Override
  public Parser createParser(TokenStream tokens) {
    return new ANTLRv4Parser(tokens);
  }

  @Override
  public String startRule() {
    return "grammarSpec";
  }

  /** Words with a fixed meaning, such as {@code grammar} or {@code fragment}. */
  private static final int[] KEYWORDS = {
    ANTLRv4Lexer.OPTIONS, ANTLRv4Lexer.TOKENS, ANTLRv4Lexer.CHANNELS, ANTLRv4Lexer.IMPORT,
    ANTLRv4Lexer.FRAGMENT, ANTLRv4Lexer.LEXER, ANTLRv4Lexer.PARSER, ANTLRv4Lexer.GRAMMAR,
    ANTLRv4Lexer.PROTECTED, ANTLRv4Lexer.PUBLIC, ANTLRv4Lexer.PRIVATE, ANTLRv4Lexer.RETURNS,
    ANTLRv4Lexer.LOCALS, ANTLRv4Lexer.THROWS, ANTLRv4Lexer.CATCH, ANTLRv4Lexer.FINALLY,
    ANTLRv4Lexer.MODE
  };

  private static final int[] STRINGS = {
    ANTLRv4Lexer.STRING_LITERAL,
    ANTLRv4Lexer.UNTERMINATED_STRING_LITERAL,
    ANTLRv4Lexer.LEXER_CHAR_SET
  };

  private static final int[] COMMENTS = {
    ANTLRv4Lexer.DOC_COMMENT, ANTLRv4Lexer.BLOCK_COMMENT, ANTLRv4Lexer.LINE_COMMENT
  };

  private static final int[] OPERATORS = {
    ANTLRv4Lexer.COLON, ANTLRv4Lexer.COLONCOLON, ANTLRv4Lexer.OR, ANTLRv4Lexer.RARROW,
    ANTLRv4Lexer.QUESTION, ANTLRv4Lexer.STAR, ANTLRv4Lexer.PLUS, ANTLRv4Lexer.PLUS_ASSIGN,
    ANTLRv4Lexer.ASSIGN, ANTLRv4Lexer.RANGE, ANTLRv4Lexer.NOT, ANTLRv4Lexer.POUND,
    ANTLRv4Lexer.AT, ANTLRv4Lexer.DOLLAR
  };

  @Override
  public Map<Integer, Highlight> highlights() {
    var table = new HashMap<Integer, Highlight>();
    put(table, KEYWORDS, Highlight.KEYWORD);
    put(table, STRINGS, Highlight.STRING);
    put(table, COMMENTS, Highlight.COMMENT);
    put(table, OPERATORS, Highlight.OPERATOR);
    table.put(ANTLRv4Lexer.RULE_REF, Highlight.FUNCTION);
    table.put(ANTLRv4Lexer.TOKEN_REF, Highlight.TYPE);
    table.put(ANTLRv4Lexer.INT, Highlight.NUMBER);
    return table;
  }

  private static void put(Map<Integer, Highlight> table, int[] types, Highlight highlight) {
    for (int type : types) {
      table.put(type, highlight);
    }
  }

  @Override
  public List<Definition> definitions() {
    return List.of(
        Definition.of(
            ANTLRv4Parser.RULE_grammarDecl,
            DefinitionKind.MODULE,
            ANTLRv4Lexer.RULE_REF,
            ANTLRv4Lexer.TOKEN_REF),
        new Definition(
            ANTLRv4Parser.RULE_parserRuleSpec, ANTLRv4Lexer.RULE_REF, DefinitionKind.FUNCTION),
        new Definition(
            ANTLRv4Parser.RULE_lexerRuleSpec, ANTLRv4Lexer.TOKEN_REF, DefinitionKind.CONSTANT),
        Definition.of(
            ANTLRv4Parser.RULE_modeSpec,
            DefinitionKind.CLASS,
            ANTLRv4Lexer.RULE_REF,
            ANTLRv4Lexer.TOKEN_REF),
        Definition.of(
                ANTLRv4Parser.RULE_tokensSpec,
                DefinitionKind.CONSTANT,
                ANTLRv4Lexer.RULE_REF,
                ANTLRv4Lexer.TOKEN_REF)
            .eachName(),
        Definition.of(
                ANTLRv4Parser.RULE_channelsSpec,
                DefinitionKind.ENUM_MEMBER,
                ANTLRv4Lexer.RULE_REF,
                ANTLRv4Lexer.TOKEN_REF)
            .eachName());
  }

  @Override
  public List<Reference> references() {
    return List.of(
        Reference.of(ANTLRv4Parser.RULE_ruleref, ANTLRv4Lexer.RULE_REF).to(DefinitionKind.FUNCTION),
        Reference.of(ANTLRv4Parser.RULE_terminalDef, ANTLRv4Lexer.TOKEN_REF)
            .to(DefinitionKind.CONSTANT),
        // -> type(X), pushMode(M), channel(C)
        Reference.of(
                ANTLRv4Parser.RULE_lexerCommandExpr, ANTLRv4Lexer.RULE_REF, ANTLRv4Lexer.TOKEN_REF)
            .to(DefinitionKind.CONSTANT, DefinitionKind.CLASS, DefinitionKind.ENUM_MEMBER));
  }
}
