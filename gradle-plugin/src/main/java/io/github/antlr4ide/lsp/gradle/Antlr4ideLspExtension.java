package io.github.antlr4ide.lsp.gradle;

import java.util.List;
import org.gradle.api.provider.ListProperty;

/**
 * The plug-in's settings, {@code antlr4ide { ... }} in the build file.
 *
 * <pre>
 * antlr4ide {
 *     clients = listOf("vscode")
 * }
 * </pre>
 */
public abstract class Antlr4ideLspExtension {

  /** The extension's name in the build file. */
  public static final String NAME = "antlr4ide";

  /** The editor clients there are. */
  public static final List<String> CLIENTS = List.of("vscode");

  /**
   * The editor clients to build, such as {@code vscode}: each is generated into {@code build/} on
   * every build. None by default.
   */
  public abstract ListProperty<String> getClients();
}
