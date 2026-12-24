package at.jku.weiner.kefax.kbuild;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.testkit.PackTestSuite;

/** Runs the suites in src/test/suites: valid/, invalid/, completion/ and navigation/ examples. */
class KbuildPackTest extends PackTestSuite {

  @Override
  protected LanguagePack pack() {
    return new KbuildPack();
  }
}
