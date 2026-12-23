package io.github.antlr4ide.lsp.testkit.sample;

import java.util.List;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;

import io.github.antlr4ide.lsp.pack.LanguagePack;

public final class SamplePack implements LanguagePack {

    @Override
    public String id() {
        return "sample";
    }

    @Override
    public List<String> filePatterns() {
        return List.of("*.sample");
    }

    @Override
    public Lexer createLexer(CharStream input) {
        return new SampleLexer(input);
    }

    @Override
    public Parser createParser(TokenStream tokens) {
        return new SampleParser(tokens);
    }

    @Override
    public String startRule() {
        return "file";
    }
}
