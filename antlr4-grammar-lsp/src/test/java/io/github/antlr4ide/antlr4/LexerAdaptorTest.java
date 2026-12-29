package io.github.antlr4ide.antlr4;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;
import org.junit.jupiter.api.Test;

/** What the suites do not reach of the lexer's base class from grammars-v4. */
class LexerAdaptorTest {

  private static List<String> tokens(ANTLRv4Lexer lexer) {
    return lexer.getAllTokens().stream()
        .filter(t -> t.getChannel() == Token.DEFAULT_CHANNEL)
        .map(t -> ANTLRv4Lexer.VOCABULARY.getSymbolicName(t.getType()) + " " + t.getText())
        .toList();
  }

  @Test
  void bracketsInsideAnArgumentStayInTheArgument() {
    var lexer = new ANTLRv4Lexer(CharStreams.fromString("grammar T;\nr[int[] a] : 'x' ;\n"));
    List<String> tokens = tokens(lexer);
    assertTrue(tokens.contains("RULE_REF r"), tokens.toString());
    assertTrue(tokens.contains("END_ARGUMENT ]"), tokens.toString());
    assertTrue(tokens.contains("STRING_LITERAL 'x'"), tokens.toString());
    assertTrue(tokens.stream().noneMatch(t -> t.startsWith("null")), tokens.toString());
  }

  @Test
  void resetStartsOutsideAnyRule() {
    String text = "lexer grammar L;\nA : [a-z] ;\n";
    var lexer = new ANTLRv4Lexer(CharStreams.fromString(text));
    List<String> first = tokens(lexer);
    // Stop inside a lexer rule, then reset: the character set is lexed as at the start.
    lexer.reset();
    while (!lexer.nextToken().getText().equals("A")) {
      // Up to the rule's name.
    }
    assertEquals(ANTLRv4Lexer.TOKEN_REF, lexer.getCurrentRuleType());
    lexer.reset();
    assertEquals(Token.INVALID_TYPE, lexer.getCurrentRuleType());
    assertEquals(first, tokens(lexer));
  }
}
