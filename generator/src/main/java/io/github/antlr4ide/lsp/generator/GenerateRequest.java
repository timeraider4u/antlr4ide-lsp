package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.List;

/**
 * What {@link Generator#generate} writes a pack from.
 *
 * @param language the language's entry in the build file, with its grammars
 * @param packageName the Java package, or {@code null} for the one in the grammar's {@code @header}
 * @param outDir the one folder everything is written to: {@code main/java}, {@code main/resources}
 *     and {@code test/java} in it, and the generated {@code highlighting.json} and {@code
 *     navigation.json}
 * @param examples the pack's folder of test examples, as the test class names it; {@code null}
 *     leaves it to the testkit's default
 * @param ownSources source folders whose {@code <Name>Pack.java} or {@code <Name>PackTest.java}
 *     replaces the generated one, such as {@code src/main/java}
 * @param settings the folder whose sub-folder {@code <id>/} holds the pack's own settings files,
 *     such as {@code src/main/antlr4ide}; {@code null} uses the guesses
 * @param vscode whether to write the guessed {@code vscode-language-configuration.json} too
 */
public record GenerateRequest(
    Language language,
    String packageName,
    Path outDir,
    Path examples,
    List<Path> ownSources,
    Path settings,
    boolean vscode) {

  /** The source folder of the pack's classes in {@code outDir}. */
  public static final String MAIN_JAVA = "main/java";

  /** The resource folder of the service entry in {@code outDir}. */
  public static final String MAIN_RESOURCES = "main/resources";

  /** The source folder of the test class in {@code outDir}. */
  public static final String TEST_JAVA = "test/java";

  public GenerateRequest {
    ownSources = List.copyOf(ownSources);
  }

  /** A request without examples, own sources and settings files. */
  public GenerateRequest(Language language, String packageName, Path outDir) {
    this(language, packageName, outDir, null, List.of(), null, false);
  }
}
