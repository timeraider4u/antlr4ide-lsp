package io.github.antlr4ide.lsp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class DiagnosticsTest {

  @Test
  void convertsToZeroBasedRanges() {
    var d =
        Diagnostics.of(List.of(new SyntaxError(2, 4, 3, "boom")), "first\nabc def ghi\n")
            .getFirst();
    assertEquals(1, d.getRange().getStart().getLine());
    assertEquals(4, d.getRange().getStart().getCharacter());
    assertEquals(7, d.getRange().getEnd().getCharacter());
    assertEquals("boom", d.getMessage().getLeft());
  }

  @Test
  void countsCharactersOutsideTheBasicPlaneAsTwoUnits() {
    // "😀" is one code point for ANTLR and two UTF-16 units for the protocol.
    var d = Diagnostics.of(List.of(new SyntaxError(1, 2, 1, "x")), "😀 ?").getFirst();
    assertEquals(3, d.getRange().getStart().getCharacter());
    assertEquals(4, d.getRange().getEnd().getCharacter());
  }

  @Test
  void errorAtEndOfFileGetsAOneCharacterRange() {
    var d = Diagnostics.of(List.of(new SyntaxError(1, 3, 1, "eof")), "abc").getFirst();
    assertEquals(3, d.getRange().getStart().getCharacter());
    assertEquals(4, d.getRange().getEnd().getCharacter());
  }

  @Test
  void errorWithoutLengthGetsAOneCharacterRange() {
    var d = Diagnostics.of(List.of(new SyntaxError(1, 1, 0, "here")), "abc").getFirst();
    assertEquals(1, d.getRange().getStart().getCharacter());
    assertEquals(2, d.getRange().getEnd().getCharacter());
  }
}
