package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The pack's folder of test examples: written when missing, warned about when it looks wrong. */
class TestExamplesTest {

  @TempDir Path dir;

  private Path write(String file) throws IOException {
    Path path = dir.resolve(file);
    Files.createDirectories(path.getParent());
    return Files.writeString(path, "x\n");
  }

  @Test
  void aMissingFolderGetsAnEmptyValidFolder() throws IOException {
    Path folder = dir.resolve("calc");
    TestExamples.Result result = TestExamples.check(folder);
    assertEquals(folder.resolve("valid/.gitkeep"), result.written());
    assertEquals("", Files.readString(result.written()));
    assertEquals(
        List.of(folder + ": no test examples yet; add files to valid/ and invalid/"),
        result.warnings());
    // The next run writes nothing.
    assertNull(TestExamples.check(folder).written());
  }

  @Test
  void examplesWithAndWithoutGroupsAreFine() throws IOException {
    write("calc/valid/a.calc");
    write("calc/half-typed/invalid/b.calc");
    write("calc/half-typed/invalid/b.calc.errors.json");
    TestExamples.Result result = TestExamples.check(dir.resolve("calc"));
    assertNull(result.written());
    assertEquals(List.of(), result.warnings());
  }

  @Test
  void aGroupWithoutTheFourFoldersIsATypo() throws IOException {
    write("calc/valid/a.calc");
    write("calc/vaild/b.calc");
    assertEquals(
        List.of(
            dir.resolve("calc/vaild")
                + ": a group without valid/, invalid/, completion/ or navigation/, so its files"
                + " are not tested; is the name a typo?"),
        TestExamples.check(dir.resolve("calc")).warnings());
  }

  @Test
  void aFolderWithoutFolders() throws IOException {
    write("calc/a.calc");
    Path folder = dir.resolve("calc");
    assertEquals(
        List.of(
            folder + ": no folder for test examples; add valid/ and invalid/ with example files"),
        TestExamples.check(folder).warnings());
  }

  @Test
  void dotFilesAndFilesOutsideTheFoldersAreNoExamples() throws IOException {
    write("calc/valid/.gitkeep");
    write("calc/README.md");
    Path folder = dir.resolve("calc");
    assertEquals(
        List.of(folder + ": no test examples yet; add files to valid/ and invalid/"),
        TestExamples.check(folder).warnings());
  }

  @Test
  void aFileInPlaceOfTheFolderFails() throws IOException {
    Path file = write("calc");
    assertThrows(UncheckedIOException.class, () -> TestExamples.check(file));
    Path blocked = write("blocked");
    var e =
        assertThrows(UncheckedIOException.class, () -> TestExamples.check(blocked.resolve("x")));
    assertTrue(e.getMessage() != null);
  }
}
