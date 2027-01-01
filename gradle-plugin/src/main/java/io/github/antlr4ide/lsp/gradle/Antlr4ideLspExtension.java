package io.github.antlr4ide.lsp.gradle;

import org.gradle.api.Action;
import org.gradle.api.NamedDomainObjectContainer;
import org.gradle.api.tasks.Nested;

/**
 * The plug-in's settings, {@code antlr4ide { ... }} in the build file.
 *
 * <pre>
 * antlr4ide {
 *     languages {
 *         register("calc") { grammar = "calc/Calc.g4"; filePatterns = listOf("*.calc") }
 *     }
 *     vscode { }
 * }
 * </pre>
 */
public abstract class Antlr4ideLspExtension {

  /** The extension's name in the build file. */
  public static final String NAME = "antlr4ide";

  private boolean vscode;

  /** The languages of the build, one pack each. */
  public abstract NamedDomainObjectContainer<Language> getLanguages();

  /** The VS Code extension's settings. */
  @Nested
  public abstract VscodeSettings getVscode();

  /**
   * A {@code vscode { }} block, even an empty one, makes the build create a VS Code extension, in
   * {@code build/} on every build.
   */
  public void vscode(Action<? super VscodeSettings> action) {
    vscode = true;
    action.execute(getVscode());
  }

  /** Whether the build file has a {@code vscode { }} block. */
  boolean hasVscode() {
    return vscode;
  }
}
