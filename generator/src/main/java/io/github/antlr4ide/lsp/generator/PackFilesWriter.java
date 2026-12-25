package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Writes the {@link PackFiles} a request asks for, next to the generated base class. */
final class PackFilesWriter {

  private PackFilesWriter() {}

  /**
   * Writes the pack class, service entry and test class that {@code files} asks for.
   *
   * @param outDir the source folder of the base class
   * @param source the config file's name, for the files' comments
   * @return the files written
   */
  static List<Path> write(
      PackFiles files,
      GrammarModel model,
      ResolvedPack pack,
      String packageName,
      Path outDir,
      String source) {
    String packClass = PackBaseWriter.packClassName(pack);
    String packagePath = JavaNames.packagePath(packageName);
    var written = new ArrayList<Path>();
    var attributes = new HashMap<String, Object>();
    attributes.put("source", source);
    attributes.put("packageName", packageName);
    attributes.put("name", model.name());
    attributes.put("basePackClass", PackBaseWriter.baseClassName(pack));
    attributes.put("packClass", packClass);
    attributes.put(
        "suitesRoot", files.suitesRoot() == null ? null : JavaNames.quote(files.suitesRoot()));
    String classFile = packagePath + "/" + packClass + ".java";
    if (files.packClass() && !ownSource(files, classFile)) {
      written.add(write(outDir.resolve(classFile), render("pack", attributes)));
    }
    if (files.serviceFile() != null) {
      written.add(write(files.serviceFile(), packageName + "." + packClass + "\n"));
    }
    String testFile = packagePath + "/" + packClass + "Test.java";
    if (files.testOut() != null && !ownSource(files, testFile)) {
      written.add(write(files.testOut().resolve(testFile), render("packTest", attributes)));
    }
    return written;
  }

  private static boolean ownSource(PackFiles files, String relative) {
    return files.ownSources().stream().anyMatch(dir -> Files.exists(dir.resolve(relative)));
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
