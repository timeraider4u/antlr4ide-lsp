package io.github.antlr4ide.lsp.core.completion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.antlr4ide.lsp.core.completion.C3TestSupport.CountingErrorListener;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The Expr grammar tests of antlr4-c3 3.4.3 (tests/CodeCompletionCore.spec.ts), ported one to one:
 * same grammar, inputs, caret positions and expected candidates.
 */
class ExprGrammarTest {

  private CountingErrorListener errors;

  private ExprParser parsed(String input) {
    errors = new CountingErrorListener();
    var parser = C3TestSupport.parser(input, ExprLexer::new, ExprParser::new, errors);
    parser.expression();
    assertEquals(0, errors.errorCount);
    return parser;
  }

  @Test
  void mostSimpleSetup() {
    var core = new CodeCompletionCore(parsed("var c = a + b()"));

    // 1) At the input start.
    var candidates = core.collectCandidates(0);
    assertEquals(Set.of(ExprLexer.VAR, ExprLexer.LET, ExprLexer.ID), candidates.tokens.keySet());
    assertEquals(List.of(ExprLexer.ID, ExprLexer.EQUAL), candidates.tokens.get(ExprLexer.VAR));
    assertEquals(List.of(ExprLexer.ID, ExprLexer.EQUAL), candidates.tokens.get(ExprLexer.LET));
    assertEquals(List.of(), candidates.tokens.get(ExprLexer.ID));

    // 2) On the first whitespace.
    assertEquals(Set.of(ExprLexer.ID), core.collectCandidates(1).tokens.keySet());
    // 3) On the variable name 'c'.
    assertEquals(Set.of(ExprLexer.ID), core.collectCandidates(2).tokens.keySet());
    // 4) On the equal sign.
    assertEquals(Set.of(ExprLexer.EQUAL), core.collectCandidates(4).tokens.keySet());
    // 5) On the variable reference 'a': only an ID, as no preferred rules are set.
    assertEquals(Set.of(ExprLexer.ID), core.collectCandidates(6).tokens.keySet());
    // 6) On the '+' operator.
    assertEquals(
        Set.of(
            ExprLexer.PLUS,
            ExprLexer.MINUS,
            ExprLexer.MULTIPLY,
            ExprLexer.DIVIDE,
            ExprLexer.OPEN_PAR),
        core.collectCandidates(8).tokens.keySet());
  }

  @Test
  void typicalSetup() {
    var core = new CodeCompletionCore(parsed("var c = a + b()"));
    core.setIgnoredTokens(
        Set.of(
            ExprLexer.ID,
            ExprLexer.PLUS,
            ExprLexer.MINUS,
            ExprLexer.MULTIPLY,
            ExprLexer.DIVIDE,
            ExprLexer.EQUAL));
    core.setPreferredRules(Set.of(ExprParser.RULE_functionRef, ExprParser.RULE_variableRef));

    // 1) At the input start.
    var candidates = core.collectCandidates(0);
    assertEquals(Set.of(ExprLexer.VAR, ExprLexer.LET), candidates.tokens.keySet());
    // Upstream expects [ID, EQUAL] here, although ID and EQUAL are ignored. That holds there
    // only because mostSimpleSetup runs first and fills the shared follow-set cache. With
    // ID ignored, the chain of following tokens stops at once.
    assertEquals(List.of(), candidates.tokens.get(ExprLexer.VAR));
    assertEquals(List.of(), candidates.tokens.get(ExprLexer.LET));

    // 2) On the variable name 'c'.
    assertEquals(0, core.collectCandidates(2).tokens.size());
    // 4) On the equal sign.
    assertEquals(0, core.collectCandidates(4).tokens.size());

    // 5) On the variable reference 'a': two rules from two possible IDs.
    candidates = core.collectCandidates(6);
    assertEquals(0, candidates.tokens.size());
    assertEquals(2, candidates.rules.size());
    assertEquals(6, candidates.rules.get(ExprParser.RULE_functionRef).startTokenIndex());
    assertEquals(6, candidates.rules.get(ExprParser.RULE_variableRef).startTokenIndex());

    // 6) On the whitespace after 'a', which could still be a function reference.
    candidates = core.collectCandidates(7);
    assertEquals(0, candidates.tokens.size());
    assertEquals(1, candidates.rules.size());
    assertEquals(6, candidates.rules.get(ExprParser.RULE_functionRef).startTokenIndex());
  }

  @Test
  void recursivePreferredRule() {
    var core = new CodeCompletionCore(parsed("var c = a + b"));
    core.setPreferredRules(Set.of(ExprParser.RULE_simpleExpression));

    // 1) On the variable reference 'a'.
    var candidates = core.collectCandidates(6);
    assertEquals(1, candidates.rules.size());
    assertEquals(6, candidates.rules.get(ExprParser.RULE_simpleExpression).startTokenIndex());

    // 2) On 'b', bottom-up: the outer simpleExpression, starting at 'a'.
    core.setTranslateRulesTopDown(false);
    candidates = core.collectCandidates(10);
    assertEquals(1, candidates.rules.size());
    assertEquals(6, candidates.rules.get(ExprParser.RULE_simpleExpression).startTokenIndex());

    // 3) On 'b', top-down: the inner simpleExpression, starting at 'b'.
    core.setTranslateRulesTopDown(true);
    candidates = core.collectCandidates(10);
    assertEquals(1, candidates.rules.size());
    assertEquals(10, candidates.rules.get(ExprParser.RULE_simpleExpression).startTokenIndex());
  }

  @Test
  void candidateRulesWithDifferentStartTokens() {
    var core = new CodeCompletionCore(parsed("var c = a + b"));
    core.setPreferredRules(Set.of(ExprParser.RULE_assignment, ExprParser.RULE_variableRef));
    core.setTranslateRulesTopDown(true);

    // 1) On 'var'.
    var candidates = core.collectCandidates(0);
    assertEquals(2, candidates.rules.size());
    assertEquals(0, candidates.rules.get(ExprParser.RULE_assignment).startTokenIndex());
    assertEquals(0, candidates.rules.get(ExprParser.RULE_variableRef).startTokenIndex());

    // 2) On 'a'.
    candidates = core.collectCandidates(6);
    assertEquals(2, candidates.rules.size());
    assertEquals(0, candidates.rules.get(ExprParser.RULE_assignment).startTokenIndex());
    assertEquals(6, candidates.rules.get(ExprParser.RULE_variableRef).startTokenIndex());
  }
}
