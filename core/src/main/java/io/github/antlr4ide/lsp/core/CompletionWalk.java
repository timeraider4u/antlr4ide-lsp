package io.github.antlr4ide.lsp.core;

import io.github.antlr4ide.lsp.core.completion.CodeCompletionCore;
import io.github.antlr4ide.lsp.core.completion.CodeCompletionCore.CandidatesCollection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;

/**
 * Walks the grammar up to the caret with {@link CodeCompletionCore}, and says which tokens and
 * which reference rules may come next.
 *
 * <p>There are two walks: one for tokens, and one where the reference rules are preferred, so the
 * engine reports where a use of a name may start. A single walk would let a reference rule swallow
 * tokens: after "a " in "x = a ", "a" may still become "a()", and the '(' would be lost.
 *
 * <p>The walk cannot get past a syntax error. After one, it starts at the outermost rule around the
 * caret that begins after the last error before the caret, such as the current line.
 *
 * @param tokenTypes the token types that may come next
 * @param referenceRules the reference rules that may start at the caret
 */
record CompletionWalk(Set<Integer> tokenTypes, List<Integer> referenceRules) {

  /**
   * Walks from the start of the file, or after the last error before the typed word.
   *
   * @return the candidates, or empty if no rule around the caret starts after the last error
   */
  static Optional<CompletionWalk> run(
      Parser parser,
      ParserRuleContext tree,
      List<Token> tokens,
      CaretWord caret,
      Set<Integer> referenceRules,
      List<Integer> errorIndexes) {
    int typedFrom = caret.typedFrom();
    int lastError =
        errorIndexes.stream().filter(i -> i < typedFrom).max(Integer::compare).orElse(-1);
    int caretTokenIndex = caret.token().getTokenIndex();

    var core = new CodeCompletionCore(parser);
    var namesCore = new CodeCompletionCore(parser);
    namesCore.setPreferredRules(referenceRules);
    CandidatesCollection candidates;
    CandidatesCollection names = new CandidatesCollection();
    if (lastError < 0) {
      candidates = core.collectCandidatesFromRule(caretTokenIndex, tree.getRuleIndex());
      if (!referenceRules.isEmpty()) {
        names = namesCore.collectCandidatesFromRule(caretTokenIndex, tree.getRuleIndex());
      }
    } else {
      ParserRuleContext context =
          contextAfter(tree, caret.token(), previousDefaultToken(tokens, caret.token()), lastError);
      if (context == null) {
        return Optional.empty();
      }
      candidates = core.collectCandidates(caretTokenIndex, context);
      if (!referenceRules.isEmpty()) {
        names = namesCore.collectCandidates(caretTokenIndex, context);
      }
    }
    // Names only where a reference starts at the caret, not inside one that began earlier.
    List<Integer> startingHere =
        names.rules.entrySet().stream()
            .filter(e -> e.getValue().startTokenIndex() == caretTokenIndex)
            .map(e -> e.getKey())
            .toList();
    return Optional.of(new CompletionWalk(Set.copyOf(candidates.tokens.keySet()), startingHere));
  }

  /**
   * The outermost rule context that holds the caret token, or ends just before it, and starts after
   * {@code lastError}. Null if there is none.
   */
  static ParserRuleContext contextAfter(
      ParserRuleContext ctx, Token caretToken, int previousTokenIndex, int lastError) {
    if (ctx.getStart() == null) {
      return null;
    }
    int start = ctx.getStart().getTokenIndex();
    int stop = ctx.getStop() != null ? ctx.getStop().getTokenIndex() : start;
    boolean around = start <= caretToken.getTokenIndex() && stop >= previousTokenIndex;
    if (!around) {
      return null;
    }
    if (ctx.getStart().getStartIndex() > lastError) {
      return ctx;
    }
    for (int i = 0; i < ctx.getChildCount(); i++) {
      if (ctx.getChild(i) instanceof ParserRuleContext child) {
        ParserRuleContext found = contextAfter(child, caretToken, previousTokenIndex, lastError);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }

  private static int previousDefaultToken(List<Token> tokens, Token caretToken) {
    for (int i = caretToken.getTokenIndex() - 1; i >= 0; i--) {
      if (tokens.get(i).getChannel() == Token.DEFAULT_CHANNEL) {
        return i;
      }
    }
    return caretToken.getTokenIndex();
  }
}
