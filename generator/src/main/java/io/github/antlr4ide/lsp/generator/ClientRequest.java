package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.List;

/**
 * What {@link Generator#client} writes an editor client from.
 *
 * @param editor the editor, {@code vscode}
 * @param configs the packs' config files; the grammars lie next to each
 * @param out the folder the generated files go to, replaced on every build
 * @param overrides the folder of the project's own override files, such as {@code
 *     package.override.json}; a missing {@code package.override.json} is written there
 * @param name the extension's name, such as the project's name
 * @param version the extension's version, such as the project's version
 */
public record ClientRequest(
    String editor, List<Path> configs, Path out, Path overrides, String name, String version) {

  /** The editors there is a client for. */
  public static final List<String> EDITORS = List.of("vscode");

  public ClientRequest {
    configs = List.copyOf(configs);
  }
}
