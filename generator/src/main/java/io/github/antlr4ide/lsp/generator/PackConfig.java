package io.github.antlr4ide.lsp.generator;

import java.util.List;

/**
 * The config file as written, before it is checked against the grammar. Absent values are {@code
 * null} or empty; {@link Resolver} reports what is wrong. Highlighting and navigation are in the
 * pack's settings files, {@link PackSettings}.
 *
 * @param id the pack's id
 * @param filePatterns the file names or globs the pack handles
 * @param startRule the parser rule that matches a whole file
 * @param completionTriggerCharacters characters after which completion opens by itself
 */
public record PackConfig(
    String id,
    List<String> filePatterns,
    String startRule,
    List<String> completionTriggerCharacters) {

  public PackConfig {
    filePatterns = filePatterns == null ? null : List.copyOf(filePatterns);
    completionTriggerCharacters = List.copyOf(completionTriggerCharacters);
  }
}
