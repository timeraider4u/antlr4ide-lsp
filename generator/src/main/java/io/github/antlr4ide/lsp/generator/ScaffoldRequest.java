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
 * @param bundle whether the build file asks for a runnable server jar
 * @param force whether files written before are overwritten
 * @param clients editor clients to write too, such as {@code vscode}, each in a folder of that name
 * @param buildFile whether to write {@code build.gradle.kts}; not when the Gradle plug-in runs the
 *     scaffold, since the build file is the one that applies it
 */
public record ScaffoldRequest(
    List<Path> grammars,
    Path projectDir,
    String packageName,
    List<Path> libs,
    boolean bundle,
    boolean force,
    List<String> clients,
    boolean buildFile) {

  public ScaffoldRequest {
    grammars = List.copyOf(grammars);
    libs = List.copyOf(libs);
    clients = List.copyOf(clients);
  }

  /** A request without editor clients. */
  public ScaffoldRequest(
      List<Path> grammars,
      Path projectDir,
      String packageName,
      List<Path> libs,
      boolean bundle,
      boolean force) {
    this(grammars, projectDir, packageName, libs, bundle, force, List.of(), true);
  }
}
