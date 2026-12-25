package io.github.antlr4ide.lsp.gradle;

import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;

/**
 * The {@code antlr4ide { }} block of a pack's build file.
 *
 * <pre>
 * antlr4ide {
 *     packageName = "com.example.calc"   // only when the grammars have no @header package
 *     server = true                      // also build a runnable server jar
 *     clients = listOf("vscode")         // editor clients that antlr4ideScaffold writes
 * }
 * </pre>
 */
public interface PackExtension {

  /**
   * The Java package of the pack, given to ANTLR and to the generator. Leave it unset when the
   * grammars set it in their {@code @header}.
   */
  Property<String> getPackageName();

  /**
   * Whether {@code assemble} also builds a server that runs on its own: {@code java -jar
   * build/libs/<project>-server.jar}. Off by default: the pack alone is enough for an editor client
   * that brings its own server.
   */
  Property<Boolean> getServer();

  /**
   * The editor clients that {@code antlr4ideScaffold} writes, each in a folder of its name, such as
   * {@code vscode}. Empty by default.
   */
  ListProperty<String> getClients();
}
