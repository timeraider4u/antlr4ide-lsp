package io.github.antlr4ide.lsp.core;

import java.util.List;

import org.antlr.v4.runtime.ParserRuleContext;

/** The parse tree of a document and the syntax errors found on the way. */
public record ParseResult(ParserRuleContext tree, List<SyntaxError> errors) {

    public ParseResult {
        errors = List.copyOf(errors);
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }
}
