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
    Map<String, String> values = values(model, id, packageName, packClass, configFile);
    write(javaDir.resolve(packClass + ".java"), Templates.fill("Pack.java.template", values));
    write(dir.resolve(SERVICE_FILE), packageName + "." + packClass + "\n");
    write(dir.resolve("build.gradle.kts"), Templates.fill("build.gradle.kts.template", values));
    Path testDir = dir.resolve("src/test/java").resolve(JavaNames.packagePath(packageName));
    write(
        testDir.resolve(packClass + "Test.java"), Templates.fill("PackTest.java.template", values));
    write(dir.resolve("src/test/suites/" + id + "/valid/.gitkeep"), "");
    return List.copyOf(report);
  }

  private Map<String, String> values(
      GrammarModel model, String id, String packageName, String packClass, String configFile) {
    Properties versions = Templates.versions();
    // A package the grammar does not set in its @header is passed to ANTLR and the generator.
    boolean passPackage = !packageName.equals(model.headerPackage());
    String quoted = JavaNames.quote(packageName);
    String bundle =
        request.bundle() ? Templates.fill("bundle.gradle.kts.template", Map.of("id", id)) : "";
    return Map.ofEntries(
        Map.entry("version", versions.getProperty("version")),
        Map.entry("antlrVersion", versions.getProperty("antlrVersion")),
        Map.entry("package", packageName),
        Map.entry("name", model.name()),
        Map.entry("id", id),
        Map.entry("packClass", packClass),
        Map.entry("basePackClass", packClass + "Base"),
        Map.entry("configFile", configFile),
        Map.entry("antlrPackageArguments", passPackage ? ", \"-package\", " + quoted : ""),
        Map.entry("generatorPackageArguments", passPackage ? ", \"--package\", " + quoted : ""),
        Map.entry("bundle", bundle));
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
