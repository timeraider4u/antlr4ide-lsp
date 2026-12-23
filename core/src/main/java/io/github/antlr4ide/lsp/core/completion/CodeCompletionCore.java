package io.github.antlr4ide.lsp.core.completion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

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
 * (https://github.com/mike-lischke/antlr4-c3), MIT licence; see THIRD-PARTY-NOTICES. The
 * algorithm is unchanged. Differences from the original:
 * <ul>
 * <li>The debug printing is left out.</li>
 * <li>The start rule can be given when no context is passed. The original always starts at rule 0.</li>
 * <li>Follow sets are cached per ATN and set of ignored tokens. The original caches them per
 * parser class only, although the tokens that follow a candidate depend on the ignored tokens:
 * the first caller's ignored tokens decided the result for every later caller. The cache is
 * also thread-safe here.</li>
 * <li>Two follow lists for the same token are compared by content, not by object identity.</li>
 * </ul>
 *
 * <p>An instance is not thread-safe. Create one per request; the expensive part, the follow
 * sets, is shared between instances.
 */
public final class CodeCompletionCore {

    /** Where a candidate rule starts and the rules that lead to it. */
    public record CandidateRule(int startTokenIndex, List<Integer> ruleList) {}

    /**
     * The candidates found. A token maps to the tokens that always follow it in the grammar,
     * such as {@code ID '='} after {@code var}; a rule maps to its start token and rule path.
     */
    public static final class CandidatesCollection {
        public final Map<Integer, List<Integer>> tokens = new LinkedHashMap<>();
        public final Map<Integer, CandidateRule> rules = new LinkedHashMap<>();
    }

    private record RuleWithStartToken(int startTokenIndex, int ruleIndex) {}

    /** A follow set and the rule path at which it was found. */
    private static final class FollowSetWithPath {
        IntervalSet intervals;
        List<Integer> path = List.of();
        List<Integer> following = List.of();
    }

    private record FollowSetsHolder(List<FollowSetWithPath> sets, IntervalSet combined, boolean isExhaustive) {}

    private record PipelineEntry(ATNState state, int tokenListIndex) {}

    /** Follow sets depend on the ATN, which is static per generated parser, and the ignored tokens. */
    private record FollowSetsKey(ATN atn, Set<Integer> ignoredTokens) {}

    private static final Map<FollowSetsKey, Map<Integer, FollowSetsHolder>> FOLLOW_SETS = new ConcurrentHashMap<>();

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
     * Whether preferred rules are translated top-down (the most specific rule in the call stack
     * wins) or bottom-up (the outermost wins, the default).
     */
    public void setTranslateRulesTopDown(boolean translateRulesTopDown) {
        this.translateRulesTopDown = translateRulesTopDown;
    }

    /** Candidates at a token position, walking from rule 0. */
    public CandidatesCollection collectCandidates(int caretTokenIndex) {
        return collect(caretTokenIndex, null, 0);
    }

    /**
     * Candidates at a token position. The context, if given, limits the walk to that rule and
     * the rules it calls: faster, but candidates outside it are missed.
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

    private CandidatesCollection collect(int caretTokenIndex, ParserRuleContext context, int startRule) {
        shortcutMap.clear();
        candidates = new CandidatesCollection();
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

    private boolean checkPredicate(PredicateTransition transition) {
        return transition.getPredicate().eval(parser, ParserRuleContext.EMPTY);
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

    /** The tokens that directly follow a transition in the same rule, one token per transition. */
    private List<Integer> getFollowingTokens(Transition transition) {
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

    private FollowSetsHolder determineFollowSets(ATNState start, ATNState stop) {
        var sets = new ArrayList<FollowSetWithPath>();
        boolean isExhaustive = collectFollowSets(start, stop, sets, new ArrayList<>(), new ArrayList<>());
        var combined = new IntervalSet();
        for (FollowSetWithPath set : sets) {
            combined.addAll(set.intervals);
        }
        return new FollowSetsHolder(sets, combined, isExhaustive);
    }

    /**
     * Collects the tokens that can follow a state, like ANTLR's LL1Analyzer but honouring
     * predicates and without a rule context.
     *
     * @return true if the follow set is exhaustive: the rule end was not reached, so later rules
     *         cannot add tokens
     */
    private boolean collectFollowSets(ATNState s, ATNState stopState, List<FollowSetWithPath> followSets,
            List<ATNState> stateStack, List<Integer> ruleStack) {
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
                boolean ruleExhaustive = collectFollowSets(transition.target, stopState, followSets, stateStack,
                        ruleStack);
                ruleStack.removeLast();
                // The called rule could end without consuming: continue after it.
                if (!ruleExhaustive) {
                    boolean nextExhaustive = collectFollowSets(ruleTransition.followState, stopState, followSets,
                            stateStack, ruleStack);
                    isExhaustive &= nextExhaustive;
                }
            } else if (transition.getSerializationType() == Transition.PREDICATE) {
                if (checkPredicate((PredicateTransition) transition)) {
                    isExhaustive &= collectFollowSets(transition.target, stopState, followSets, stateStack, ruleStack);
                }
            } else if (transition.isEpsilon()) {
                isExhaustive &= collectFollowSets(transition.target, stopState, followSets, stateStack, ruleStack);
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

    /**
     * Walks the ATN of one rule. Returns the token list positions at which the rule can end;
     * empty if no path matched the input or the caret was reached.
     */
    private Set<Integer> processRule(RuleStartState startState, int tokenListIndex, List<RuleWithStartToken> callStack,
            int precedence) {
        Map<Integer, Set<Integer>> positionMap = shortcutMap.computeIfAbsent(startState.ruleIndex, k -> new HashMap<>());
        Set<Integer> known = positionMap.get(tokenListIndex);
        if (known != null) {
            return known;
        }

        Set<Integer> result = new LinkedHashSet<>();

        Map<Integer, FollowSetsHolder> setsPerState = FOLLOW_SETS.computeIfAbsent(
                new FollowSetsKey(atn, ignoredTokens), k -> new ConcurrentHashMap<>());
        FollowSetsHolder followSets = setsPerState.get(startState.stateNumber);
        if (followSets == null) {
            followSets = determineFollowSets(startState, atn.ruleToStopState[startState.ruleIndex]);
            setsPerState.put(startState.stateNumber, followSets);
        }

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
                        Set<Integer> endStatus = processRule((RuleStartState) transition.target,
                                current.tokenListIndex(), callStack, ruleTransition.precedence);
                        for (int position : endStatus) {
                            statePipeline.add(new PipelineEntry(ruleTransition.followState, position));
                        }
                    }
                    case Transition.PREDICATE -> {
                        if (checkPredicate((PredicateTransition) transition)) {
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
                                for (int token : IntervalSet.of(Token.MIN_USER_TOKEN_TYPE, atn.maxTokenType).toList()) {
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
                                    List<Integer> following = hasTokenSequence
                                            ? getFollowingTokens(transition)
                                            : List.of();
                                    List<Integer> existing = candidates.tokens.get(candidate);
                                    candidates.tokens.put(candidate,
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
