package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.List;

/**
 * What {@link Generator#client} writes an editor client project from.
 *
 * @param editor the editor, {@code vscode}
 * @param configs the packs' config files; the grammars lie next to each
 * @param dir the client's project folder
 * @param name the extension's name, or {@code null} for {@code <first id>-vscode}
 * @param prefix the prefix of its commands and settings, or {@code null} for the first pack's id
 * @param force whether files written before are overwritten
 */
public record ClientRequest(
    String editor, List<Path> configs, Path dir, String name, String prefix, boolean force) {

  /** The editors there is a client template for. */
  public static final List<String> EDITORS = List.of("vscode");

  public ClientRequest {
    configs = List.copyOf(configs);
  }

  /** The same request, with the name and prefix filled in from the first pack's id. */
  ClientRequest withDefaults(String firstId) {
    return new ClientRequest(
        editor,
        configs,
        dir,
        name != null ? name : firstId + "-vscode",
        prefix != null ? prefix : firstId,
        force);
  }
}
