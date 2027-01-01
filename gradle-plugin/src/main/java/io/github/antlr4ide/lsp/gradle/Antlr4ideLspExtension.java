package io.github.antlr4ide.lsp.gradle;

import java.util.List;
import org.gradle.api.Action;
import org.gradle.api.NamedDomainObjectContainer;
import org.gradle.api.provider.ListProperty;

/**
 * The plug-in's settings, {@code antlr4ide { ... }} in the build file.
 *
 * <pre>
 * antlr4ide {
 *     languages {
 *         register("calc") {
 *             grammar = file("src/main/antlr/calc/Calc.g4")
 *             filePatterns = listOf("*.calc")
 *         }
 *     }
 *     clients = listOf("vscode")
 * }
 * </pre>
 */
public abstract class Antlr4ideLspExtension {

  /** The extension's name in the build file. */
  public static final String NAME = "antlr4ide";

  /** The editor clients there are. */
  public static final List<String> CLIENTS = List.of("vscode");

  /** The languages of the build, one pack each. */
  public abstract NamedDomainObjectContainer<Language> getLanguages();

  /** Configures the languages. */
  public void languages(Action<? super NamedDomainObjectContainer<Language>> action) {
    action.execute(getLanguages());
  }

  /**
   * The editor clients to build, such as {@code vscode}: each is generated into {@code build/} on
   * every build. None by default.
   */
  public abstract ListProperty<String> getClients();
}
