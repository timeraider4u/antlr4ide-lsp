package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.ToolProvider;
import org.antlr.v4.Tool;

/** Builds a pack as its build would: ANTLR's parser, the generated base class, the pack class. */
final class Compiled {

  private Compiled() {}

  /**
   * Generates the grammars' parser into {@code sources}, compiles every Java file there with the
   * build's strict settings, and returns a new instance of {@code packageName.packClass}.
   */
  static LanguagePack pack(List<Path> grammars, String packageName, Path sources, String packClass)
      throws IOException, ReflectiveOperationException {
    var antlrArgs = new ArrayList<>(List.of("-o", sources.toString(), "-package", packageName));
    grammars.forEach(g -> antlrArgs.add(g.toString()));
    var tool = new Tool(antlrArgs.toArray(String[]::new));
    tool.processGrammarsOnCommandLine();
    assertEquals(0, tool.getNumErrors());
    Path classes = Files.createDirectories(sources.resolveSibling("classes"));
    var javacArgs =
        new ArrayList<>(
            List.of(
                "-Xlint:all",
                "-Xlint:-processing",
                "-Werror",
                "-d",
                classes.toString(),
                "-cp",
                System.getProperty("java.class.path")));
    try (Stream<Path> files = Files.walk(sources)) {
      files.map(Path::toString).filter(f -> f.endsWith(".java")).forEach(javacArgs::add);
    }
    var messages = new ByteArrayOutputStream();
    int status =
        ToolProvider.getSystemJavaCompiler()
            .run(null, messages, messages, javacArgs.toArray(String[]::new));
    assertEquals(0, status, messages.toString(StandardCharsets.UTF_8));
    var loader =
        new URLClassLoader(new URL[] {classes.toUri().toURL()}, Compiled.class.getClassLoader());
    return (LanguagePack)
        loader.loadClass(packageName + "." + packClass).getDeclaredConstructor().newInstance();
  }
}
