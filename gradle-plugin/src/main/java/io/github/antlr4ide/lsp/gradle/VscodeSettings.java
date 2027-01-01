package io.github.antlr4ide.lsp.gradle;

import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;

/**
 * The VS Code extension's settings, {@code antlr4ide { vscode { ... } }} in the build file. All are
 * optional.
 *
 * <pre>
 * antlr4ide {
 *     vscode {
 *         publisher = "my-publisher"
 *         displayName = "Kbuild"
 *         icon = file("icon.png")
 *     }
 * }
 * </pre>
 */
public abstract class VscodeSettings {

  /** The Marketplace publisher; without one, a placeholder and a warning. */
  public abstract Property<String> getPublisher();

  /** The name VS Code shows; the project's name by default. */
  public abstract Property<String> getDisplayName();

  /** The extension's icon; none by default. */
  public abstract RegularFileProperty getIcon();
}
