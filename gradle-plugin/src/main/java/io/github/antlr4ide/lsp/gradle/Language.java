package io.github.antlr4ide.lsp.gradle;

import org.gradle.api.Named;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.Property;

/**
 * One language of the build, an entry of {@code antlr4ide { languages { ... } }}. Its name is the
 * language id, which also names its folders: {@code src/main/antlr4ide/<id>/} for its settings
 * files and {@code src/test/antlr4ide/<id>/} for its test examples.
 *
 * <pre>
 * antlr4ide {
 *     languages {
 *         register("kbuild") {
 *             grammar = file("src/main/antlr/kbuild/KbuildParser.g4")
 *             filePatterns = listOf("Kbuild", "*.kbuild")
 *         }
 *     }
 * }
 * </pre>
 */
public abstract class Language implements Named {

  /** The language id. */
  @Override
  public abstract String getName();

  /**
   * The parser or combined grammar; required. A separate lexer grammar is the one its {@code
   * tokenVocab} option names, in the same folder.
   */
  public abstract RegularFileProperty getGrammar();

  /** The file names or globs of the language, such as {@code *.kbuild}; required. */
  public abstract ListProperty<String> getFilePatterns();

  /** The parser rule that matches a whole file; the grammar's first parser rule by default. */
  public abstract Property<String> getStartRule();

  /** The characters after which suggestions open by themselves, such as {@code =}; optional. */
  public abstract ListProperty<String> getOpenCompletionAfter();
}
