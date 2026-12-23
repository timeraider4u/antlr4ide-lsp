package io.github.antlr4ide.lsp.core.completion;

import java.io.IOException;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.TokenStream;

/**
 * Expr parsers with broken start rules, to test how core reports a pack's mistakes. They live in
 * this package so that core, in another one, cannot reach the private class.
 */
public final class OddParsers {

  private OddParsers() {}

  /** A parser whose start rule {@code start} is public, but in a class core cannot reach. */
  public static Parser unreachable(TokenStream tokens) {
    return new Unreachable(tokens);
  }

  /**
   * A parser whose start rules {@code failsUnchecked} and {@code failsChecked} throw an unchecked
   * and a checked exception.
   */
  public static Parser throwing(TokenStream tokens) {
    return new Throwing(tokens);
  }

  private static final class Unreachable extends ExprParser {
    Unreachable(TokenStream tokens) {
      super(tokens);
    }

    // Called by core through reflection; public on purpose, as a pack's rule would be.
    @SuppressWarnings({"unused", "EffectivelyPrivate"})
    public ParserRuleContext start() {
      return expression();
    }
  }

  /** Public, so core can call its rules. */
  public static final class Throwing extends ExprParser {
    Throwing(TokenStream tokens) {
      super(tokens);
    }

    public ParserRuleContext failsUnchecked() {
      throw new IllegalStateException("unchecked");
    }

    public ParserRuleContext failsChecked() throws IOException {
      throw new IOException("checked");
    }
  }
}
