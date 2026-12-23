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
 */
public record GenerateRequest(List<Path> grammars, Path config, String packageName, Path outDir) {

  public GenerateRequest {
    grammars = List.copyOf(grammars);
  }
}
