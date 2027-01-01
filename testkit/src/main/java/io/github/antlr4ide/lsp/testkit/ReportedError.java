package io.github.antlr4ide.lsp.testkit;

/**
 * A syntax error the server reports for an example.
 *
 * @param line 1-based line
 * @param column 1-based column, as editors show it
 * @param message the error message
 */
public record ReportedError(int line, int column, String message) {

  @Override
  public String toString() {
    return line + ":" + column + " " + message;
  }
}
