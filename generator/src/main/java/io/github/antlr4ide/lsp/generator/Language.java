package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.List;

/**
 * One language's entry in the build file, as the Gradle plug-in passes it, before it is checked
 * against the grammar. {@link Resolver} reports what is wrong.
 *
 * @param id the language id, the entry's name, which also names its folders
 * @param grammars the {@code .g4} files: the parser or combined grammar, and its lexer grammar
 * @param filePatterns the file names or globs the language has
 * @param startRule the parser rule that matches a whole file, or {@code null} for the first one
 * @param openCompletionAfter the characters after which suggestions open by themselves
 */
public record Language(
    String id,
    List<Path> grammars,
    List<String> filePatterns,
    String startRule,
    List<String> openCompletionAfter) {

  public Language {
    grammars = List.copyOf(grammars);
    filePatterns = List.copyOf(filePatterns);
    openCompletionAfter = List.copyOf(openCompletionAfter);
  }

  /** An entry with only the grammars and file patterns. */
  public Language(String id, List<Path> grammars, List<String> filePatterns) {
    this(id, grammars, filePatterns, null, List.of());
  }

  /** Where problems with the entry are reported: {@code antlr4ide.languages.<id>}. */
  String source() {
    return "antlr4ide.languages." + id;
  }
}
