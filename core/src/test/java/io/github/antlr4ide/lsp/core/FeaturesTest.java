package io.github.antlr4ide.lsp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.core.completion.ExprLexer;
import io.github.antlr4ide.lsp.core.completion.WhiteboxLexer;
import io.github.antlr4ide.lsp.core.completion.WhiteboxParser;
import io.github.antlr4ide.lsp.pack.Highlight;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.util.List;
import java.util.Set;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SymbolKind;
import org.junit.jupiter.api.Test;

/** Highlighting, outline and completion, on the Expr test grammar. */
class FeaturesTest {

  private final ExprPack pack = new ExprPack();

  private static List<String> labels(List<CompletionItem> items) {
    return items.stream().map(CompletionItem::getLabel).sorted().toList();
  }

  @Test
  void highlightingEncodesTokensRelativeToEachOther() {
    // var x = y
    // let z = w
    var data = Highlighting.of(pack, "var x = y\nlet zz = w").getData();
    List<String> legend = Highlighting.LEGEND.getTokenTypes();
    int keyword = legend.indexOf("keyword");
    int name = legend.indexOf("variable");
    int operator = legend.indexOf("operator");
    assertEquals(
        List.of(
            0, 0, 3, keyword, 0, 0, 4, 1, name, 0, 0, 2, 1, operator, 0, 0, 2, 1, name, 0, 1, 0, 3,
            keyword, 0, 0, 4, 2, name, 0, 0, 3, 1, operator, 0, 0, 2, 1, name, 0),
        data);
  }

  @Test
  void legendHasOneTypePerHighlight() {
    assertEquals(Highlight.values().length, Highlighting.LEGEND.getTokenTypes().size());
    assertEquals(Highlight.values().length, Set.copyOf(Highlighting.LEGEND.getTokenTypes()).size());
    assertTrue(
        Highlighting.LEGEND.getTokenTypes().containsAll(List.of("keyword", "variable", "type")));
  }

  @Test
  void outlineHasTheDefinedName() {
    String text = "var answer = a + b";
    var symbols = Outline.of(pack, DocumentParser.parse(pack, text), text);
    assertEquals(1, symbols.size());
    var symbol = symbols.getFirst();
    assertEquals("answer", symbol.getName());
    assertEquals(SymbolKind.Variable, symbol.getKind());
    assertEquals(new Range(new Position(0, 4), new Position(0, 10)), symbol.getSelectionRange());
    assertEquals(new Range(new Position(0, 0), new Position(0, 18)), symbol.getRange());
  }

  @Test
  void outlineSkipsNamesMadeUpByErrorRecovery() {
    // The parser makes up the missing name; it must not take a name from elsewhere.
    // ("var = a" is different: recovery drops the '=' and "a" really is the name.)
    String text = "var =";
    assertEquals(List.of(), Outline.of(pack, DocumentParser.parse(pack, text), text));
  }

  /** Whitebox, from antlr4-c3's tests: test3 is LOREM IPSUM? rule13 AMET+ CONSECTETUR. */
  private final LanguagePack whitebox =
      new LanguagePack() {
        @Override
        public String id() {
          return "whitebox";
        }

        @Override
        public List<String> filePatterns() {
          return List.of();
        }

        @Override
        public Lexer createLexer(CharStream input) {
          return new WhiteboxLexer(input);
        }

        @Override
        public Parser createParser(TokenStream tokens) {
          return new WhiteboxParser(tokens);
        }

        @Override
        public String startRule() {
          return "test3";
        }
      };

  @Test
  void completionOffersTheWordsThatMayComeNext() {
    assertEquals(List.of("LOREM"), labels(Completion.at(whitebox, "", new Position(0, 0))));
    assertEquals(
        List.of("AMET", "DOLOR", "IPSUM", "SIT"),
        labels(Completion.at(whitebox, "LOREM ", new Position(0, 6))));
  }

  @Test
  void completionAfterAnErrorBeforeTheFirstWord() {
    // '$' is no token: the error comes before the first word, which the caret is right after.
    assertEquals(List.of("LOREM"), labels(Completion.at(whitebox, "$ LOREM", new Position(0, 7))));
  }

  @Test
  void completionFiltersByWhatIsTypedAndReplacesIt() {
    var items = Completion.at(whitebox, "LOREM IP", new Position(0, 8));
    assertEquals(List.of("IPSUM"), labels(items));
    var edit = items.getFirst().getTextEdit().getLeft();
    assertEquals(new Range(new Position(0, 6), new Position(0, 8)), edit.getRange());
    assertEquals("IPSUM", edit.getNewText());
  }

  @Test
  void completionInTheMiddleOfAWordUsesTheTextBeforeTheCaret() {
    var items = Completion.at(whitebox, "LOREM DOLOR", new Position(0, 7));
    assertEquals(List.of("DOLOR"), labels(items));
    assertEquals(
        new Range(new Position(0, 6), new Position(0, 7)),
        items.getFirst().getTextEdit().getLeft().getRange());
  }

  @Test
  void completionLooksAtTheCaretNotAtTheEndOfTheText() {
    assertEquals(
        List.of("AMET", "DOLOR", "IPSUM", "SIT"),
        labels(Completion.at(whitebox, "LOREM \nAMET CONSECTETUR", new Position(0, 6))));
  }

  @Test
  void completionOffersNothingForTokensWithoutFixedText() {
    // At the start of an Expr only VAR, LET (case-insensitive) and ID are possible.
    assertEquals(List.of(), Completion.at(pack, "", new Position(0, 0)));
  }

  @Test
  void completionOffersNoPunctuation() {
    // Operators and '(' may follow, but punctuation is typed, not picked from a list.
    assertEquals(List.of(), labels(Completion.at(pack, "var c = a ", new Position(0, 10))));
  }

  @Test
  void fixedTextComesFromLiteralNames() {
    assertEquals("=", Completion.fixedText(ExprLexer.VOCABULARY, ExprLexer.EQUAL));
    assertNull(Completion.fixedText(ExprLexer.VOCABULARY, ExprLexer.ID));
    assertNull(Completion.fixedText(ExprLexer.VOCABULARY, ExprLexer.VAR));
    assertTrue(Completion.fixedText(ExprLexer.VOCABULARY, ExprLexer.PLUS).equals("+"));
  }
}
