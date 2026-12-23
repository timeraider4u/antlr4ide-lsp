package io.github.antlr4ide.lsp.core;

import java.util.List;
import java.util.Optional;
import org.antlr.v4.runtime.Token;
import org.eclipse.lsp4j.Position;

/**
 * What completion works on at the caret: the token it continues or comes before, and the part of a
 * word already typed, which completion filters by and replaces.
 *
 * @param token the token at the caret (see {@link #caretToken})
 * @param caretIndex the caret as a code point index
 * @param prefix what is already typed of the word at the caret, possibly empty
 * @param replaceStart where the text a completion replaces starts
 */
record CaretWord(Token token, int caretIndex, String prefix, Position replaceStart) {

  /** The caret word, or empty if the caret is inside a comment, where nothing is completed. */
  static Optional<CaretWord> find(List<Token> tokens, TextPositions positions, Position caret) {
    int caretIndex = positions.codePointIndex(caret);
    if (insideComment(tokens, caretIndex)) {
      return Optional.empty();
    }
    Token token = caretToken(tokens, caretIndex);
    if (token.getType() != Token.EOF && token.getStartIndex() < caretIndex) {
      int length = caretIndex - token.getStartIndex();
      String prefix = token.getText().substring(0, token.getText().offsetByCodePoints(0, length));
      return Optional.of(new CaretWord(token, caretIndex, prefix, positions.start(token)));
    }
    // A half-typed word may not be a token yet, for example when the lexer only knows whole
    // keywords and drops "IP" as an error. Its letters still filter the list.
    String line = positions.line(caret.getLine());
    int end = Math.min(caret.getCharacter(), line.length());
    int start = end;
    while (start > 0 && isWordCharacter(line.codePointBefore(start))) {
      start -= Character.charCount(line.codePointBefore(start));
    }
    return Optional.of(
        new CaretWord(
            token, caretIndex, line.substring(start, end), new Position(caret.getLine(), start)));
  }

  /**
   * Where the word being typed starts, as a code point index. Errors from there on do not count.
   */
  int typedFrom() {
    return Math.min(token.getStartIndex(), caretIndex - prefix.codePointCount(0, prefix.length()));
  }

  /**
   * Whether the caret is inside a comment. A comment runs to the end of its line, so the caret
   * right after it is still inside. Whitespace, also hidden, does not count.
   */
  private static boolean insideComment(List<Token> tokens, int caretIndex) {
    for (Token token : tokens) {
      if (token.getChannel() != Token.DEFAULT_CHANNEL
          && !token.getText().isBlank()
          && token.getStartIndex() < caretIndex
          && caretIndex <= token.getStopIndex() + (endsWithLineBreak(token) ? 0 : 1)) {
        return true;
      }
    }
    return false;
  }

  /**
   * The token completion works on: the one the caret is in, or just after if it is a word (so that
   * "CONFIG_A=y|" completes "y"), otherwise the next one on the default channel.
   */
  static Token caretToken(List<Token> tokens, int caretIndex) {
    for (Token token : tokens) {
      if (token.getChannel() != Token.DEFAULT_CHANNEL) {
        continue;
      }
      if (token.getType() == Token.EOF || token.getStartIndex() >= caretIndex) {
        return token;
      }
      int end = token.getStopIndex() + 1;
      if (caretIndex < end || (caretIndex == end && endsWithWordCharacter(token))) {
        return token;
      }
    }
    return tokens.getLast();
  }

  private static boolean endsWithWordCharacter(Token token) {
    String text = token.getText();
    return text != null && !text.isEmpty() && isWordCharacter(text.codePointBefore(text.length()));
  }

  static boolean isWordCharacter(int codePoint) {
    return Character.isLetterOrDigit(codePoint) || codePoint == '_';
  }

  private static boolean endsWithLineBreak(Token token) {
    String text = token.getText();
    return text.endsWith("\n") || text.endsWith("\r");
  }
}
