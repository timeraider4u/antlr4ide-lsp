package io.github.antlr4ide.lsp.gradle;

import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.JavaExec;
import org.gradle.api.tasks.options.Option;

/**
 * Writes the files of a pack that people edit, when they are missing: the config file, the pack
 * class, its service entry, the test class and the clients. {@code --force} overwrites them, for
 * this run only. The plug-in never runs this task by itself and has no extension setting for force,
 * so no build wipes edited files.
 */
public abstract class ScaffoldTask extends JavaExec {

  /** Whether files that exist are overwritten. */
  @Input
  @Option(option = "force", description = "Overwrites the files that exist.")
  public abstract Property<Boolean> getForce();
}
