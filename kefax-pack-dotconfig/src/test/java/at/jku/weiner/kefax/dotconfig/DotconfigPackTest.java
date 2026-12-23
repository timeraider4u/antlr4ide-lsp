package at.jku.weiner.kefax.dotconfig;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.testkit.PackTestSuite;

class DotconfigPackTest extends PackTestSuite {

    @Override
    protected LanguagePack pack() {
        return new DotconfigPack();
    }
}
