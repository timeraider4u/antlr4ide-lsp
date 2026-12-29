package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes the files of a client project that people edit. A file that already exists is kept, so
 * that edits are never lost; every file gets a line in the report.
 */
final class ProjectFiles {

  private final List<String> report = new ArrayList<>();

  void write(Path file, String text) {
    try {
      if (Files.exists(file)) {
        report.add("skipped " + file + " (it exists; delete it to have it written again)");
        return;
      }
      Files.createDirectories(file.toAbsolutePath().getParent());
      Files.writeString(file, text);
      report.add("wrote " + file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  List<String> report() {
    return List.copyOf(report);
  }
}
