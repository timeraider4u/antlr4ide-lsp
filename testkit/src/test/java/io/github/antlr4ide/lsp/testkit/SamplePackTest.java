package io.github.antlr4ide.lsp.testkit;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.testkit.sample.SamplePack;

/** Runs the examples in src/test/antlr4ide/sample, the way a real pack uses the testkit. */
class SamplePackTest extends PackTestSuite {

  @Override
  protected LanguagePack pack() {
    return new SamplePack();
  }
}
