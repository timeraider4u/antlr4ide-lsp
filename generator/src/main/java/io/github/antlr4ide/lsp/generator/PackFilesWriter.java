package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes the pack's files besides its base class: the pack class, its service entry and its test
 * class. A class that a folder of the request's own sources already holds is not written.
 */
final class PackFilesWriter {

  /** The service file in {@link GenerateRequest#MAIN_RESOURCES}. */
  static final String SERVICE_FILE = "META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack";

  private PackFilesWriter() {}

  /**
   * Writes the pack class, service entry and test class into the request's output folder.
   *
   * @param source what the pack comes from, for the files' comments
   * @return the files written
   */
  static List<Path> write(
      GenerateRequest request,
      GrammarModel model,
      ResolvedPack pack,
      String packageName,
      String source) {
    String packClass = PackBaseWriter.packClassName(pack);
    String packagePath = JavaNames.packagePath(packageName);
    Path out = request.outDir();
    var written = new ArrayList<Path>();
    var attributes = new HashMap<String, Object>();
    attributes.put("source", source);
    attributes.put("packageName", packageName);
    attributes.put("name", model.name());
    attributes.put("basePackClass", PackBaseWriter.baseClassName(pack));
    attributes.put("packClass", packClass);
    Path examples = request.examples();
    attributes.put("suitesRoot", examples == null ? null : JavaNames.quote(slashes(examples)));
    String classFile = packagePath + "/" + packClass + ".java";
    if (!ownSource(request, classFile)) {
      written.add(
          write(
              out.resolve(GenerateRequest.MAIN_JAVA).resolve(classFile),
              render("pack", attributes)));
    }
    written.add(
        write(
            out.resolve(GenerateRequest.MAIN_RESOURCES).resolve(SERVICE_FILE),
            packageName + "." + packClass + "\n"));
    String testFile = packagePath + "/" + packClass + "Test.java";
    if (!ownSource(request, testFile)) {
      written.add(
          write(
              out.resolve(GenerateRequest.TEST_JAVA).resolve(testFile),
              render("packTest", attributes)));
    }
    return written;
  }

  /** {@code src/test/antlr4ide/calc} on every system, as the test class names it. */
  private static String slashes(Path path) {
    return path.toString().replace('\\', '/');
  }

  private static boolean ownSource(GenerateRequest request, String relative) {
    return request.ownSources().stream().anyMatch(dir -> Files.exists(dir.resolve(relative)));
  }

  private static String render(String template, Map<String, ?> attributes) {
    return Templates.render("pack-files.stg", template, attributes);
  }

  private static Path write(Path file, String text) {
    try {
      Files.createDirectories(file.toAbsolutePath().getParent());
      Files.writeString(file, text);
      return file;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
