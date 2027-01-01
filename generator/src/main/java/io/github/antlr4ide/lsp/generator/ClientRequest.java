package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.List;

/**
 * What {@link Generator#client} writes an editor client from.
 *
 * @param editor the editor, {@code vscode}
 * @param languages the languages' entries in the build file, with their grammars
 * @param out the folder the generated files go to, replaced on every build
 * @param settings the folder whose sub-folder {@code <id>/} holds a pack's own settings files, such
 *     as {@code src/main/antlr4ide}; {@code null} uses the guesses
 * @param name the extension's name, such as the project's name
 * @param version the extension's version, such as the project's version
 * @param publisher the extension's publisher, or {@code null} for a placeholder
 * @param displayName the extension's display name, or {@code null} for its name
 * @param icon the extension's icon, or {@code null} for none
 */
public record ClientRequest(
    String editor,
    List<Language> languages,
    Path out,
    Path settings,
    String name,
    String version,
    String publisher,
    String displayName,
    Path icon) {

  /** The editors there is a client for. */
  public static final List<String> EDITORS = List.of("vscode");

  public ClientRequest {
    languages = List.copyOf(languages);
  }

  /** A request without own settings files, publisher, display name and icon. */
  public ClientRequest(
      String editor, List<Language> languages, Path out, String name, String version) {
    this(editor, languages, out, null, name, version, null, null, null);
  }
}
