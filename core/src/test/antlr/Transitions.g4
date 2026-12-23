// Written for antlr4ide-lsp: the transitions the antlr4-c3 test grammars leave out (wildcard,
// not-set and predicates), to test the port of CodeCompletionCore.
grammar Transitions;

@members {
public boolean allowBeta = true;
}

// Each starts with the transition, so the rule's follow set holds it.
startsWithWildcard: . GAMMA;
startsWithNotSet: ~(BETA | GAMMA) DELTA;
startsWithPredicate: {allowBeta}? BETA | GAMMA;

// Each has the transition after a token, so the walk through the input meets it.
wildcard: ALPHA . GAMMA;
notSet: ALPHA ~(BETA | GAMMA) DELTA;
predicate: ALPHA ({allowBeta}? BETA | GAMMA);

ALPHA: 'alpha';
BETA: 'beta';
GAMMA: 'gamma';
DELTA: 'delta';
WS: [ \n\r\t] -> skip;
