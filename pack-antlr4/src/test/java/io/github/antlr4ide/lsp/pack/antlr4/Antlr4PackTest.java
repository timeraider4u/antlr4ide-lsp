package io.github.antlr4ide.lsp.pack.antlr4;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.testkit.PackTestSuite;
import org.junit.jupiter.api.Test;

class Antlr4PackTest extends PackTestSuite {

  @Override
  protected LanguagePack pack() {
    return new Antlr4Pack();
  }

  @Test
  void id() {
    assertEquals("antlr4", new Antlr4Pack().id());
  }
}
