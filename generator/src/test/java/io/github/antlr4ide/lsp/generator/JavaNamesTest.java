package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class JavaNamesTest {

  @Test
  void className() {
    assertEquals("Dotconfig", JavaNames.className("dotconfig"));
    assertEquals("Antlr4", JavaNames.className("antlr4"));
    assertEquals("KernelConfig", JavaNames.className("kernel-config"));
    assertEquals("AB", JavaNames.className("a--b"));
  }

  @Test
  void quote() {
    assertEquals("\"a\\\"b\\\\c\\n\\r\\t\\u0001\"", JavaNames.quote("a\"b\\c\n\r\t\u0001"));
  }

  @Test
  void packagePath() {
    assertEquals("at/jku/weiner", JavaNames.packagePath("at.jku.weiner"));
  }
}
