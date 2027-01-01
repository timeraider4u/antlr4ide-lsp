package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.List;

/**
 * What {@link Generator#client} writes an editor client from.
 *
 * @param editor the editor, {@code vscode}
 * @param languages the languages' entries in the build file, with their grammars
 * @param out the folder the generated files go to, replaced on every build
 * @param overrides the folder of the project's own override files, such as {@code
 *     package.override.json}
 * @param name the extension's name, such as the project's name
 * @param version the extension's version, such as the project's version
 */
public record ClientRequest(
    String editor,
    List<Language> languages,
    Path out,
    Path overrides,
    String name,
    String version) {

  /** The editors there is a client for. */
  public static final List<String> EDITORS = List.of("vscode");

  public ClientRequest {
    languages = List.copyOf(languages);
  }
}
