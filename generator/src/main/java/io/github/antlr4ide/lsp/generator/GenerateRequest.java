package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.List;

/**
 * What {@link Generator#generate} writes the pack's base class from.
 *
 * @param grammars the {@code .g4} files
 * @param config the config file, or {@code null} for {@code <Name>.antlr4ide.json} next to the
 *     parser grammar
 * @param packageName the Java package, or {@code null} for the one in the grammar's {@code @header}
 * @param outDir the source folder the base class is written to, under its package folders
 * @param guessesDir the folder for {@code <id>.guesses.json}, or {@code null} for {@code outDir}
 * @param writeConfig whether a missing config file is written first, with the guesses
 */
public record GenerateRequest(
    List<Path> grammars,
    Path config,
    String packageName,
    Path outDir,
    Path guessesDir,
    boolean writeConfig) {

  public GenerateRequest {
    grammars = List.copyOf(grammars);
  }

  /** Writes the guesses next to the base class, and never a config file. */
  public GenerateRequest(List<Path> grammars, Path config, String packageName, Path outDir) {
    this(grammars, config, packageName, outDir, null, false);
  }
}
