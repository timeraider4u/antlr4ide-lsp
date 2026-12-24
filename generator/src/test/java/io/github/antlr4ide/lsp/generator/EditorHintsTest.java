package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EditorHintsTest {

  private static EditorHints hints(Path dir, String grammar) throws IOException {
    Path file = Files.writeString(dir.resolve("T.g4"), "grammar T;\nfile : X* EOF ;\n" + grammar);
    return new GrammarReader().read(List.of(file)).editorHints();
  }

  @Test
  void combinedGrammar() {
    EditorHints hints = TestGrammars.letModel().editorHints();
    assertEquals(
        new EditorHints("//", List.of(), List.of(List.of("(", ")")), List.of("\"")), hints);
  }

  @Test
  void splitGrammar() {
    EditorHints hints = TestGrammars.calcModel().editorHints();
    assertEquals(new EditorHints(null, List.of("/*", "*/"), List.of(), List.of()), hints);
  }

  @Test
  void theShortestMarkersAndRulesItRefersTo(@TempDir Path dir) throws IOException {
    EditorHints hints =
        hints(
            dir,
            """
            X : [a-z]+ ;
            DOC_COMMENT : '///' ~[\\r\\n]* -> skip ;
            COMMENT : LineComment -> skip ;
            BLOCK_COMMENT : '/*' .*? ('*/' | EOF) -> skip ;
            JAVADOC_COMMENT : '/**' .*? '*/' -> skip ;
            STRING : '\\'' ~'\\''* '\\'' | '"' ~'"'* '"' ;
            fragment LineComment : '//' ~[\\r\\n]* ;
            """);
    assertEquals(new EditorHints("//", List.of("/*", "*/"), List.of(), List.of("'", "\"")), hints);
  }

  /** A comment that does not plainly run to the line end, or a string not in quotes: no guess. */
  @Test
  void unclearRulesGiveNoGuess(@TempDir Path dir) throws IOException {
    EditorHints hints =
        hints(
            dir,
            """
            X : [a-z]+ ;
            LBRACK : '[' ;
            LBRACE : '{' ;
            COMMENT : '#' [a-z]* -> skip ;
            REM_COMMENT : 'REM' ;
            PASCAL_COMMENT : '(*' .*? ('*' ')' | EOF) -> skip ;
            STRING : '`' ~'`'* '`' ;
            RAW_STR : [rR] '"' ~'"'* '"' ;
            """);
    assertEquals(new EditorHints(null, List.of(), List.of(), List.of()), hints);
  }

  @Test
  void bracketsNeedBothHalvesAsTokens(@TempDir Path dir) throws IOException {
    EditorHints hints =
        hints(
            dir,
            """
            X : [a-z]+ ;
            LBRACE : '{' ;
            RBRACE : '}' ;
            LBRACK : '[' ;
            RBRACK : ']' ;
            """);
    assertEquals(List.of(List.of("{", "}"), List.of("[", "]")), hints.brackets());
  }
}
