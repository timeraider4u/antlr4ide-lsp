package io.github.antlr4ide.lsp.core.completion;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.atn.ATN;
import org.antlr.v4.runtime.atn.ATNState;
import org.antlr.v4.runtime.atn.PredicateTransition;
import org.antlr.v4.runtime.atn.RuleStartState;
import org.antlr.v4.runtime.atn.RuleTransition;
import org.antlr.v4.runtime.atn.Transition;
import org.antlr.v4.runtime.misc.IntervalSet;

/**
 * The follow sets of {@link CodeCompletionCore}: which tokens can come next from an ATN state. Part
 * of the port of antlr4-c3 3.4.3 (MIT licence; see THIRD-PARTY-NOTICES), split out of that class
 * only to keep files short. The method bodies are those of the original class.
 */
final class FollowSets {

  /** A follow set and the rule path at which it was found. */
  static final class FollowSetWithPath {
    IntervalSet intervals;
    List<Integer> path = List.of();
    List<Integer> following = List.of();
  }

  record FollowSetsHolder(
      List<FollowSetWithPath> sets, IntervalSet combined, boolean isExhaustive) {}

  /**
   * Follow sets depend on the ATN, which is static per generated parser, and the ignored tokens.
   */
  private record Key(ATN atn, Set<Integer> ignoredTokens) {}

  /** Per key, rule start state number to its follow sets: shared by all instances. */
  private static final Map<Key, Map<Integer, FollowSetsHolder>> CACHE = new ConcurrentHashMap<>();

  private final Parser parser;
  private final ATN atn;
  private final Set<Integer> ignoredTokens;

  FollowSets(Parser parser, Set<Integer> ignoredTokens) {
    this.parser = parser;
    this.atn = parser.getATN();
    this.ignoredTokens = ignoredTokens;
  }

  /** The follow sets of a rule, computed once per ATN and set of ignored tokens. */
  FollowSetsHolder of(RuleStartState startState) {
    Map<Integer, FollowSetsHolder> setsPerState =
        CACHE.computeIfAbsent(new Key(atn, ignoredTokens), k -> new ConcurrentHashMap<>());
    FollowSetsHolder followSets = setsPerState.get(startState.stateNumber);
    if (followSets == null) {
      followSets = determineFollowSets(startState, atn.ruleToStopState[startState.ruleIndex]);
      setsPerState.put(startState.stateNumber, followSets);
    }
    return followSets;
  }

  boolean checkPredicate(PredicateTransition transition) {
    return transition.getPredicate().eval(parser, ParserRuleContext.EMPTY);
  }

  /** The tokens that directly follow a transition in the same rule, one token per transition. */
  List<Integer> getFollowingTokens(Transition transition) {
    var result = new ArrayList<Integer>();
    var pipeline = new ArrayList<ATNState>();
    pipeline.add(transition.target);
    while (!pipeline.isEmpty()) {
      ATNState state = pipeline.removeLast();
      for (Transition outgoing : state.getTransitions()) {
        if (outgoing.getSerializationType() == Transition.ATOM) {
          if (!outgoing.isEpsilon()) {
            List<Integer> list = outgoing.label().toList();
            if (list.size() == 1 && !ignoredTokens.contains(list.getFirst())) {
              result.add(list.getFirst());
              pipeline.add(outgoing.target);
            }
          } else {
            pipeline.add(outgoing.target);
          }
        }
      }
    }
    return result;
  }

  FollowSetsHolder determineFollowSets(ATNState start, ATNState stop) {
    var sets = new ArrayList<FollowSetWithPath>();
    boolean isExhaustive =
        collectFollowSets(start, stop, sets, new ArrayList<>(), new ArrayList<>());
    var combined = new IntervalSet();
    for (FollowSetWithPath set : sets) {
      combined.addAll(set.intervals);
    }
    return new FollowSetsHolder(sets, combined, isExhaustive);
  }

  /**
   * Collects the tokens that can follow a state, like ANTLR's LL1Analyzer but honouring predicates
   * and without a rule context.
   *
   * @return true if the follow set is exhaustive: the rule end was not reached, so later rules
   *     cannot add tokens
   */
  // ATN states of one ATN are compared by identity, as upstream does (===).
  @SuppressWarnings("ReferenceEquality")
  private boolean collectFollowSets(
      ATNState s,
      ATNState stopState,
      List<FollowSetWithPath> followSets,
      List<ATNState> stateStack,
      List<Integer> ruleStack) {
    for (ATNState seen : stateStack) {
      if (seen == s) {
        return true;
      }
    }
    stateStack.add(s);

    if (s == stopState || s.getStateType() == ATNState.RULE_STOP) {
      stateStack.removeLast();
      return false;
    }

    boolean isExhaustive = true;
    for (Transition transition : s.getTransitions()) {
      if (transition.getSerializationType() == Transition.RULE) {
        var ruleTransition = (RuleTransition) transition;
        if (ruleStack.contains(ruleTransition.target.ruleIndex)) {
          continue;
        }
        ruleStack.add(ruleTransition.target.ruleIndex);
        boolean ruleExhaustive =
            collectFollowSets(transition.target, stopState, followSets, stateStack, ruleStack);
        ruleStack.removeLast();
        // The called rule could end without consuming: continue after it.
        if (!ruleExhaustive) {
          boolean nextExhaustive =
              collectFollowSets(
                  ruleTransition.followState, stopState, followSets, stateStack, ruleStack);
          isExhaustive &= nextExhaustive;
        }
      } else if (transition.getSerializationType() == Transition.PREDICATE) {
        if (checkPredicate((PredicateTransition) transition)) {
          isExhaustive &=
              collectFollowSets(transition.target, stopState, followSets, stateStack, ruleStack);
        }
      } else if (transition.isEpsilon()) {
        isExhaustive &=
            collectFollowSets(transition.target, stopState, followSets, stateStack, ruleStack);
      } else if (transition.getSerializationType() == Transition.WILDCARD) {
        var set = new FollowSetWithPath();
        set.intervals = IntervalSet.of(Token.MIN_USER_TOKEN_TYPE, atn.maxTokenType);
        set.path = List.copyOf(ruleStack);
        followSets.add(set);
      } else {
        IntervalSet label = transition.label();
        if (label != null && !label.isNil()) {
          if (transition.getSerializationType() == Transition.NOT_SET) {
            label = label.complement(IntervalSet.of(Token.MIN_USER_TOKEN_TYPE, atn.maxTokenType));
          }
          var set = new FollowSetWithPath();
          set.intervals = label != null ? label : new IntervalSet();
          set.path = List.copyOf(ruleStack);
          set.following = getFollowingTokens(transition);
          followSets.add(set);
        }
      }
    }
    stateStack.removeLast();
    return isExhaustive;
  }
}
