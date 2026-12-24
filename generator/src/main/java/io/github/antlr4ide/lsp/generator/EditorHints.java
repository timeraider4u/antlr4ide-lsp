package io.github.antlr4ide.lsp.generator;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.antlr.v4.parse.ANTLRParser;
import org.antlr.v4.tool.Grammar;
import org.antlr.v4.tool.Rule;
import org.antlr.v4.tool.ast.GrammarAST;

/**
 * What an editor needs besides the server: comment markers for toggling comments, bracket pairs and
 * quote characters. Guessed from the lexer rules, and only where the rule says it plainly; anything
 * unclear is left out, and the scaffolded file is edited by hand.
 *
 * @param lineComment what starts a line comment, such as {@code #}, or {@code null}
 * @param blockComment the start and end of a block comment, such as {@code /*} and its end, or
 *     empty
 * @param brackets pairs such as {@code (} and {@code )} that are both tokens of the grammar
 * @param quotes the characters that start a string token, such as {@code "}
 */
public record EditorHints(
    String lineComment,
    List<String> blockComment,
    List<List<String>> brackets,
    List<String> quotes) {

  private static final List<List<String>> BRACKETS =
      List.of(List.of("{", "}"), List.of("[", "]"), List.of("(", ")"));

  public EditorHints {
    blockComment = List.copyOf(blockComment);
    brackets = brackets.stream().map(List::copyOf).toList();
    quotes = List.copyOf(quotes);
  }

  /** No hints, for a grammar without lexer rules. */
  static final EditorHints NONE = new EditorHints(null, List.of(), List.of(), List.of());

  /**
   * Reads the hints from a lexer grammar (or a combined grammar's implicit lexer) and the tokens'
   * literals.
   */
  static EditorHints of(Grammar lexer, List<TokenInfo> tokens) {
    Set<String> literals = new LinkedHashSet<>();
    tokens.stream().map(TokenInfo::literalText).filter(t -> t != null).forEach(literals::add);
    List<List<String>> brackets =
        BRACKETS.stream().filter(pair -> literals.containsAll(pair)).toList();
    var found = new Found();
    for (Rule rule : lexer.rules.values()) {
      if (rule.isFragment()) {
        continue;
      }
      Set<String> parts = Guesses.nameParts(rule.name);
      for (List<GrammarAST> alt : alternatives(lexer, rule)) {
        if (parts.contains("COMMENT")) {
          found.comment(alt);
        } else if (parts.contains("STRING") || parts.contains("STR")) {
          found.string(alt);
        }
      }
    }
    return new EditorHints(
        found.lineComment, found.blockComment, brackets, List.copyOf(found.quotes));
  }

  /** What the lexer rules gave so far. */
  private static final class Found {
    private String lineComment;
    private List<String> blockComment = List.of();
    private final Set<String> quotes = new LinkedHashSet<>();

    /**
     * Keeps the shortest markers: {@code //} rather than {@code ///}, {@code /*} rather than {@code
     * /**}.
     */
    void comment(List<GrammarAST> alt) {
      String line = lineCommentStart(alt);
      if (line != null && (lineComment == null || line.length() < lineComment.length())) {
        lineComment = line;
      }
      List<String> block = blockCommentEnds(alt);
      if (!block.isEmpty()
          && (blockComment.isEmpty() || block.get(0).length() < blockComment.get(0).length())) {
        blockComment = block;
      }
    }

    void string(List<GrammarAST> alt) {
      String start = literal(alt.get(0));
      if ("\"".equals(start) || "'".equals(start)) {
        quotes.add(start);
      }
    }
  }

  /** {@code '#' ~[\r\n]*}: a literal, then anything but a line end. */
  private static String lineCommentStart(List<GrammarAST> alt) {
    if (alt.size() < 2 || alt.get(1).getType() != ANTLRParser.CLOSURE) {
      return null;
    }
    String start = literal(alt.get(0));
    String rest = alt.get(1).toStringTree();
    return start != null && rest.contains("\\n") ? start : null;
  }

  /** {@code '/*' .*? ('*' '/' | EOF)}: a literal, anything, then a literal or a choice with one. */
  private static List<String> blockCommentEnds(List<GrammarAST> alt) {
    if (alt.size() < 3) {
      return List.of();
    }
    String start = literal(alt.get(0));
    String end = literal(alt.get(alt.size() - 1));
    if (end == null && alt.get(alt.size() - 1).getType() == ANTLRParser.BLOCK) {
      end = firstLiteralChoice(alt.get(alt.size() - 1));
    }
    return start != null && end != null ? List.of(start, end) : List.of();
  }

  private static String firstLiteralChoice(GrammarAST block) {
    for (int i = 0; i < block.getChildCount(); i++) {
      GrammarAST alt = (GrammarAST) block.getChild(i);
      if (alt.getChildCount() == 1) {
        String literal = literal((GrammarAST) alt.getChild(0));
        if (literal != null) {
          return literal;
        }
      }
    }
    return null;
  }

  /**
   * The elements of each alternative. An alternative that is only another rule, as in {@code
   * LINE_COMMENT : LineComment -> channel(HIDDEN)}, is that rule's first alternative.
   */
  private static List<List<GrammarAST>> alternatives(Grammar lexer, Rule rule) {
    var alts = new ArrayList<List<GrammarAST>>();
    for (int i = 1; i <= rule.numberOfAlts; i++) {
      List<GrammarAST> elements = elements(rule.alt[i].ast);
      if (elements.size() == 1 && elements.get(0).getType() == ANTLRParser.TOKEN_REF) {
        Rule target = lexer.getRule(elements.get(0).getText());
        if (target != null && target.numberOfAlts > 0) {
          elements = elements(target.alt[1].ast);
        }
      }
      if (!elements.isEmpty()) {
        alts.add(elements);
      }
    }
    return alts;
  }

  private static List<GrammarAST> elements(GrammarAST alt) {
    GrammarAST node = alt;
    // X : a b -> skip ; has the elements under a LEXER_ALT_ACTION.
    if (node.getType() == ANTLRParser.LEXER_ALT_ACTION) {
      node = (GrammarAST) node.getChild(0);
    }
    var elements = new ArrayList<GrammarAST>();
    for (int i = 0; i < node.getChildCount(); i++) {
      elements.add((GrammarAST) node.getChild(i));
    }
    return elements;
  }

  /** The text of a literal such as {@code '#'}, without quotes and escapes. */
  private static String literal(GrammarAST node) {
    if (node.getType() != ANTLRParser.STRING_LITERAL) {
      return null;
    }
    String quoted = node.getText();
    return quoted.substring(1, quoted.length() - 1).replace("\\'", "'").replace("\\\\", "\\");
  }
}
