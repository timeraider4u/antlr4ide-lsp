package io.github.antlr4ide.lsp.core.completion;

import io.github.antlr4ide.lsp.core.completion.FollowSets.FollowSetWithPath;
import io.github.antlr4ide.lsp.core.completion.FollowSets.FollowSetsHolder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.antlr.v4.runtime.BufferedTokenStream;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.ATNState;
import org.antlr.v4.runtime.atn.PrecedencePredicateTransition;
import org.antlr.v4.runtime.atn.PredicateTransition;
import org.antlr.v4.runtime.atn.RuleStartState;
import org.antlr.v4.runtime.atn.RuleTransition;
import org.antlr.v4.runtime.atn.Transition;
import org.antlr.v4.runtime.misc.IntervalSet;

/**
 * Finds the tokens and rules that may appear at a token position, by walking the parser's ATN.
 *
 * <p>A Java port of {@code CodeCompletionCore} from antlr4-c3 3.4.3 by Mike Lischke
 * (https://github.com/mike-lischke/antlr4-c3), MIT licence; see THIRD-PARTY-NOTICES. The algorithm
 * is unchanged. Differences from the original:
 *
 * <ul>
 *   <li>The debug printing is left out.
 *   <li>The start rule can be given when no context is passed. The original always starts at rule
 *       0.
 *   <li>Follow sets are cached per ATN and set of ignored tokens. The original caches them per
 *       parser class only, although the tokens that follow a candidate depend on the ignored
 *       tokens: the first caller's ignored tokens decided the result for every later caller. The
 *       cache is also thread-safe here.
 *   <li>Two follow lists for the same token are compared by content, not by object identity.
 * </ul>
 *
 * <p>The follow-set computation lies in {@link FollowSets}, split out only to keep files short; the
 * method bodies there are those of the original class.
 *
 * <p>An instance is not thread-safe. Create one per request; the expensive part, the follow sets,
 * is shared between instances.
 */
public final class CodeCompletionCore {

  /** Where a candidate rule starts and the rules that lead to it. */
  public record CandidateRule(int startTokenIndex, List<Integer> ruleList) {}

  /**
   * The candidates found. A token maps to the tokens that always follow it in the grammar, such as
   * {@code ID '='} after {@code var}; a rule maps to its start token and rule path.
   */
  public static final class CandidatesCollection {
    public final Map<Integer, List<Integer>> tokens = new LinkedHashMap<>();
    public final Map<Integer, CandidateRule> rules = new LinkedHashMap<>();
  }

  private record RuleWithStartToken(int startTokenIndex, int ruleIndex) {}

  private record PipelineEntry(ATNState state, int tokenListIndex) {}

  private final Parser parser;
  private final ATN atn;

  private Set<Integer> ignoredTokens = Set.of();
  private Set<Integer> preferredRules = Set.of();
  private boolean translateRulesTopDown;

  private List<Token> tokens;
  private List<Integer> precedenceStack;
  private int tokenStartIndex;

  /** Rule index, then token list position, to the positions where that rule can end. */
  private final Map<Integer, Map<Integer, Set<Integer>>> shortcutMap = new HashMap<>();

  private CandidatesCollection candidates = new CandidatesCollection();

  /** The follow-set computations, for the ignored tokens of the current call. */
  private FollowSets follow;

  public CodeCompletionCore(Parser parser) {
    this.parser = parser;
    this.atn = parser.getATN();
  }

  /** Tokens that never appear as candidates, such as operators or a generic identifier. */
  public void setIgnoredTokens(Set<Integer> ignoredTokens) {
    this.ignoredTokens = Set.copyOf(ignoredTokens);
  }

  /**
   * Rules that replace the candidate tokens they contain, such as {@code variableRef} instead of
   * {@code ID}, so the caller can propose names instead of a token type.
   */
  public void setPreferredRules(Set<Integer> preferredRules) {
    this.preferredRules = Set.copyOf(preferredRules);
  }

  /**
   * Whether preferred rules are translated top-down (the most specific rule in the call stack wins)
   * or bottom-up (the outermost wins, the default).
   */
  public void setTranslateRulesTopDown(boolean translateRulesTopDown) {
    this.translateRulesTopDown = translateRulesTopDown;
  }

  /** Candidates at a token position, walking from rule 0. */
  public CandidatesCollection collectCandidates(int caretTokenIndex) {
    return collect(caretTokenIndex, null, 0);
  }

  /**
   * Candidates at a token position. The context, if given, limits the walk to that rule and the
   * rules it calls: faster, but candidates outside it are missed.
   *
   * @param caretTokenIndex index in the token stream of the token at the caret
   * @param context the rule to walk, or {@code null} to walk from rule 0
   */
  public CandidatesCollection collectCandidates(int caretTokenIndex, ParserRuleContext context) {
    return collect(caretTokenIndex, context, context != null ? context.getRuleIndex() : 0);
  }

  /** Candidates at a token position, walking the whole input from the given start rule. */
  public CandidatesCollection collectCandidatesFromRule(int caretTokenIndex, int startRuleIndex) {
    return collect(caretTokenIndex, null, startRuleIndex);
  }

  private CandidatesCollection collect(
      int caretTokenIndex, ParserRuleContext context, int startRule) {
    shortcutMap.clear();
    candidates = new CandidatesCollection();
    follow = new FollowSets(parser, ignoredTokens);
    precedenceStack = new ArrayList<>();

    tokenStartIndex = context != null && context.start != null ? context.start.getTokenIndex() : 0;
    TokenStream tokenStream = parser.getTokenStream();
    if (tokenStream instanceof BufferedTokenStream buffered) {
      buffered.fill();
    }

    // The tokens on the default channel, up to and including the first one at or after the caret.
    tokens = new ArrayList<>();
    int offset = tokenStartIndex;
    while (offset < tokenStream.size()) {
      Token token = tokenStream.get(offset++);
      if (token.getChannel() == Token.DEFAULT_CHANNEL) {
        tokens.add(token);
        if (token.getTokenIndex() >= caretTokenIndex || token.getType() == Token.EOF) {
          break;
        }
      }
      if (token.getType() == Token.EOF) {
        break;
      }
    }
    if (tokens.isEmpty()) {
      return candidates;
    }

    processRule(atn.ruleToStartState[startRule], 0, new ArrayList<>(), 0);
    return candidates;
  }

  /** Looks for a preferred rule in the call stack and collects it. True if one was found. */
  private boolean translateStackToRuleIndex(List<RuleWithStartToken> stack) {
    if (preferredRules.isEmpty()) {
      return false;
    }
    if (translateRulesTopDown) {
      for (int i = stack.size() - 1; i >= 0; i--) {
        if (translateToRuleIndex(i, stack)) {
          return true;
        }
      }
    } else {
      for (int i = 0; i < stack.size(); i++) {
        if (translateToRuleIndex(i, stack)) {
          return true;
        }
      }
    }
    return false;
  }

  private boolean translateToRuleIndex(int i, List<RuleWithStartToken> stack) {
    RuleWithStartToken entry = stack.get(i);
    if (!preferredRules.contains(entry.ruleIndex())) {
      return false;
    }
    List<Integer> path = stack.subList(0, i).stream().map(RuleWithStartToken::ruleIndex).toList();
    boolean addNew = true;
    for (var rule : candidates.rules.entrySet()) {
      if (rule.getKey() == entry.ruleIndex() && rule.getValue().ruleList().equals(path)) {
        addNew = false;
        break;
      }
    }
    if (addNew) {
      candidates.rules.put(entry.ruleIndex(), new CandidateRule(entry.startTokenIndex(), path));
    }
    return true;
  }

  /**
   * Walks the ATN of one rule. Returns the token list positions at which the rule can end; empty if
   * no path matched the input or the caret was reached.
   */
  private Set<Integer> processRule(
      RuleStartState startState,
      int tokenListIndex,
      List<RuleWithStartToken> callStack,
      int precedence) {
    Map<Integer, Set<Integer>> positionMap =
        shortcutMap.computeIfAbsent(startState.ruleIndex, k -> new HashMap<>());
    Set<Integer> known = positionMap.get(tokenListIndex);
    if (known != null) {
      return known;
    }

    Set<Integer> result = new LinkedHashSet<>();

    FollowSetsHolder followSets = follow.of(startState);

    int startTokenIndex = tokens.get(tokenListIndex).getTokenIndex();
    callStack.add(new RuleWithStartToken(startTokenIndex, startState.ruleIndex));

    if (tokenListIndex >= tokens.size() - 1) { // At the caret.
      if (preferredRules.contains(startState.ruleIndex)) {
        translateStackToRuleIndex(callStack);
      } else {
        // Each follow set becomes either its preferred rule or its single tokens.
        for (FollowSetWithPath set : followSets.sets()) {
          var fullPath = new ArrayList<>(callStack);
          for (int rule : set.path) {
            fullPath.add(new RuleWithStartToken(startTokenIndex, rule));
          }
          if (!translateStackToRuleIndex(fullPath)) {
            for (int symbol : set.intervals.toList()) {
              if (!ignoredTokens.contains(symbol)) {
                List<Integer> existing = candidates.tokens.get(symbol);
                if (existing == null) {
                  candidates.tokens.put(symbol, set.following);
                } else if (!existing.equals(set.following)) {
                  candidates.tokens.put(symbol, List.of());
                }
              }
            }
          }
        }
      }
      if (!followSets.isExhaustive()) {
        // Everything in this rule was optional: tokens after it are candidates too.
        result.add(tokenListIndex);
      }
      callStack.removeLast();
      return result;
    }

    // Enter the rule only if it can be passed without input or matches the current token.
    int currentSymbol = tokens.get(tokenListIndex).getType();
    if (followSets.isExhaustive() && !followSets.combined().contains(currentSymbol)) {
      callStack.removeLast();
      return result;
    }

    if (startState.isLeftRecursiveRule) {
      precedenceStack.add(precedence);
    }

    var statePipeline = new ArrayList<PipelineEntry>();
    statePipeline.add(new PipelineEntry(startState, tokenListIndex));

    while (!statePipeline.isEmpty()) {
      PipelineEntry current = statePipeline.removeLast();
      int symbol = tokens.get(current.tokenListIndex()).getType();
      boolean atCaret = current.tokenListIndex() >= tokens.size() - 1;

      if (current.state().getStateType() == ATNState.RULE_STOP) {
        result.add(current.tokenListIndex());
        continue;
      }

      for (Transition transition : current.state().getTransitions()) {
        switch (transition.getSerializationType()) {
          case Transition.RULE -> {
            var ruleTransition = (RuleTransition) transition;
            Set<Integer> endStatus =
                processRule(
                    (RuleStartState) transition.target,
                    current.tokenListIndex(),
                    callStack,
                    ruleTransition.precedence);
            for (int position : endStatus) {
              statePipeline.add(new PipelineEntry(ruleTransition.followState, position));
            }
          }
          case Transition.PREDICATE -> {
            if (follow.checkPredicate((PredicateTransition) transition)) {
              statePipeline.add(new PipelineEntry(transition.target, current.tokenListIndex()));
            }
          }
          case Transition.PRECEDENCE -> {
            var predicate = (PrecedencePredicateTransition) transition;
            // An empty stack compares false in the original (undefined in TypeScript).
            if (!precedenceStack.isEmpty() && predicate.precedence >= precedenceStack.getLast()) {
              statePipeline.add(new PipelineEntry(transition.target, current.tokenListIndex()));
            }
          }
          case Transition.WILDCARD -> {
            if (atCaret) {
              if (!translateStackToRuleIndex(callStack)) {
                for (int token :
                    IntervalSet.of(Token.MIN_USER_TOKEN_TYPE, atn.maxTokenType).toList()) {
                  if (!ignoredTokens.contains(token)) {
                    candidates.tokens.put(token, List.of());
                  }
                }
              }
            } else {
              statePipeline.add(new PipelineEntry(transition.target, current.tokenListIndex() + 1));
            }
          }
          default -> {
            if (transition.isEpsilon()) {
              statePipeline.add(new PipelineEntry(transition.target, current.tokenListIndex()));
              continue;
            }
            IntervalSet set = transition.label();
            if (set == null || set.isNil()) {
              continue;
            }
            if (transition.getSerializationType() == Transition.NOT_SET) {
              set = set.complement(IntervalSet.of(Token.MIN_USER_TOKEN_TYPE, atn.maxTokenType));
            }
            if (atCaret) {
              if (!translateStackToRuleIndex(callStack)) {
                List<Integer> list = set.toList();
                boolean hasTokenSequence = list.size() == 1;
                for (int candidate : list) {
                  if (ignoredTokens.contains(candidate)) {
                    continue;
                  }
                  List<Integer> following =
                      hasTokenSequence ? follow.getFollowingTokens(transition) : List.of();
                  List<Integer> existing = candidates.tokens.get(candidate);
                  candidates.tokens.put(
                      candidate,
                      existing == null ? following : longestCommonPrefix(following, existing));
                }
              }
            } else if (set.contains(symbol)) {
              statePipeline.add(new PipelineEntry(transition.target, current.tokenListIndex() + 1));
            }
          }
        }
      }
    }

    callStack.removeLast();
    if (startState.isLeftRecursiveRule) {
      precedenceStack.removeLast();
    }

    positionMap.put(tokenListIndex, result);
    return result;
  }

  static List<Integer> longestCommonPrefix(List<Integer> a, List<Integer> b) {
    if (a == null || b == null) {
      return List.of();
    }
    int i = 0;
    int max = Math.min(a.size(), b.size());
    while (i < max && a.get(i).equals(b.get(i))) {
      i++;
    }
    return List.copyOf(a.subList(0, i));
  }
}
