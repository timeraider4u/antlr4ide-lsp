package io.github.antlr4ide.lsp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.util.List;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;
import org.junit.jupiter.api.Test;

class PackRegistryTest {

  record FakePack(String id, List<String> filePatterns) implements LanguagePack {
    @Override
    public Lexer createLexer(CharStream input) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Parser createParser(TokenStream tokens) {
      throw new UnsupportedOperationException();
    }

    @Override
    public String startRule() {
      return "file";
    }
  }

  private final LanguagePack config = new FakePack("dotconfig", List.of(".config"));
  private final LanguagePack g4 = new FakePack("antlr4", List.of("*.g4"));
  private final PackRegistry registry = PackRegistry.of(config, g4);

  @Test
  void matchesOnFileNameOnly() {
    assertEquals(config, registry.forUri("file:///src/linux/.config").orElseThrow());
    assertEquals(g4, registry.forUri("file:///work/grammars/C.g4").orElseThrow());
    assertEquals(g4, registry.forUri("file:///work/my%20grammars/C.g4").orElseThrow());
  }

  @Test
  void unknownFilesHaveNoPack() {
    assertTrue(registry.forUri("file:///src/linux/Makefile").isEmpty());
    assertTrue(registry.forUri("file:///src/linux/old.config").isEmpty());
    assertTrue(registry.forUri("file:///g4/").isEmpty());
    assertTrue(registry.forUri("not a uri").isEmpty());
    // No path at all, and an empty one.
    assertTrue(registry.forUri("untitled:Untitled-1").isEmpty());
    assertTrue(registry.forUri("https://example.org").isEmpty());
  }

  @Test
  void singlePackHandlesEveryFile() {
    assertEquals(config, PackRegistry.single(config).forUri("file:///anything.txt").orElseThrow());
  }
}
