package io.github.antlr4ide.lsp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.antlr4ide.lsp.core.completion.ExprParser;
import io.github.antlr4ide.lsp.core.completion.OddParsers;
import java.io.IOException;
import java.util.function.Function;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;
import org.junit.jupiter.api.Test;

/** How a pack whose start rule cannot be called is reported. */
class DocumentParserTest {

  private static final String TEXT = "var a = b";

  /** The Expr pack with another start rule and, if given, another parser. */
  private static ExprPack pack(String startRule, Function<TokenStream, Parser> parser) {
    return new ExprPack() {
      @Override
      public String startRule() {
        return startRule;
      }

      @Override
      public Parser createParser(TokenStream tokens) {
        return parser != null ? parser.apply(tokens) : super.createParser(tokens);
      }
    };
  }

  private static String failure(ExprPack pack) {
    return assertThrows(IllegalStateException.class, () -> DocumentParser.parse(pack, TEXT))
        .getMessage();
  }

  @Test
  void parsesWithTheStartRule() {
    var result = DocumentParser.parse(new ExprPack(), TEXT);
    assertEquals(ExprParser.RULE_expression, result.tree().getRuleIndex());
    assertEquals(0, result.errors().size());
  }

  @Test
  void ruleThatDoesNotExist() {
    assertEquals(
        "Pack 'expr': io.github.antlr4ide.lsp.core.completion.ExprParser has no rule 'nope'",
        failure(pack("nope", null)));
  }

  @Test
  void methodThatIsNotARule() {
    // A public method without parameters that returns something other than a parse tree.
    assertEquals(
        "Pack 'expr': io.github.antlr4ide.lsp.core.completion.ExprParser has no rule"
            + " 'getVocabulary'",
        failure(pack("getVocabulary", null)));
  }

  @Test
  void ruleThatCoreCannotReach() {
    assertEquals(
        "Pack 'expr': rule 'start' is not public", failure(pack("start", OddParsers::unreachable)));
  }

  @Test
  void ruleThatThrowsAnUncheckedExceptionPassesItOn() {
    var pack = pack("failsUnchecked", OddParsers::throwing);
    var thrown = assertThrows(IllegalStateException.class, () -> DocumentParser.parse(pack, TEXT));
    assertEquals("unchecked", thrown.getMessage());
  }

  @Test
  void ruleThatThrowsACheckedExceptionIsWrapped() {
    var pack = pack("failsChecked", OddParsers::throwing);
    var thrown = assertThrows(IllegalStateException.class, () -> DocumentParser.parse(pack, TEXT));
    assertEquals("Pack 'expr': rule 'failsChecked' failed", thrown.getMessage());
    assertInstanceOf(IOException.class, thrown.getCause());
  }
}
