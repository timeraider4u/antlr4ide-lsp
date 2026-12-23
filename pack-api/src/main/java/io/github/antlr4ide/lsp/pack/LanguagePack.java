package io.github.antlr4ide.lsp.pack;

import java.util.List;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;

/**
 * Everything that differs between languages. The core does the rest.
 *
 * <p>A pack registers itself for {@link java.util.ServiceLoader} in
 * {@code META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack}. The core finds every
 * pack on its class path at startup.
 *
 * <p>This interface is still being shaped by the first two hand-written packs (phases 1 and
 * 2). Highlighting, outline and name definitions and uses are added there.
 */
public interface LanguagePack {

    /** A short, unique, lower-case id, for example {@code dotconfig} or {@code antlr4}. */
    String id();

    /**
     * File names or glob patterns this pack handles, matched against the file name only, for
     * example {@code .config} or {@code *.g4}.
     */
    List<String> filePatterns();

    /** Creates the generated lexer for the given input. */
    Lexer createLexer(CharStream input);

    /** Creates the generated parser for the given tokens. */
    Parser createParser(TokenStream tokens);

    /** The name of the parser rule that matches a whole file, for example {@code grammarSpec}. */
    String startRule();
}
