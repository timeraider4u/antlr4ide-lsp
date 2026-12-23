package io.github.antlr4ide.lsp.generator;

import java.util.regex.Pattern;

/**
 * A token type of the grammar.
 *
 * @param name the name, such as {@code NAME}, or {@code T__0} for a literal used only in a combined
 *     grammar's parser rules
 * @param type the token type
 * @param literal the literal as the grammar writes it, such as {@code '='}, or {@code null} if the
 *     token has none
 */
public record TokenInfo(String name, int type, String literal) {

  private static final Pattern IMPLICIT = Pattern.compile("T__\\d+");

  /** Whether ANTLR made up the name, for a literal in a combined grammar's parser rules. */
  public boolean implicit() {
    return IMPLICIT.matcher(name).matches();
  }

  /** How the config file names the token: by its literal if ANTLR made up the name. */
  public String key() {
    return implicit() && literal != null ? literal : name;
  }

  /** The literal without quotes, or {@code null}. Escape sequences are kept as written. */
  public String literalText() {
    if (literal == null || literal.length() < 2) {
      return null;
    }
    return literal.substring(1, literal.length() - 1);
  }
}
