package io.github.antlr4ide.lsp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.antlr.v4.runtime.CommonToken;
import org.eclipse.lsp4j.Position;
import org.junit.jupiter.api.Test;

class TextPositionsTest {

  @Test
  void linesWithEveryKindOfLineBreak() {
    var p = new TextPositions("a\nbb\r\nccc\rdddd");
    assertEquals(4, p.lineCount());
    assertEquals("a", p.line(0));
    assertEquals("bb", p.line(1));
    assertEquals("ccc", p.line(2));
    assertEquals("dddd", p.line(3));
    assertEquals("", p.line(4));
  }

  @Test
  void offsetsAreClampedToTheLine() {
    var p = new TextPositions("ab\ncd");
    assertEquals(4, p.offset(new Position(1, 1)));
    assertEquals(2, p.offset(new Position(0, 99)));
    assertEquals(5, p.offset(new Position(9, 9)));
  }

  @Test
  void codePointIndexCountsAnEmojiOnce() {
    var p = new TextPositions("😀x");
    assertEquals(1, p.codePointIndex(new Position(0, 2)));
  }

  @Test
  void endOfATokenThatSpansLines() {
    var p = new TextPositions("x = \"a\nbc\" y");
    var token = new CommonToken(1, "\"a\nbc\"");
    token.setLine(1);
    token.setCharPositionInLine(4);
    assertEquals(new Position(0, 4), p.start(token));
    assertEquals(new Position(1, 3), p.end(token));
  }

  @Test
  void linesOutsideTheTextAreEmpty() {
    var p = new TextPositions("ab\ncd");
    assertEquals("", p.line(-1));
    assertEquals("", p.line(2));
  }

  @Test
  void loneCarriageReturnAtTheEndStartsAnEmptyLine() {
    var p = new TextPositions("ab\r");
    assertEquals("ab", p.line(0));
    assertEquals("", p.line(1));
    assertEquals(3, p.offset(new Position(1, 0)));
  }

  @Test
  void endOfATokenThatSpansALoneCarriageReturn() {
    var p = new TextPositions("x = \"a\rbc\" y");
    var token = new CommonToken(1, "\"a\rbc\"");
    token.setLine(1);
    token.setCharPositionInLine(4);
    assertEquals(new Position(1, 3), p.end(token));
  }
}
