package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Writes the files of a new pack project that people edit: the config file, the pack class, the
 * service entry, the build file and the test class. A file that already exists is skipped unless
 * the request says {@code force}, so that edits are never lost by accident.
 */
final class Scaffolder {

  private static final String SERVICE_FILE =
      "src/main/resources/META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack";

  private final ScaffoldRequest request;
  private final List<String> report = new ArrayList<>();

  private Scaffolder(ScaffoldRequest request) {
    this.request = request;
  }

  /** Writes the project; returns one line per file written or skipped. */
  static List<String> scaffold(ScaffoldRequest request, GrammarModel model, String packageName) {
    return new Scaffolder(request).write(model, packageName);
  }

  private List<String> write(GrammarModel model, String packageName) {
    Path dir = request.projectDir();
    Path antlrDir = dir.resolve("src/main/antlr");
    for (Path grammar : request.grammars()) {
      copy(grammar, antlrDir.resolve(grammar.getFileName().toString()));
    }
    String id = Guesses.id(model);
    String packClass = JavaNames.className(id) + "Pack";
    String configFile = model.name() + ".antlr4ide.json";
    String startRule = Guesses.startRule(model).orElse("file");
    write(
        antlrDir.resolve(configFile),
        ConfigJson.minimal(id, Guesses.filePatterns(model), startRule));
    Path javaDir = dir.resolve("src/main/java").resolve(JavaNames.packagePath(packageName));
    for (Path lib : request.libs()) {
      copy(lib, javaDir.resolve(lib.getFileName().toString()));
    }
    String basePackClass = packClass + "Base";
    write(
        javaDir.resolve(packClass + ".java"),
        scaffold(
            "pack",
            Map.of(
                "packageName", packageName,
                "name", model.name(),
                "basePackClass", basePackClass,
                "configFile", configFile,
                "packClass", packClass)));
    write(dir.resolve(SERVICE_FILE), packageName + "." + packClass + "\n");
    Properties versions = Templates.versions();
    // A package the grammar does not set in its @header is passed to ANTLR and the generator.
    boolean passPackage = !packageName.equals(model.headerPackage());
    write(
        dir.resolve("build.gradle.kts"),
        scaffold(
            "buildGradle",
            Map.of(
                "version",
                versions.getProperty("version"),
                "antlrVersion",
                versions.getProperty("antlrVersion"),
                "passPackage",
                passPackage,
                "quotedPackage",
                JavaNames.quote(packageName),
                "basePackClass",
                basePackClass,
                "configFile",
                configFile,
                "bundle",
                request.bundle(),
                "id",
                id)));
    Path testDir = dir.resolve("src/test/java").resolve(JavaNames.packagePath(packageName));
    write(
        testDir.resolve(packClass + "Test.java"),
        scaffold("packTest", Map.of("packageName", packageName, "packClass", packClass)));
    write(dir.resolve("src/test/suites/" + id + "/valid/.gitkeep"), "");
    return List.copyOf(report);
  }

  private static String scaffold(String template, Map<String, ?> attributes) {
    return Templates.render("scaffold.stg", template, attributes);
  }

  private void copy(Path from, Path to) {
    try {
      if (Files.exists(to) && Files.isSameFile(from, to)) {
        return;
      }
      write(to, Files.readString(from));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private void write(Path file, String text) {
    try {
      if (Files.exists(file) && !request.force()) {
        report.add("skipped " + file + " (it exists; --force overwrites it)");
        return;
      }
      Files.createDirectories(file.getParent());
      Files.writeString(file, text);
      report.add("wrote " + file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
