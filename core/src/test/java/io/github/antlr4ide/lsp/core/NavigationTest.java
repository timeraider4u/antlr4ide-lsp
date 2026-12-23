package io.github.antlr4ide.lsp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.core.completion.ExprLexer;
import io.github.antlr4ide.lsp.core.completion.ExprParser;
import io.github.antlr4ide.lsp.pack.Definition;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import java.util.List;
import java.util.regex.Pattern;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.DocumentHighlight;
import org.eclipse.lsp4j.DocumentHighlightKind;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.junit.jupiter.api.Test;

/** Go to definition, references, highlights, rename and name completion, on the Expr grammar. */
class NavigationTest {

  private static final String URI = "file:///x.expr";
  // 0123456789012345678
  // var a = a + a()
  private static final String TEXT = "var a = a + a()";

  private final ExprPack pack = new ExprPack();
  private final Symbols symbols = Symbols.of(pack, DocumentParser.parse(pack, TEXT), TEXT);

  private static Range range(int from, int to) {
    return new Range(new Position(0, from), new Position(0, to));
  }

  @Test
  void indexHasTheDefinitionAndBothUses() {
    assertEquals(3, symbols.all().size());
    assertEquals(1, symbols.definitions().size());
    assertEquals(range(4, 5), symbols.definitions().getFirst().range());
  }

  @Test
  void definitionOfAUse() {
    assertEquals(
        List.of(new Location(URI, range(4, 5))),
        Navigation.definition(symbols, URI, new Position(0, 8)));
    // Just after the name counts too, as editors place the caret there.
    assertEquals(
        List.of(new Location(URI, range(4, 5))),
        Navigation.definition(symbols, URI, new Position(0, 9)));
  }

  @Test
  void nothingAwayFromNames() {
    assertEquals(List.of(), Navigation.definition(symbols, URI, new Position(0, 1)));
    assertEquals(List.of(), Navigation.references(symbols, URI, new Position(0, 6), true));
    assertTrue(Navigation.prepareRename(symbols, new Position(0, 1)).isEmpty());
  }

  @Test
  void referencesWithAndWithoutTheDeclaration() {
    assertEquals(
        List.of(
            new Location(URI, range(4, 5)),
            new Location(URI, range(8, 9)),
            new Location(URI, range(12, 13))),
        Navigation.references(symbols, URI, new Position(0, 12), true));
    assertEquals(
        List.of(new Location(URI, range(8, 9)), new Location(URI, range(12, 13))),
        Navigation.references(symbols, URI, new Position(0, 4), false));
  }

  @Test
  void highlightsMarkTheDefinitionAsWrite() {
    assertEquals(
        List.of(
            new DocumentHighlight(range(4, 5), DocumentHighlightKind.Write),
            new DocumentHighlight(range(8, 9), DocumentHighlightKind.Read),
            new DocumentHighlight(range(12, 13), DocumentHighlightKind.Read)),
        Navigation.highlights(symbols, new Position(0, 8)));
  }

  @Test
  void renameChangesEveryOccurrence() {
    var edit = Navigation.rename(pack, symbols, URI, new Position(0, 8), "total").orElseThrow();
    var edits = edit.getChanges().get(URI);
    assertEquals(3, edits.size());
    assertTrue(edits.stream().allMatch(e -> e.getNewText().equals("total")));
    assertEquals(
        range(4, 5),
        Navigation.prepareRename(symbols, new Position(0, 4)).orElseThrow().getRange());
  }

  @Test
  void renameRefusesNamesThatReadDifferently() {
    for (String bad : List.of("var", "two words", "1x", "", "a+b")) {
      assertThrows(
          IllegalArgumentException.class,
          () -> Navigation.rename(pack, symbols, URI, new Position(0, 8), bad),
          bad);
    }
  }

  @Test
  void completionOffersDefinedNamesWhereAUseFits() {
    String text = "var abc = a";
    var items = Completion.at(pack, text, new Position(0, 11));
    assertEquals(List.of("abc"), items.stream().map(CompletionItem::getLabel).toList());
    assertEquals(CompletionItemKind.Variable, items.getFirst().getKind());
    assertEquals(
        new Range(new Position(0, 10), new Position(0, 11)),
        items.getFirst().getTextEdit().getLeft().getRange());
  }

  @Test
  void completionOffersNoNamesWhereANameIsDefined() {
    // After "var" a new name is defined; no use fits there.
    assertEquals(List.of(), Completion.at(pack, "var abc = 1\nvar ", new Position(1, 4)));
  }

  @Test
  void eachNameMakesEveryTokenANameOfItsOwn() {
    String text = "var x = a + b";
    var pack =
        new ExprPack() {
          @Override
          public List<Definition> definitions() {
            return List.of(
                Definition.of(ExprParser.RULE_assignment, DefinitionKind.VARIABLE, ExprLexer.ID)
                    .eachName());
          }
        };
    var names =
        Symbols.of(pack, DocumentParser.parse(pack, text), text).definitions().stream()
            .map(Symbols.Occurrence::name)
            .toList();
    assertEquals(List.of("x", "a", "b"), names);
  }

  @Test
  void aNamePatternPicksTheNameOutOfTheToken() {
    String text = "var prefix_name = a";
    var pack =
        new ExprPack() {
          @Override
          public List<Definition> definitions() {
            return List.of(
                new Definition(
                    ExprParser.RULE_assignment,
                    ExprLexer.ID,
                    DefinitionKind.VARIABLE,
                    Pattern.compile("prefix_(\\w+)")));
          }
        };
    var definition =
        Symbols.of(pack, DocumentParser.parse(pack, text), text).definitions().getFirst();
    assertEquals("name", definition.name());
    assertEquals(range(11, 15), definition.range());
  }

  @Test
  void renamingANameDefinedElsewhereChangesEveryUseOfIt() {
    // "b" has no definition in this file, for example because another file defines it.
    String text = "var a = b + b";
    var undefined = Symbols.of(pack, DocumentParser.parse(pack, text), text);
    var edit = Navigation.rename(pack, undefined, URI, new Position(0, 8), "c").orElseThrow();
    assertEquals(
        List.of(range(8, 9), range(12, 13)),
        edit.getChanges().get(URI).stream().map(e -> e.getRange()).toList());
  }

  @Test
  void occurrencesByName() {
    assertEquals(3, symbols.named("a").size());
    assertEquals(List.of(), symbols.named("b"));
  }
}
