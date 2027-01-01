package io.github.antlr4ide.lsp.testkit;

import io.github.antlr4ide.lsp.core.TextPositions;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensLegend;

/**
 * The text formats of the expected files for highlighting and outline. Lines and columns are
 * 1-based, as editors show them.
 *
 * <p>{@code foo.config.highlight}, one token per line: {@code line:column type text}, for example
 * {@code 4:1 variable CONFIG_LOCALVERSION}.
 *
 * <p>{@code foo.config.outline}, one symbol per line, indented two spaces per level: {@code name
 * kind line:column}, where the position is that of the name.
 */
public final class Expectations {

  public static final String HIGHLIGHT_SUFFIX = ".highlight";
  public static final String OUTLINE_SUFFIX = ".outline";
  public static final String COMPLETION_SUFFIX = ".completion.json";
  public static final String NAVIGATION_SUFFIX = ".navigation.json";
  public static final String TOKENS_SUFFIX = ".tokens.json";
  public static final String TREE_SUFFIX = ".tree";

  private Expectations() {}

  public static List<String> highlight(
      SemanticTokens tokens, SemanticTokensLegend legend, String text) {
    var positions = new TextPositions(text);
    var lines = new ArrayList<String>();
    List<Integer> data = tokens.getData();
    int line = 0;
    int start = 0;
    for (int i = 0; i + 4 < data.size(); i += 5) {
      int deltaLine = data.get(i);
      line += deltaLine;
      start = deltaLine == 0 ? start + data.get(i + 1) : data.get(i + 1);
      int length = data.get(i + 2);
      String type = legend.getTokenTypes().get(data.get(i + 3));
      String lineText = positions.line(line);
      String tokenText =
          lineText.substring(
              Math.min(start, lineText.length()), Math.min(start + length, lineText.length()));
      lines.add((line + 1) + ":" + (start + 1) + " " + type + " " + escape(tokenText));
    }
    return lines;
  }

  public static List<String> outline(List<DocumentSymbol> symbols) {
    var lines = new ArrayList<String>();
    outline(symbols, "", lines);
    return lines;
  }

  private static void outline(List<DocumentSymbol> symbols, String indent, List<String> lines) {
    for (DocumentSymbol symbol : symbols) {
      var at = symbol.getSelectionRange().getStart();
      lines.add(
          indent
              + symbol.getName()
              + " "
              + symbol.getKind().name().toLowerCase(Locale.ROOT)
              + " "
              + (at.getLine() + 1)
              + ":"
              + (at.getCharacter() + 1));
      if (symbol.getChildren() != null) {
        outline(symbol.getChildren(), indent + "  ", lines);
      }
    }
  }

  static String escape(String text) {
    // Only tabs, so lines stay readable. Both sides of a comparison are formatted alike.
    return text.replace("\t", "\\t");
  }
}
