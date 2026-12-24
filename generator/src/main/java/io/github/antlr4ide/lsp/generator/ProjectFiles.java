package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes the scaffolded files people edit. A file that already exists is skipped unless {@code
 * force} is set, so that edits are never lost by accident; every file gets a line in the report.
 */
final class ProjectFiles {

  private final boolean force;
  private final List<String> report = new ArrayList<>();

  ProjectFiles(boolean force) {
    this.force = force;
  }

  void write(Path file, String text) {
    try {
      if (Files.exists(file) && !force) {
        report.add("skipped " + file + " (it exists; --force overwrites it)");
        return;
      }
      Files.createDirectories(file.toAbsolutePath().getParent());
      Files.writeString(file, text);
      report.add("wrote " + file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Copies a file the user gave, unless it is already the file in place. */
  void copy(Path from, Path to) {
    try {
      if (Files.exists(to) && Files.isSameFile(from, to)) {
        return;
      }
      write(to, Files.readString(from));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  List<String> report() {
    return List.copyOf(report);
  }
}
