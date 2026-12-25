package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.List;

/**
 * The files of a pack that a build can generate instead of people writing them: the pack class, its
 * service entry and its test class. Each is left out where the request says nothing, and the
 * classes also where a folder of {@code ownSources} already holds one.
 *
 * @param packClass whether {@code <Name>Pack.java} is written next to {@code <Name>PackBase.java}
 * @param serviceFile the file that gets the pack class's name, one line, or {@code null}
 * @param testOut the source folder for {@code <Name>PackTest.java}, or {@code null}
 * @param suitesRoot the folder of the pack's suites, as the test class names it, or {@code null}
 *     for the test kit's {@code src/test/suites}
 * @param ownSources source folders whose classes replace generated ones, such as {@code
 *     src/main/java}
 */
public record PackFiles(
    boolean packClass, Path serviceFile, Path testOut, String suitesRoot, List<Path> ownSources) {

  public PackFiles {
    ownSources = List.copyOf(ownSources);
  }

  /** Nothing besides the base class. */
  public static final PackFiles NONE = new PackFiles(false, null, null, null, List.of());
}
