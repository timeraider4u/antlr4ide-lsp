package io.github.antlr4ide.lsp.core.completion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The test suite of antlr4-c3 3.4.3 (tests/CodeCompletionCore.spec.ts), ported one to one: same
 * grammars, inputs, caret positions and expected candidates.
 */
class CodeCompletionCoreTest {

    static final class CountingErrorListener extends BaseErrorListener {
        int errorCount;

        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line, int column,
                String msg, RecognitionException e) {
            errorCount++;
        }
    }

    /** A parser over the given input, with its error listener replaced by a counting one. */
    static <P extends Parser> P parser(String input, Function<org.antlr.v4.runtime.CharStream, Lexer> lexer,
            Function<CommonTokenStream, P> parser, CountingErrorListener errors) {
        var tokens = new CommonTokenStream(lexer.apply(CharStreams.fromString(input)));
        P p = parser.apply(tokens);
        p.removeErrorListeners();
        p.addErrorListener(errors);
        return p;
    }

    static List<Integer> list(int... values) {
        var result = new ArrayList<Integer>();
        for (int v : values) {
            result.add(v);
        }
        return result;
    }

    @Nested
    class WhiteboxGrammar {

        private WhiteboxParser parser(String input, CountingErrorListener errors) {
            return CodeCompletionCoreTest.parser(input, WhiteboxLexer::new, WhiteboxParser::new, errors);
        }

        @Test
        void caretAtTransitionToRuleWithNonExhaustiveFollowSet() {
            var errors = new CountingErrorListener();
            var parser = parser("LOREM ", errors);
            ParserRuleContext ctx = parser.test1();
            assertEquals(1, errors.errorCount);

            var candidates = new CodeCompletionCore(parser).collectCandidates(1, ctx);

            assertEquals(Set.of(WhiteboxLexer.IPSUM, WhiteboxLexer.DOLOR, WhiteboxLexer.SIT, WhiteboxLexer.AMET,
                    WhiteboxLexer.CONSECTETUR), candidates.tokens.keySet());
        }

        @Test
        void caretAtTransitionToRuleWithEmptyFollowSet() {
            var errors = new CountingErrorListener();
            var parser = parser("LOREM ", errors);
            ParserRuleContext ctx = parser.test2();
            assertEquals(1, errors.errorCount);

            var candidates = new CodeCompletionCore(parser).collectCandidates(1, ctx);

            assertEquals(Set.of(WhiteboxLexer.IPSUM, WhiteboxLexer.DOLOR, WhiteboxLexer.SIT, WhiteboxLexer.AMET,
                    WhiteboxLexer.CONSECTETUR), candidates.tokens.keySet());
        }

        @Test
        void caretAtOptionalToken() {
            var errors = new CountingErrorListener();
            var parser = parser("LOREM ", errors);
            ParserRuleContext ctx = parser.test3();
            assertEquals(1, errors.errorCount);

            var candidates = new CodeCompletionCore(parser).collectCandidates(1, ctx);

            assertEquals(Set.of(WhiteboxLexer.IPSUM, WhiteboxLexer.DOLOR, WhiteboxLexer.SIT, WhiteboxLexer.AMET),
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

    @Nested
    class Cpp14Grammar {

        private final Set<Integer> ignoredTokens = Set.of(
                CPP14Lexer.Identifier,
                CPP14Lexer.LeftParen, CPP14Lexer.RightParen,
                CPP14Lexer.Operator, CPP14Lexer.Star, CPP14Lexer.And, CPP14Lexer.AndAnd,
                CPP14Lexer.LeftBracket,
                CPP14Lexer.Ellipsis,
                CPP14Lexer.Doublecolon, CPP14Lexer.Semi);

        private final Set<Integer> preferredRules = Set.of(
                CPP14Parser.RULE_classname, CPP14Parser.RULE_namespacename, CPP14Parser.RULE_idexpression);

        private CPP14Parser parser(String input, CountingErrorListener errors) {
            return CodeCompletionCoreTest.parser(input, CPP14Lexer::new, CPP14Parser::new, errors);
        }

        private static List<Integer> concat(List<Integer> head, int... tail) {
            var result = new ArrayList<>(head);
            result.addAll(list(tail));
            return result;
        }

        @Test
        void simpleExample() {
            var errors = new CountingErrorListener();
            var parser = parser("class A {\npublic:\n  void test() {\n  }\n};\n", errors);
            parser.translationunit();
            assertEquals(0, errors.errorCount);

            var core = new CodeCompletionCore(parser);
            core.setIgnoredTokens(ignoredTokens);
            core.setPreferredRules(preferredRules);

            // 1) At the input start.
            var candidates = core.collectCandidates(0);

            assertEquals(40, candidates.tokens.size());
            for (int token : List.of(CPP14Lexer.Extern, CPP14Lexer.Mutable, CPP14Lexer.Register, CPP14Lexer.Static,
                    CPP14Lexer.Thread_local, CPP14Lexer.Decltype, CPP14Lexer.Char, CPP14Lexer.Char16,
                    CPP14Lexer.Char32, CPP14Lexer.Wchar, CPP14Lexer.Bool, CPP14Lexer.Short, CPP14Lexer.Int,
                    CPP14Lexer.Long, CPP14Lexer.Signed, CPP14Lexer.Unsigned, CPP14Lexer.Float, CPP14Lexer.Double,
                    CPP14Lexer.Void, CPP14Lexer.Auto, CPP14Lexer.Class, CPP14Lexer.Struct, CPP14Lexer.Union,
                    CPP14Lexer.Enum, CPP14Lexer.Typename, CPP14Lexer.Const, CPP14Lexer.Volatile, CPP14Lexer.Explicit,
                    CPP14Lexer.Inline, CPP14Lexer.Virtual, CPP14Lexer.Friend, CPP14Lexer.Typedef,
                    CPP14Lexer.Constexpr, CPP14Lexer.Alignas, CPP14Lexer.Asm, CPP14Lexer.Namespace, CPP14Lexer.Using,
                    CPP14Lexer.Static_assert, CPP14Lexer.Template, CPP14Lexer.EOF)) {
                assertTrue(candidates.tokens.containsKey(token), () -> CPP14Lexer.VOCABULARY.getDisplayName(token));
            }
            assertFalse(candidates.tokens.containsKey(CPP14Lexer.Identifier));

            assertEquals(3, candidates.rules.size());
            List<Integer> declaratorPath = list(
                    CPP14Parser.RULE_translationunit,
                    CPP14Parser.RULE_declarationseq,
                    CPP14Parser.RULE_declaration,
                    CPP14Parser.RULE_functiondefinition,
                    CPP14Parser.RULE_declarator,
                    CPP14Parser.RULE_ptrdeclarator,
                    CPP14Parser.RULE_ptroperator,
                    CPP14Parser.RULE_nestednamespecifier);
            assertEquals(declaratorPath, candidates.rules.get(CPP14Parser.RULE_namespacename).ruleList());
            assertEquals(concat(declaratorPath, CPP14Parser.RULE_typename),
                    candidates.rules.get(CPP14Parser.RULE_classname).ruleList());

            // 2) Within the method body. Whitespace is skipped, so it has no tokens.
            candidates = core.collectCandidates(10);

            List<Integer> idexpressionStack = list(
                    CPP14Parser.RULE_translationunit,
                    CPP14Parser.RULE_declarationseq,
                    CPP14Parser.RULE_declaration,
                    CPP14Parser.RULE_functiondefinition,
                    CPP14Parser.RULE_declspecifierseq,
                    CPP14Parser.RULE_declspecifier,
                    CPP14Parser.RULE_typespecifier,
                    CPP14Parser.RULE_classspecifier,
                    CPP14Parser.RULE_memberspecification,
                    CPP14Parser.RULE_memberspecification,
                    CPP14Parser.RULE_memberdeclaration,
                    CPP14Parser.RULE_memberdeclaratorlist,
                    CPP14Parser.RULE_memberdeclarator,
                    CPP14Parser.RULE_braceorequalinitializer,
                    CPP14Parser.RULE_bracedinitlist,
                    CPP14Parser.RULE_initializerlist,
                    CPP14Parser.RULE_initializerclause,
                    CPP14Parser.RULE_assignmentexpression,
                    CPP14Parser.RULE_logicalorexpression,
                    CPP14Parser.RULE_logicalandexpression,
                    CPP14Parser.RULE_inclusiveorexpression,
                    CPP14Parser.RULE_exclusiveorexpression,
                    CPP14Parser.RULE_andexpression,
                    CPP14Parser.RULE_equalityexpression,
                    CPP14Parser.RULE_relationalexpression,
                    CPP14Parser.RULE_shiftexpression,
                    CPP14Parser.RULE_additiveexpression,
                    CPP14Parser.RULE_multiplicativeexpression,
                    CPP14Parser.RULE_pmexpression,
                    CPP14Parser.RULE_castexpression,
                    CPP14Parser.RULE_unaryexpression,
                    CPP14Parser.RULE_postfixexpression,
                    CPP14Parser.RULE_primaryexpression);
            List<Integer> withoutLast = idexpressionStack.subList(0, idexpressionStack.size() - 1);

            assertEquals(3, candidates.rules.size());
            assertEquals(idexpressionStack, candidates.rules.get(CPP14Parser.RULE_idexpression).ruleList());
            assertEquals(concat(withoutLast, CPP14Parser.RULE_simpletypespecifier,
                    CPP14Parser.RULE_nestednamespecifier, CPP14Parser.RULE_typename),
                    candidates.rules.get(CPP14Parser.RULE_classname).ruleList());
            assertEquals(concat(withoutLast, CPP14Parser.RULE_simpletypespecifier,
                    CPP14Parser.RULE_nestednamespecifier),
                    candidates.rules.get(CPP14Parser.RULE_namespacename).ruleList());

            // More specific rules when translating top down.
            core.setTranslateRulesTopDown(true);
            candidates = core.collectCandidates(10);

            assertEquals(3, candidates.rules.size());
            assertEquals(idexpressionStack, candidates.rules.get(CPP14Parser.RULE_idexpression).ruleList());
            assertEquals(concat(withoutLast, CPP14Parser.RULE_simpletypespecifier,
                    CPP14Parser.RULE_nestednamespecifier, CPP14Parser.RULE_typename),
                    candidates.rules.get(CPP14Parser.RULE_classname).ruleList());
            assertEquals(concat(withoutLast, CPP14Parser.RULE_simpletypespecifier,
                    CPP14Parser.RULE_nestednamespecifier),
                    candidates.rules.get(CPP14Parser.RULE_namespacename).ruleList());

            // A primary expression in a function body: expressions and control flow are allowed.
            assertEquals(82, candidates.tokens.size());
            for (int token : List.of(CPP14Lexer.If, CPP14Lexer.This, CPP14Lexer.New, CPP14Lexer.Case,
                    CPP14Lexer.While, CPP14Lexer.Throw, CPP14Lexer.Decltype)) {
                assertTrue(candidates.tokens.containsKey(token), () -> CPP14Lexer.VOCABULARY.getDisplayName(token));
            }
            for (int token : List.of(CPP14Lexer.Override, CPP14Lexer.Export, CPP14Lexer.Private,
                    CPP14Lexer.Protected)) {
                assertFalse(candidates.tokens.containsKey(token), () -> CPP14Lexer.VOCABULARY.getDisplayName(token));
            }
        }

        @Test
        void simpleExampleWithErrorsInInput() {
            var errors = new CountingErrorListener();
            var parser = parser("class A {\npublic:\n  void test() {\n    if ()  }\n};\n", errors);
            parser.translationunit();
            assertEquals(3, errors.errorCount);

            var core = new CodeCompletionCore(parser);
            var ignored = new java.util.HashSet<>(ignoredTokens);
            // Let parentheses show up in this test.
            ignored.remove(CPP14Lexer.LeftParen);
            ignored.remove(CPP14Lexer.RightParen);
            core.setIgnoredTokens(ignored);
            core.setPreferredRules(preferredRules);

            // At the opening parenthesis.
            var candidates = core.collectCandidates(11);
            assertEquals(Set.of(CPP14Lexer.LeftParen), candidates.tokens.keySet());

            // At the closing parenthesis: again everything in an expression, but no control flow.
            candidates = core.collectCandidates(12);
            assertEquals(65, candidates.tokens.size());
            for (int token : List.of(CPP14Lexer.This, CPP14Lexer.New, CPP14Lexer.Throw, CPP14Lexer.Decltype)) {
                assertTrue(candidates.tokens.containsKey(token), () -> CPP14Lexer.VOCABULARY.getDisplayName(token));
            }
            for (int token : List.of(CPP14Lexer.If, CPP14Lexer.Case, CPP14Lexer.While, CPP14Lexer.Override,
                    CPP14Lexer.Export, CPP14Lexer.Private, CPP14Lexer.Protected)) {
                assertFalse(candidates.tokens.containsKey(token), () -> CPP14Lexer.VOCABULARY.getDisplayName(token));
            }

            // After the error position: no suggestions.
            candidates = core.collectCandidates(13);
            assertEquals(0, candidates.tokens.size());
            assertEquals(0, candidates.rules.size());
        }

        @Test
        @Timeout(60)
        void realCppFile() throws IOException {
            String source;
            try (InputStream in = getClass().getResourceAsStream("/c3/Parser.cpp")) {
                source = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            var errors = new CountingErrorListener();
            var parser = parser(source, errors);
            parser.translationunit();
            assertEquals(0, errors.errorCount);

            var core = new CodeCompletionCore(parser);
            core.setIgnoredTokens(ignoredTokens);
            core.setPreferredRules(preferredRules);

            var candidates = core.collectCandidates(3469);

            List<Integer> idexpressionStack = list(
                    CPP14Parser.RULE_translationunit,
                    CPP14Parser.RULE_declarationseq,
                    CPP14Parser.RULE_declaration,
                    CPP14Parser.RULE_functiondefinition,
                    CPP14Parser.RULE_functionbody,
                    CPP14Parser.RULE_compoundstatement,
                    CPP14Parser.RULE_statementseq,
                    CPP14Parser.RULE_statement,
                    CPP14Parser.RULE_declarationstatement,
                    CPP14Parser.RULE_blockdeclaration,
                    CPP14Parser.RULE_simpledeclaration,
                    CPP14Parser.RULE_initdeclaratorlist,
                    CPP14Parser.RULE_initdeclarator,
                    CPP14Parser.RULE_declarator,
                    CPP14Parser.RULE_noptrdeclarator,
                    CPP14Parser.RULE_declaratorid);

            assertEquals(3, candidates.rules.size());
            assertEquals(idexpressionStack, candidates.rules.get(CPP14Parser.RULE_idexpression).ruleList());

            core.setTranslateRulesTopDown(true);
            candidates = core.collectCandidates(3469);

            assertEquals(3, candidates.rules.size());
            assertEquals(idexpressionStack, candidates.rules.get(CPP14Parser.RULE_idexpression).ruleList());
            assertEquals(concat(idexpressionStack, CPP14Parser.RULE_idexpression, CPP14Parser.RULE_qualifiedid,
                    CPP14Parser.RULE_nestednamespecifier, CPP14Parser.RULE_typename),
                    candidates.rules.get(CPP14Parser.RULE_classname).ruleList());
            assertEquals(concat(idexpressionStack, CPP14Parser.RULE_idexpression, CPP14Parser.RULE_qualifiedid,
                    CPP14Parser.RULE_nestednamespecifier),
                    candidates.rules.get(CPP14Parser.RULE_namespacename).ruleList());

            assertEquals(82, candidates.tokens.size());
            for (int token : List.of(CPP14Lexer.If, CPP14Lexer.This, CPP14Lexer.New, CPP14Lexer.Case,
                    CPP14Lexer.While, CPP14Lexer.Throw, CPP14Lexer.Decltype)) {
                assertTrue(candidates.tokens.containsKey(token), () -> CPP14Lexer.VOCABULARY.getDisplayName(token));
            }
            for (int token : List.of(CPP14Lexer.Override, CPP14Lexer.Export, CPP14Lexer.Private,
                    CPP14Lexer.Protected)) {
                assertFalse(candidates.tokens.containsKey(token), () -> CPP14Lexer.VOCABULARY.getDisplayName(token));
            }
        }
    }

    @Nested
    class ExprGrammar {

        private CountingErrorListener errors;

        private ExprParser parsed(String input) {
            errors = new CountingErrorListener();
            var parser = CodeCompletionCoreTest.parser(input, ExprLexer::new, ExprParser::new, errors);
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
            assertEquals(Set.of(ExprLexer.PLUS, ExprLexer.MINUS, ExprLexer.MULTIPLY, ExprLexer.DIVIDE,
                    ExprLexer.OPEN_PAR), core.collectCandidates(8).tokens.keySet());
        }

        @Test
        void typicalSetup() {
            var core = new CodeCompletionCore(parsed("var c = a + b()"));
            core.setIgnoredTokens(Set.of(ExprLexer.ID, ExprLexer.PLUS, ExprLexer.MINUS, ExprLexer.MULTIPLY,
                    ExprLexer.DIVIDE, ExprLexer.EQUAL));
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

    @Test
    void ignoredTokensOfOneInstanceDoNotChangeAnother() {
        for (boolean ignoringFirst : List.of(true, false)) {
            for (int run = 0; run < 2; run++) {
                boolean ignoring = (run == 0) == ignoringFirst;
                var parser = parser("var c = a", ExprLexer::new, ExprParser::new, new CountingErrorListener());
                parser.expression();
                var core = new CodeCompletionCore(parser);
                if (ignoring) {
                    core.setIgnoredTokens(Set.of(ExprLexer.ID));
                }
                var following = core.collectCandidates(0).tokens.get(ExprLexer.VAR);
                assertEquals(ignoring ? List.of() : List.of(ExprLexer.ID, ExprLexer.EQUAL), following,
                        "ignoring ID: " + ignoring + ", ignoring first: " + ignoringFirst);
            }
        }
    }

    @Test
    void longestCommonPrefix() {
        assertEquals(List.of(1, 2), CodeCompletionCore.longestCommonPrefix(List.of(1, 2, 3), List.of(1, 2, 4)));
        assertEquals(List.of(), CodeCompletionCore.longestCommonPrefix(List.of(1), List.of(2)));
        assertEquals(List.of(), CodeCompletionCore.longestCommonPrefix(null, List.of(2)));
    }
}
