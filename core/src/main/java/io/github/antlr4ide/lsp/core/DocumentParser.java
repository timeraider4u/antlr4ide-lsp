package io.github.antlr4ide.lsp.core;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;

import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;

import io.github.antlr4ide.lsp.pack.LanguagePack;

/** Parses a document with a pack's generated lexer and parser. */
public final class DocumentParser {

    private DocumentParser() {}

    public static ParseResult parse(LanguagePack pack, String text) {
        var errors = new ArrayList<SyntaxError>();
        var listener = new CollectingListener(errors);

        var lexer = pack.createLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(listener);

        var parser = pack.createParser(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(listener);

        ParserRuleContext tree = invokeStartRule(pack, parser);
        return new ParseResult(tree, errors);
    }

    private static ParserRuleContext invokeStartRule(LanguagePack pack, Parser parser) {
        String rule = pack.startRule();
        try {
            var method = parser.getClass().getMethod(rule);
            return (ParserRuleContext) method.invoke(parser);
        } catch (NoSuchMethodException | ClassCastException e) {
            throw new IllegalStateException(
                    "Pack '" + pack.id() + "': " + parser.getClass().getName() + " has no rule '" + rule + "'", e);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Pack '" + pack.id() + "': rule '" + rule + "' is not public", e);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException re) {
                throw re;
            }
            throw new IllegalStateException("Pack '" + pack.id() + "': rule '" + rule + "' failed", e.getCause());
        }
    }

    private static final class CollectingListener extends BaseErrorListener {
        private final List<SyntaxError> errors;

        CollectingListener(List<SyntaxError> errors) {
            this.errors = errors;
        }

        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line,
                int charPositionInLine, String msg, RecognitionException e) {
            int length = 1;
            if (offendingSymbol instanceof Token token && token.getType() != Token.EOF
                    && token.getStartIndex() >= 0 && token.getStopIndex() >= token.getStartIndex()) {
                length = token.getStopIndex() - token.getStartIndex() + 1;
            }
            errors.add(new SyntaxError(line, charPositionInLine, length, msg));
        }
    }
}
