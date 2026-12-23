package io.github.antlr4ide.lsp.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.Test;

class DefinitionReferenceTest {

  @Test
  void definitionNeedsANameTokenType() {
    var thrown =
        assertThrows(IllegalArgumentException.class, () -> Definition.of(1, DefinitionKind.CLASS));
    assertEquals("a definition needs at least one name token type", thrown.getMessage());
  }

  @Test
  void referenceNeedsANameTokenType() {
    var thrown = assertThrows(IllegalArgumentException.class, () -> Reference.of(1));
    assertEquals("a reference needs at least one name token type", thrown.getMessage());
  }

  @Test
  void eachNameKeepsTheRestOfTheReference() {
    var reference = Reference.of(3, 7, 8).to(DefinitionKind.FUNCTION);
    var each = reference.eachName();
    assertFalse(reference.each());
    assertTrue(each.each());
    assertEquals(3, each.ruleIndex());
    assertEquals(Set.of(7, 8), each.nameTokenTypes());
    assertTrue(each.accepts(DefinitionKind.FUNCTION));
    assertFalse(each.accepts(DefinitionKind.VARIABLE));
  }
}
