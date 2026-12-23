package io.github.antlr4ide.lsp.testkit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class SuiteFilesTest {

  @Test
  void examplesLeaveOutExpectationsAndDotFiles() {
    assertTrue(SuiteFiles.isExample(Path.of("valid/a.let")));
    assertFalse(SuiteFiles.isExample(Path.of("valid/a.let.highlight")));
    // The scaffold keeps an empty suite folder in git with a .gitkeep.
    assertFalse(SuiteFiles.isExample(Path.of("valid/.gitkeep")));
  }
}
