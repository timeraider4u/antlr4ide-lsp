package io.github.antlr4ide.lsp.pack.antlr4;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.testkit.PackTestSuite;

class Antlr4PackTest extends PackTestSuite {

    @Override
    protected LanguagePack pack() {
        return new Antlr4Pack();
    }
}
