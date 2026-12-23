package io.github.antlr4ide.lsp.core.completion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.antlr4ide.lsp.core.completion.C3TestSupport.CountingErrorListener;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tests of changes made in the port, beyond the antlr4-c3 test suite. */
class CodeCompletionCoreTest {

  @Test
  void ignoredTokensOfOneInstanceDoNotChangeAnother() {
    for (boolean ignoringFirst : List.of(true, false)) {
      for (int run = 0; run < 2; run++) {
        boolean ignoring = (run == 0) == ignoringFirst;
        var parser =
            C3TestSupport.parser(
                "var c = a", ExprLexer::new, ExprParser::new, new CountingErrorListener());
        parser.expression();
        var core = new CodeCompletionCore(parser);
        if (ignoring) {
          core.setIgnoredTokens(Set.of(ExprLexer.ID));
        }
        var following = core.collectCandidates(0).tokens.get(ExprLexer.VAR);
        assertEquals(
            ignoring ? List.of() : List.of(ExprLexer.ID, ExprLexer.EQUAL),
            following,
            "ignoring ID: " + ignoring + ", ignoring first: " + ignoringFirst);
      }
    }
  }

  @Test
  void longestCommonPrefix() {
    assertEquals(
        List.of(1, 2), CodeCompletionCore.longestCommonPrefix(List.of(1, 2, 3), List.of(1, 2, 4)));
    assertEquals(List.of(), CodeCompletionCore.longestCommonPrefix(List.of(1), List.of(2)));
    assertEquals(List.of(), CodeCompletionCore.longestCommonPrefix(null, List.of(2)));
  }
}
