package at.jku.weiner.kefax.dotconfig;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.testkit.PackTestSuite;
import org.junit.jupiter.api.Test;

class DotconfigPackTest extends PackTestSuite {

  @Override
  protected LanguagePack pack() {
    return new DotconfigPack();
  }

  @Test
  void id() {
    assertEquals("dotconfig", new DotconfigPack().id());
  }
}
