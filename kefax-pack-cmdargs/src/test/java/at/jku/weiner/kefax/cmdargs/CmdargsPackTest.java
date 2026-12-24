package at.jku.weiner.kefax.cmdargs;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.testkit.PackTestSuite;

/** Runs the suites in src/test/suites: valid/, invalid/, completion/ and navigation/ examples. */
class CmdargsPackTest extends PackTestSuite {

  @Override
  protected LanguagePack pack() {
    return new CmdargsPack();
  }
}
