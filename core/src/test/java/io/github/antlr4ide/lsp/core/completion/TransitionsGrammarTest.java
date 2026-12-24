package io.github.antlr4ide.lsp.core.completion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.core.completion.C3TestSupport.CountingErrorListener;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Wildcard, not-set and predicate transitions, which the antlr4-c3 test grammars do not use: once
 * at the start of a rule (its follow set) and once after a token (the walk through the input).
 */
class TransitionsGrammarTest {

  /** Every token type: a wildcard matches WS too, as upstream gives it. */
  private static final Set<Integer> ALL =
      Set.of(
          TransitionsLexer.ALPHA,
          TransitionsLexer.BETA,
          TransitionsLexer.GAMMA,
          TransitionsLexer.DELTA,
          TransitionsLexer.WS);

  private static TransitionsParser parser(String input) {
    return C3TestSupport.parser(
        input, TransitionsLexer::new, TransitionsParser::new, new CountingErrorListener());
  }

  /** The token candidates at the given token index, walking the given rule over the input. */
  private static Set<Integer> candidates(TransitionsParser parser, int caret, int rule) {
    return new CodeCompletionCore(parser).collectCandidatesFromRule(caret, rule).tokens.keySet();
  }

  @Test
  void wildcardAtRuleStartOffersEveryToken() {
    assertEquals(ALL, candidates(parser(""), 0, TransitionsParser.RULE_startsWithWildcard));
  }

  @Test
  void notSetAtRuleStartOffersEveryOtherToken() {
    assertEquals(
        Set.of(TransitionsLexer.ALPHA, TransitionsLexer.DELTA, TransitionsLexer.WS),
        candidates(parser(""), 0, TransitionsParser.RULE_startsWithNotSet));
  }

  @Test
  void predicateAtRuleStartIsEvaluated() {
    assertEquals(
        Set.of(TransitionsLexer.BETA, TransitionsLexer.GAMMA),
        candidates(parser(""), 0, TransitionsParser.RULE_startsWithPredicate));
  }

  @Test
  void falsePredicateAtRuleStartLeavesItsAlternativeOut() {
    var parser = parser("");
    parser.allowBeta = false;
    // Follow sets are cached per parser and ignored tokens, with the predicates as they were when
    // first computed; ignoring DELTA gives this test a cache entry of its own.
    var core = new CodeCompletionCore(parser);
    core.setIgnoredTokens(Set.of(TransitionsLexer.DELTA));
    assertEquals(
        Set.of(TransitionsLexer.GAMMA),
        core.collectCandidatesFromRule(0, TransitionsParser.RULE_startsWithPredicate)
            .tokens
            .keySet());
  }

  @Test
  void wildcardAtCaretOffersEveryToken() {
    assertEquals(ALL, candidates(parser("alpha "), 1, TransitionsParser.RULE_wildcard));
  }

  @Test
  void wildcardAtCaretGivesWayToAPreferredRule() {
    var core = new CodeCompletionCore(parser("alpha "));
    core.setPreferredRules(Set.of(TransitionsParser.RULE_wildcard));
    var candidates = core.collectCandidatesFromRule(1, TransitionsParser.RULE_wildcard);
    assertTrue(candidates.tokens.isEmpty());
    assertEquals(Set.of(TransitionsParser.RULE_wildcard), candidates.rules.keySet());
  }

  @Test
  void wildcardBeforeCaretMatchesAnyToken() {
    for (String any : new String[] {"alpha", "beta", "delta"}) {
      assertEquals(
          Set.of(TransitionsLexer.GAMMA),
          candidates(parser("alpha " + any + " "), 2, TransitionsParser.RULE_wildcard),
          any);
    }
  }

  @Test
  void notSetAtCaretOffersEveryOtherToken() {
    assertEquals(
        Set.of(TransitionsLexer.ALPHA, TransitionsLexer.DELTA, TransitionsLexer.WS),
        candidates(parser("alpha "), 1, TransitionsParser.RULE_notSet));
  }

  @Test
  void notSetBeforeCaretMatchesOnlyTokensOutsideTheSet() {
    assertEquals(
        Set.of(TransitionsLexer.DELTA),
        candidates(parser("alpha alpha "), 2, TransitionsParser.RULE_notSet));
    assertEquals(Set.of(), candidates(parser("alpha beta "), 2, TransitionsParser.RULE_notSet));
  }

  @Test
  void predicateBeforeCaretDecidesWhetherItsAlternativeIsOffered() {
    var parser = parser("alpha ");
    assertEquals(
        Set.of(TransitionsLexer.BETA, TransitionsLexer.GAMMA),
        candidates(parser, 1, TransitionsParser.RULE_predicate));
    parser.allowBeta = false;
    assertEquals(
        Set.of(TransitionsLexer.GAMMA), candidates(parser, 1, TransitionsParser.RULE_predicate));
  }
}
