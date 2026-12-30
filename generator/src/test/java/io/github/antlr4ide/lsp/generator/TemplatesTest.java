package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplatesTest {

  record Entry(String name, int size) {}

  @Test
  void readsRecordComponents() {
    assertEquals("a=3", Templates.render("test.stg", "entry", Map.of("e", new Entry("a", 3))));
  }

  @Test
  void unknownPropertyFails() {
    var e =
        assertThrows(
            IllegalStateException.class,
            () -> Templates.render("test.stg", "unknownProperty", Map.of("e", new Entry("a", 3))));
    assertTrue(e.getMessage().contains("colour"), e.getMessage());
  }

  @Test
  void undefinedAttributeFails() {
    var e =
        assertThrows(
            IllegalStateException.class,
            () -> Templates.render("test.stg", "undefinedAttribute", Map.of()));
    assertTrue(e.getMessage().contains("nothing"), e.getMessage());
  }

  @Test
  void syntaxErrorFails() {
    assertThrows(
        IllegalStateException.class, () -> Templates.render("broken.stg", "broken", Map.of()));
  }

  @Test
  void missingTemplateOrGroupFails() {
    var e =
        assertThrows(
            IllegalStateException.class, () -> Templates.render("test.stg", "none", Map.of()));
    assertTrue(e.getMessage().contains("no template none"), e.getMessage());
    assertThrows(
        IllegalStateException.class, () -> Templates.render("none.stg", "entry", Map.of()));
  }

  @Test
  void attributeTheTemplateDoesNotTakeFails() {
    assertThrows(
        IllegalArgumentException.class,
        () -> Templates.render("test.stg", "entry", Map.of("other", 1)));
  }

  @Test
  void versionsOfTheBuild() {
    assertTrue(Templates.versions().containsKey("version"));
    assertTrue(Templates.versions().containsKey("npm.engine/vscode"));
  }
}
