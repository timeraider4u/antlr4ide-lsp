package io.github.antlr4ide.lsp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.antlr4ide.lsp.pack.DefinitionKind;
import java.util.EnumMap;
import java.util.Map;
import org.antlr.v4.runtime.VocabularyImpl;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.SymbolKind;
import org.junit.jupiter.api.Test;

/** How definition kinds and token literals become protocol values. */
class KindsAndLiteralsTest {

  @Test
  void everyDefinitionKindHasAnOutlineAndACompletionKind() {
    var symbolKinds = new EnumMap<DefinitionKind, SymbolKind>(DefinitionKind.class);
    symbolKinds.putAll(
        Map.of(
            DefinitionKind.VARIABLE, SymbolKind.Variable,
            DefinitionKind.CONSTANT, SymbolKind.Constant,
            DefinitionKind.FUNCTION, SymbolKind.Function,
            DefinitionKind.CLASS, SymbolKind.Class,
            DefinitionKind.MODULE, SymbolKind.Module,
            DefinitionKind.PROPERTY, SymbolKind.Property,
            DefinitionKind.FIELD, SymbolKind.Field,
            DefinitionKind.ENUM_MEMBER, SymbolKind.EnumMember));
    var itemKinds = new EnumMap<DefinitionKind, CompletionItemKind>(DefinitionKind.class);
    itemKinds.putAll(
        Map.of(
            DefinitionKind.VARIABLE, CompletionItemKind.Variable,
            DefinitionKind.CONSTANT, CompletionItemKind.Constant,
            DefinitionKind.FUNCTION, CompletionItemKind.Function,
            DefinitionKind.CLASS, CompletionItemKind.Class,
            DefinitionKind.MODULE, CompletionItemKind.Module,
            DefinitionKind.PROPERTY, CompletionItemKind.Property,
            DefinitionKind.FIELD, CompletionItemKind.Field,
            DefinitionKind.ENUM_MEMBER, CompletionItemKind.EnumMember));
    for (DefinitionKind kind : DefinitionKind.values()) {
      assertEquals(symbolKinds.get(kind), Outline.kind(kind), kind.name());
      assertEquals(itemKinds.get(kind), Completion.itemKind(kind), kind.name());
    }
  }

  @Test
  void onlyQuotedLiteralsAreFixedText() {
    var vocabulary =
        new VocabularyImpl(
            new String[] {null, null, "''", "'ab", "ab'", "'ab'", "'it\\'s'"}, new String[0]);
    assertNull(Completion.fixedText(vocabulary, 1), "no literal");
    assertNull(Completion.fixedText(vocabulary, 2), "empty literal");
    assertNull(Completion.fixedText(vocabulary, 3), "no closing quote");
    assertNull(Completion.fixedText(vocabulary, 4), "no opening quote");
    assertEquals("ab", Completion.fixedText(vocabulary, 5));
    assertEquals("it's", Completion.fixedText(vocabulary, 6));
  }
}
