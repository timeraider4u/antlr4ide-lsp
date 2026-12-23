package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.List;

/**
 * What {@link Generator#scaffold} writes a pack project from.
 *
 * @param grammars the {@code .g4} files; copied into {@code src/main/antlr} if they lie elsewhere
 * @param projectDir the pack's project folder
 * @param packageName the Java package, or {@code null} for the one in the grammar's {@code @header}
 * @param libs extra Java files the grammar needs, such as a lexer superclass; copied into the
 *     package
 * @param bundle whether the build file gets a task for a runnable server jar
 * @param force whether files written before are overwritten
 */
public record ScaffoldRequest(
    List<Path> grammars,
    Path projectDir,
    String packageName,
    List<Path> libs,
    boolean bundle,
    boolean force) {

  public ScaffoldRequest {
    grammars = List.copyOf(grammars);
    libs = List.copyOf(libs);
  }
}
