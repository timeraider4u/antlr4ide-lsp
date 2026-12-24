package io.github.antlr4ide.lsp.testkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExpectedErrorTest {

  @TempDir Path dir;

  private List<ExpectedError> read(String json) throws IOException {
    return ExpectedError.read(Files.writeString(dir.resolve("a.errors.json"), json));
  }

  @Test
  void readsEntriesWithAndWithoutMessage() throws IOException {
    assertEquals(
        List.of(new ExpectedError(1, 2, null), new ExpectedError(3, 4, "missing")),
        read(
            "[{\"line\": 1, \"column\": 2}, {\"line\": 3, \"column\": 4, \"message\": \"missing\"}]"));
  }

  @Test
  void matchesPositionAndPartOfTheMessage() {
    var actual = new ReportedError(3, 4, "missing ';' at 'x'");
    assertTrue(new ExpectedError(3, 4, null).matches(actual));
    assertTrue(new ExpectedError(3, 4, "missing ';'").matches(actual));
    assertFalse(new ExpectedError(3, 4, "extraneous").matches(actual));
    assertFalse(new ExpectedError(3, 5, null).matches(actual));
    assertFalse(new ExpectedError(2, 4, null).matches(actual));
    assertEquals("3:4", new ExpectedError(3, 4, null).toString());
    assertEquals("3:4 ...missing...", new ExpectedError(3, 4, "missing").toString());
  }

  @Test
  void problemsInTheFile() {
    assertTrue(
        assertThrows(IOException.class, () -> read("[{\"line\": 1}]"))
            .getMessage()
            .endsWith("a.errors.json: every entry needs line and column in {\"line\":1}"));
    assertTrue(
        assertThrows(IOException.class, () -> read("[1]"))
            .getMessage()
            .endsWith(": every entry must be an object"));
    assertTrue(
        assertThrows(IOException.class, () -> read("{}"))
            .getMessage()
            .endsWith(": expected a JSON array with entries of {line, column, message?}"));
  }
}
