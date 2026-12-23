package io.github.antlr4ide.lsp.core;

import io.github.antlr4ide.lsp.pack.Highlight;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensLegend;

/** Semantic tokens from a pack's highlight table. Only the lexer runs. */
public final class Highlighting {

  /** The protocol's standard token type for each {@link Highlight}, in ordinal order. */
  private static final List<String> TOKEN_TYPES =
      Arrays.stream(Highlight.values()).map(Highlighting::tokenType).toList();

  /** Each highlight's index in the legend. */
  private static final Map<Highlight, Integer> INDEX = new EnumMap<>(Highlight.class);

  static {
    for (Highlight h : Highlight.values()) {
      INDEX.put(h, TOKEN_TYPES.indexOf(tokenType(h)));
    }
  }

  private static String tokenType(Highlight highlight) {
    return switch (highlight) {
      case KEYWORD -> "keyword";
      case NAME -> "variable";
      case STRING -> "string";
      case NUMBER -> "number";
      case COMMENT -> "comment";
      case OPERATOR -> "operator";
      case FUNCTION -> "function";
      case TYPE -> "type";
    };
  }

  public static final SemanticTokensLegend LEGEND =
      new SemanticTokensLegend(TOKEN_TYPES, List.of());

  private Highlighting() {}

  public static SemanticTokens of(LanguagePack pack, String text) {
    Map<Integer, Highlight> table = pack.highlights();
    var data = new ArrayList<Integer>();
    if (table.isEmpty()) {
      return new SemanticTokens(data);
    }
    var lexer = pack.createLexer(CharStreams.fromString(text));
    lexer.removeErrorListeners();
    var positions = new TextPositions(text);

    int previousLine = 0;
    int previousStart = 0;
    for (Token token : lexer.getAllTokens()) {
      Highlight highlight = table.get(token.getType());
      if (highlight == null || token.getText().isEmpty()) {
        continue;
      }
      // Editors need one entry per line, so tokens that span lines are split.
      var start = positions.start(token);
      var end = positions.end(token);
      for (int line = start.getLine(); line <= end.getLine(); line++) {
        int from = line == start.getLine() ? start.getCharacter() : 0;
        int to = line == end.getLine() ? end.getCharacter() : positions.line(line).length();
        if (to <= from) {
          continue;
        }
        int deltaLine = line - previousLine;
        data.add(deltaLine);
        data.add(deltaLine == 0 ? from - previousStart : from);
        data.add(to - from);
        data.add(INDEX.get(highlight));
        data.add(0);
        previousLine = line;
        previousStart = from;
      }
    }
    return new SemanticTokens(data);
  }
}
