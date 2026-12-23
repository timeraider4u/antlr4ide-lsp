package io.github.antlr4ide.lsp.core;

import java.util.List;
import java.util.Map;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;

import io.github.antlr4ide.lsp.core.completion.ExprLexer;
import io.github.antlr4ide.lsp.core.completion.ExprParser;
import io.github.antlr4ide.lsp.pack.Definition;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.Highlight;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.pack.Reference;

/** A pack over antlr4-c3's Expr test grammar, to test core features without a real pack. */
class ExprPack implements LanguagePack {

    @Override
    public String id() {
        return "expr";
    }

    @Override
    public List<String> filePatterns() {
        return List.of("*.expr");
    }

    @Override
    public Lexer createLexer(CharStream input) {
        return new ExprLexer(input);
    }

    @Override
    public Parser createParser(TokenStream tokens) {
        return new ExprParser(tokens);
    }

    @Override
    public String startRule() {
        return "expression";
    }

    @Override
    public Map<Integer, Highlight> highlights() {
        return Map.of(ExprLexer.VAR, Highlight.KEYWORD, ExprLexer.LET, Highlight.KEYWORD,
                ExprLexer.ID, Highlight.NAME, ExprLexer.EQUAL, Highlight.OPERATOR);
    }

    @Override
    public List<Definition> definitions() {
        return List.of(new Definition(ExprParser.RULE_assignment, ExprLexer.ID, DefinitionKind.VARIABLE));
    }

    @Override
    public List<Reference> references() {
        return List.of(Reference.of(ExprParser.RULE_variableRef, ExprLexer.ID),
                Reference.of(ExprParser.RULE_functionRef, ExprLexer.ID));
    }
}
