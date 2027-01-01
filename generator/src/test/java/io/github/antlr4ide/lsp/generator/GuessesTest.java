package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.antlr4ide.lsp.pack.Highlight;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GuessesTest {

  private static Optional<Highlight> guess(String name, String literal) {
    return Guesses.highlight(new TokenInfo(name, 1, literal));
  }

  @Test
  void literals() {
    assertEquals(Optional.of(Highlight.KEYWORD), guess("T__0", "'let'"));
    assertEquals(Optional.of(Highlight.OPERATOR), guess("ARROW", "'->'"));
    assertEquals(Optional.empty(), guess("LPAREN", "'('"));
    assertEquals(Optional.empty(), guess("SEMI", "';'"));
    // Neither a word nor symbols only.
    assertEquals(Optional.empty(), guess("HEX_PREFIX", "'0x'"));
    // The literal decides, not the name.
    assertEquals(Optional.of(Highlight.KEYWORD), guess("STRING_KEYWORD", "'string'"));
  }

  @Test
  void names() {
    assertEquals(Optional.of(Highlight.COMMENT), guess("LINE_COMMENT", null));
    assertEquals(Optional.of(Highlight.COMMENT), guess("BlockComment", null));
    assertEquals(Optional.of(Highlight.STRING), guess("StringLiteral", null));
    assertEquals(Optional.of(Highlight.NUMBER), guess("IntLiteral", null));
    assertEquals(Optional.of(Highlight.NUMBER), guess("HEX", null));
    assertEquals(Optional.of(Highlight.NUMBER), guess("FLOAT_NUMBER", null));
    assertEquals(Optional.of(Highlight.NAME), guess("Identifier", null));
    assertEquals(Optional.of(Highlight.NAME), guess("ID", null));
    // A part of the name must match, not any letters in it.
    assertEquals(Optional.empty(), guess("VALID", null));
    assertEquals(Optional.empty(), guess("WS", null));
  }

  @Test
  void nameParts() {
    assertEquals(Set.of("LINE", "COMMENT"), Guesses.nameParts("LINE_COMMENT"));
    assertEquals(Set.of("LINE", "COMMENT"), Guesses.nameParts("LineComment"));
    assertEquals(Set.of("INT", "LITERAL2"), Guesses.nameParts("Int_Literal2"));
  }

  @Test
  void filePatterns() {
    assertEquals(List.of("*.let"), Guesses.filePatterns(TestGrammars.letModel()));
  }
}
