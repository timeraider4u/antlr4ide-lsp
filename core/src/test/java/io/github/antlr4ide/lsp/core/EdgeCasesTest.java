package io.github.antlr4ide.lsp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.core.completion.ExprLexer;
import io.github.antlr4ide.lsp.core.completion.ExprParser;
import io.github.antlr4ide.lsp.pack.Definition;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.util.List;
import java.util.regex.Pattern;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CommonToken;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.Position;
import org.junit.jupiter.api.Test;

/** Empty, missing and unusual input across the core features, on the Expr test grammar. */
class EdgeCasesTest {

  /** A pack that only says how to parse: no highlights, definitions or references. */
  private static final class BarePack implements LanguagePack {
    @Override
    public String id() {
      return "bare";
    }

    @Override
    public List<String> filePatterns() {
      return List.of("*.expr");
    }

    @Override
    public Lexer createLexer(CharStream input) {
      return new ExprLexer(input);
    }

    @Override
    public Parser createParser(TokenStream tokens) {
      return new ExprParser(tokens);
    }

    @Override
    public String startRule() {
      return "expression";
    }
  }

  /** The Expr pack whose definitions pick the name out with a pattern. */
  private static ExprPack namedBy(Pattern pattern) {
    return new ExprPack() {
      @Override
      public List<Definition> definitions() {
        return List.of(
            new Definition(
                ExprParser.RULE_assignment, ExprLexer.ID, DefinitionKind.VARIABLE, pattern));
      }
    };
  }

  private static List<String> definedNames(LanguagePack pack, String text) {
    return Symbols.of(pack, DocumentParser.parse(pack, text), text).definitions().stream()
        .map(Symbols.Occurrence::name)
        .toList();
  }

  private static List<String> labels(List<CompletionItem> items) {
    return items.stream().map(CompletionItem::getLabel).sorted().toList();
  }

  @Test
  void packWithoutHighlightsDefinitionsOrReferences() {
    var pack = new BarePack();
    String text = "var a = a";
    assertEquals(List.of(), Highlighting.of(pack, text).getData());
    assertEquals(List.of(), Outline.of(pack, DocumentParser.parse(pack, text), text));
    assertEquals(List.of(), Symbols.of(pack, DocumentParser.parse(pack, text), text).all());
    // Where the Expr pack offers the defined name "abc", this pack offers nothing.
    assertEquals(List.of(), Completion.at(pack, "var abc = a", new Position(0, 11)));
  }

  @Test
  void namePatternWithoutAGroupTakesTheWholeMatch() {
    assertEquals(
        List.of("abc"), definedNames(namedBy(Pattern.compile("[a-c]+")), "var abcxyz = 1"));
  }

  @Test
  void namePatternThatDoesNotMatchGivesNoName() {
    assertEquals(List.of(), definedNames(namedBy(Pattern.compile("^z(\\w*)")), "var abc = 1"));
  }

  @Test
  void completionContinuesANameEndingInAnUnderscore() {
    var items = Completion.at(new ExprPack(), "var a_b = a_", new Position(0, 12));
    assertEquals(List.of("a_b"), labels(items));
  }

  @Test
  void caretPastEveryTokenFallsBackToTheLastOne() {
    // Token lists from a lexer end with EOF; without it the last token is used.
    var token = new CommonToken(ExprLexer.ID, "a");
    token.setStartIndex(0);
    token.setStopIndex(0);
    List<Token> tokens = List.of(token);
    assertEquals(token, CaretWord.caretToken(tokens, 5));
  }

  @Test
  void parseResultTellsWhetherThereWereErrors() {
    var pack = new ExprPack();
    assertFalse(DocumentParser.parse(pack, "var a = b").hasErrors());
    assertTrue(DocumentParser.parse(pack, "var a =").hasErrors());
  }
}
