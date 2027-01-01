package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.List;

/**
 * What {@link Generator#generate} writes a pack from. The config file is {@code
 * <Name>.antlr4ide.json} next to the parser grammar; a missing one is written first, with the
 * guesses.
 *
 * @param grammars the {@code .g4} files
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
 */
public record GenerateRequest(
    List<Path> grammars,
    String packageName,
    Path outDir,
    Path examples,
    List<Path> ownSources,
    Path settings) {

  /** The source folder of the pack's classes in {@code outDir}. */
  public static final String MAIN_JAVA = "main/java";

  /** The resource folder of the service entry in {@code outDir}. */
  public static final String MAIN_RESOURCES = "main/resources";

  /** The source folder of the test class in {@code outDir}. */
  public static final String TEST_JAVA = "test/java";

  public GenerateRequest {
    grammars = List.copyOf(grammars);
    ownSources = List.copyOf(ownSources);
  }

  /** A request without examples, own sources and settings files. */
  public GenerateRequest(List<Path> grammars, String packageName, Path outDir) {
    this(grammars, packageName, outDir, null, List.of(), null);
  }
}
