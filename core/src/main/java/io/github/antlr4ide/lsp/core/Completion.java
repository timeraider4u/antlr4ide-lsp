package io.github.antlr4ide.lsp.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.Vocabulary;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;

import io.github.antlr4ide.lsp.core.completion.CodeCompletionCore;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.pack.Reference;

/**
 * Completion at the caret: the grammar's fixed words, such as keywords, that may come next,
 * and the names defined in the document where a {@link Reference} rule may come next. Other
 * tokens without fixed text, such as numbers, are not offered.
 *
 * <p>The candidates come from {@link CodeCompletionCore}, which walks the grammar from the start
 * of the file up to the caret. After a syntax error it walks from the nearest rule around the
 * caret instead, so one typo does not stop completion in the rest of the file.
 */
public final class Completion {

    private Completion() {}

    public static List<CompletionItem> at(LanguagePack pack, String text, Position caret) {
        var positions = new TextPositions(text);
        int caretIndex = positions.codePointIndex(caret);

        // Where syntax errors start, as code point indexes, to know where the walk can begin.
        var errorIndexes = new ArrayList<Integer>();
        var lexer = pack.createLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line, int column,
                    String msg, RecognitionException e) {
                errorIndexes.add(((Lexer) recognizer)._tokenStartCharIndex);
            }
        });
        var tokens = new CommonTokenStream(lexer);
        tokens.fill();

        // No completion inside a comment. A comment runs to the end of its line, so the caret
        // right after it is still inside. Whitespace, also hidden, does not count.
        for (Token token : tokens.getTokens()) {
            if (token.getChannel() != Token.DEFAULT_CHANNEL && !token.getText().isBlank()
                    && token.getStartIndex() < caretIndex
                    && caretIndex <= token.getStopIndex() + (endsWithLineBreak(token) ? 0 : 1)) {
                return List.of();
            }
        }

        Token caretToken = caretToken(tokens.getTokens(), caretIndex);
        // What is already typed of the token at the caret, and replaced by the completion.
        String prefix = "";
        Position replaceStart = caret;
        if (caretToken.getType() != Token.EOF && caretToken.getStartIndex() < caretIndex) {
            int length = caretIndex - caretToken.getStartIndex();
            prefix = caretToken.getText().substring(0, caretToken.getText().offsetByCodePoints(0, length));
            replaceStart = positions.start(caretToken);
        } else {
            // A half-typed word may not be a token yet, for example when the lexer only knows
            // whole keywords and drops "IP" as an error. Its letters still filter the list.
            String line = positions.line(caret.getLine());
            int end = Math.min(caret.getCharacter(), line.length());
            int start = end;
            while (start > 0 && isWordCharacter(line.codePointBefore(start))) {
                start -= Character.charCount(line.codePointBefore(start));
            }
            prefix = line.substring(start, end);
            replaceStart = new Position(caret.getLine(), start);
        }

        var parser = pack.createParser(tokens);
        parser.removeErrorListeners();
        parser.addErrorListener(new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line, int column,
                    String msg, RecognitionException e) {
                if (offendingSymbol instanceof Token token) {
                    errorIndexes.add(token.getStartIndex());
                }
            }
        });
        ParserRuleContext tree = DocumentParser.invokeStartRule(pack, parser);

        // Two walks: one for tokens, and one where the reference rules are preferred, so the engine
        // reports where a use of a name may start. A single walk would let a reference rule swallow
        // tokens: after "a " in "x = a ", "a" may still become "a()", and the '(' would be lost.
        var core = new CodeCompletionCore(parser);
        Map<Integer, Reference> references = pack.references().stream()
                .collect(Collectors.toMap(Reference::ruleIndex, r -> r, (x, y) -> x));
        var namesCore = new CodeCompletionCore(parser);
        namesCore.setPreferredRules(references.keySet());
        // Errors in the word being typed do not count: it is half-typed by nature.
        int typedFrom = Math.min(caretToken.getStartIndex(), caretIndex - prefix.codePointCount(0, prefix.length()));
        int lastError = errorIndexes.stream()
                .filter(i -> i < typedFrom)
                .max(Integer::compare)
                .orElse(-1);
        CodeCompletionCore.CandidatesCollection candidates;
        CodeCompletionCore.CandidatesCollection nameCandidates = new CodeCompletionCore.CandidatesCollection();
        if (lastError < 0) {
            candidates = core.collectCandidatesFromRule(caretToken.getTokenIndex(), tree.getRuleIndex());
            if (!references.isEmpty()) {
                nameCandidates = namesCore.collectCandidatesFromRule(caretToken.getTokenIndex(), tree.getRuleIndex());
            }
        } else {
            // The walk cannot get past a syntax error. Start it at the outermost rule around the
            // caret that begins after the last error before the caret, such as the current line.
            ParserRuleContext context = contextAfter(tree, caretToken, previousDefaultToken(tokens.getTokens(),
                    caretToken), lastError);
            if (context == null) {
                return List.of();
            }
            candidates = core.collectCandidates(caretToken.getTokenIndex(), context);
            if (!references.isEmpty()) {
                nameCandidates = namesCore.collectCandidates(caretToken.getTokenIndex(), context);
            }
        }

        Vocabulary vocabulary = parser.getVocabulary();
        var items = new ArrayList<CompletionItem>();
        // Names only where a reference starts at the caret, not inside one that began earlier.
        var startingHere = nameCandidates.rules.entrySet().stream()
                .filter(e -> e.getValue().startTokenIndex() == caretToken.getTokenIndex())
                .map(Map.Entry::getKey)
                .toList();
        if (!startingHere.isEmpty()) {
            var offered = new HashSet<String>();
            Symbols symbols = Symbols.of(pack, new ParseResult(tree, List.of()), text);
            for (int rule : startingHere) {
                Reference reference = references.get(rule);
                for (Symbols.Occurrence definition : symbols.definitions()) {
                    String name = definition.name();
                    if (reference.nameTokenTypes().contains(definition.token().getType())
                            && reference.accepts(definition.definition().kind())
                            && name.startsWith(prefix) && offered.add(name)) {
                        var item = new CompletionItem(name);
                        item.setKind(itemKind(definition.definition().kind()));
                        item.setTextEdit(Either.forLeft(new TextEdit(new Range(replaceStart, caret), name)));
                        items.add(item);
                    }
                }
            }
        }
        for (int type : candidates.tokens.keySet()) {
            String label = fixedText(vocabulary, type);
            // Words only: punctuation such as ':' or ';' is typed, not picked from a list.
            if (label == null || !Character.isLetterOrDigit(label.codePointAt(0)) || !label.startsWith(prefix)) {
                continue;
            }
            var item = new CompletionItem(label);
            item.setKind(CompletionItemKind.Keyword);
            item.setTextEdit(Either.forLeft(new TextEdit(new Range(replaceStart, caret), label)));
            items.add(item);
        }
        return items;
    }

    static CompletionItemKind itemKind(DefinitionKind kind) {
        return switch (kind) {
            case VARIABLE -> CompletionItemKind.Variable;
            case CONSTANT -> CompletionItemKind.Constant;
            case FUNCTION -> CompletionItemKind.Function;
            case CLASS -> CompletionItemKind.Class;
            case MODULE -> CompletionItemKind.Module;
            case PROPERTY -> CompletionItemKind.Property;
            case FIELD -> CompletionItemKind.Field;
            case ENUM_MEMBER -> CompletionItemKind.EnumMember;
        };
    }

    /**
     * The outermost rule context that holds the caret token, or ends just before it, and starts
     * after {@code lastError}. Null if there is none.
     */
    static ParserRuleContext contextAfter(ParserRuleContext ctx, Token caretToken, int previousTokenIndex,
            int lastError) {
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

    /**
     * The token completion works on: the one the caret is in, or just after if it is a word
     * (so that "CONFIG_A=y|" completes "y"), otherwise the next one on the default channel.
     */
    static Token caretToken(List<Token> tokens, int caretIndex) {
        Token last = tokens.getLast();
        for (Token token : tokens) {
            if (token.getChannel() != Token.DEFAULT_CHANNEL) {
                continue;
            }
            if (token.getType() == Token.EOF || token.getStartIndex() >= caretIndex) {
                return token;
            }
            int end = token.getStopIndex() + 1;
            if (caretIndex < end || (caretIndex == end && endsWithWordCharacter(token))) {
                return token;
            }
        }
        return last;
    }

    private static boolean endsWithWordCharacter(Token token) {
        String text = token.getText();
        if (text == null || text.isEmpty()) {
            return false;
        }
        return isWordCharacter(text.codePointBefore(text.length()));
    }

    private static boolean isWordCharacter(int codePoint) {
        return Character.isLetterOrDigit(codePoint) || codePoint == '_';
    }

    private static boolean endsWithLineBreak(Token token) {
        String text = token.getText();
        return text.endsWith("\n") || text.endsWith("\r");
    }

    /** The fixed text of a token type, such as {@code y} for {@code Y : 'y';}, or null if it has none. */
    static String fixedText(Vocabulary vocabulary, int type) {
        String literal = vocabulary.getLiteralName(type);
        if (literal == null || literal.length() < 3 || !literal.startsWith("'") || !literal.endsWith("'")) {
            return null;
        }
        return literal.substring(1, literal.length() - 1).replace("\\'", "'").replace("\\\\", "\\");
    }
}
