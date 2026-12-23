package io.github.antlr4ide.lsp.core.completion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.antlr4ide.lsp.core.completion.C3TestSupport.CountingErrorListener;
import java.util.List;
import java.util.Set;
import org.antlr.v4.runtime.ParserRuleContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The Whitebox grammar tests of antlr4-c3 3.4.3 (tests/CodeCompletionCore.spec.ts), ported one to
 * one: same grammar, inputs, caret positions and expected candidates.
 */
class WhiteboxGrammarTest {

  private WhiteboxParser parser(String input, CountingErrorListener errors) {
    return C3TestSupport.parser(input, WhiteboxLexer::new, WhiteboxParser::new, errors);
  }

  @Test
  void caretAtTransitionToRuleWithNonExhaustiveFollowSet() {
    var errors = new CountingErrorListener();
    var parser = parser("LOREM ", errors);
    ParserRuleContext ctx = parser.test1();
    assertEquals(1, errors.errorCount);

    var candidates = new CodeCompletionCore(parser).collectCandidates(1, ctx);

    assertEquals(
        Set.of(
            WhiteboxLexer.IPSUM,
            WhiteboxLexer.DOLOR,
            WhiteboxLexer.SIT,
            WhiteboxLexer.AMET,
            WhiteboxLexer.CONSECTETUR),
        candidates.tokens.keySet());
  }

  @Test
  void caretAtTransitionToRuleWithEmptyFollowSet() {
    var errors = new CountingErrorListener();
    var parser = parser("LOREM ", errors);
    ParserRuleContext ctx = parser.test2();
    assertEquals(1, errors.errorCount);

    var candidates = new CodeCompletionCore(parser).collectCandidates(1, ctx);

    assertEquals(
        Set.of(
            WhiteboxLexer.IPSUM,
            WhiteboxLexer.DOLOR,
            WhiteboxLexer.SIT,
            WhiteboxLexer.AMET,
            WhiteboxLexer.CONSECTETUR),
        candidates.tokens.keySet());
  }

  @Test
  void caretAtOptionalToken() {
    var errors = new CountingErrorListener();
    var parser = parser("LOREM ", errors);
    ParserRuleContext ctx = parser.test3();
    assertEquals(1, errors.errorCount);

    var candidates = new CodeCompletionCore(parser).collectCandidates(1, ctx);

    assertEquals(
        Set.of(WhiteboxLexer.IPSUM, WhiteboxLexer.DOLOR, WhiteboxLexer.SIT, WhiteboxLexer.AMET),
        candidates.tokens.keySet());
  }

  @ParameterizedTest
  @ValueSource(strings = {"test4", "test5", "test6", "test7"})
  void caretAtOneOfMultiplePossibleStates(String rule) throws ReflectiveOperationException {
    var parser = parser("LOREM IPSUM ", new CountingErrorListener());
    var ctx = (ParserRuleContext) WhiteboxParser.class.getMethod(rule).invoke(parser);

    var candidates = new CodeCompletionCore(parser).collectCandidates(2, ctx);

    assertEquals(Set.of(WhiteboxLexer.DOLOR), candidates.tokens.keySet());
    assertEquals(List.of(), candidates.tokens.get(WhiteboxLexer.DOLOR));
  }

  @Test
  void caretAtOneOfMultiplePossibleStatesWithCommonFollowList() {
    var parser = parser("LOREM IPSUM ", new CountingErrorListener());
    ParserRuleContext ctx = parser.test8();

    var candidates = new CodeCompletionCore(parser).collectCandidates(2, ctx);

    assertEquals(Set.of(WhiteboxLexer.DOLOR), candidates.tokens.keySet());
    assertEquals(List.of(WhiteboxLexer.SIT), candidates.tokens.get(WhiteboxLexer.DOLOR));
  }
}
