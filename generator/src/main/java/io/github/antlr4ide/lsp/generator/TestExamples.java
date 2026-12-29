package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * A pack's folder of test examples, {@code src/test/antlr4ide/<pack>/} (decision 23). {@code
 * valid}, {@code invalid}, {@code completion} and {@code navigation} hold the examples; any other
 * folder is a group that holds them again. A missing folder is written with an empty {@code
 * valid/}, and what looks wrong is a warning.
 */
final class TestExamples {

  /** The folders of examples, in the pack's folder or in a group. */
  static final List<String> FOLDERS = List.of("valid", "invalid", "completion", "navigation");

  /**
   * What the check did.
   *
   * @param written the file written, {@code valid/.gitkeep} of a missing folder, or {@code null}
   * @param warnings what looks wrong, one line each
   */
  record Result(Path written, List<String> warnings) {

    Result {
      warnings = List.copyOf(warnings);
    }
  }

  private TestExamples() {}

  /** Writes the folder if it is missing, and warns about what looks wrong in it. */
  static Result check(Path folder) {
    Path written = null;
    if (!Files.exists(folder)) {
      written = write(folder.resolve("valid/.gitkeep"));
    }
    var warnings = new ArrayList<String>();
    List<Path> folders = folders(folder);
    List<Path> groups = folders.stream().filter(dir -> !isExampleFolder(dir)).toList();
    if (folders.isEmpty()) {
      warnings.add(
          folder + ": no folder for test examples; add valid/ and invalid/ with example files");
      return new Result(written, warnings);
    }
    for (Path group : groups) {
      if (folders(group).stream().noneMatch(TestExamples::isExampleFolder)) {
        warnings.add(
            group
                + ": a group without valid/, invalid/, completion/ or navigation/, so its files"
                + " are not tested; is the name a typo?");
      }
    }
    if (!hasExamples(folder)) {
      warnings.add(folder + ": no test examples yet; add files to valid/ and invalid/");
    }
    return new Result(written, warnings);
  }

  private static boolean isExampleFolder(Path dir) {
    return FOLDERS.contains(dir.getFileName().toString());
  }

  /**
   * Whether a file that is not a dot-file such as {@code .gitkeep} lies in an example folder of the
   * pack's folder or of a group.
   */
  private static boolean hasExamples(Path folder) {
    for (Path dir : folders(folder)) {
      List<Path> exampleFolders = isExampleFolder(dir) ? List.of(dir) : folders(dir);
      for (Path examples : exampleFolders) {
        if (isExampleFolder(examples)
            && entries(examples).stream()
                .anyMatch(
                    f -> Files.isRegularFile(f) && !f.getFileName().toString().startsWith("."))) {
          return true;
        }
      }
    }
    return false;
  }

  private static List<Path> folders(Path dir) {
    return entries(dir).stream().filter(Files::isDirectory).toList();
  }

  private static List<Path> entries(Path dir) {
    try (Stream<Path> entries = Files.list(dir)) {
      return entries.sorted().toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Path write(Path file) {
    try {
      Files.createDirectories(file.getParent());
      return Files.writeString(file, "");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
