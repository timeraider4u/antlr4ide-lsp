package io.github.antlr4ide.lsp.generator;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Writes the files of a new pack project that people edit: the config file, the pack class, the
 * service entry, the build file and the test class. A file that already exists is skipped unless
 * the request says {@code force}, so that edits are never lost by accident.
 */
final class Scaffolder {

  private static final String SERVICE_FILE =
      "src/main/resources/META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack";

  private final ScaffoldRequest request;

  private final ProjectFiles files;

  private Scaffolder(ScaffoldRequest request) {
    this.request = request;
    this.files = new ProjectFiles(request.force());
  }

  /** Writes the project; returns one line per file written or skipped. */
  static List<String> scaffold(ScaffoldRequest request, GrammarModel model, String packageName) {
    return new Scaffolder(request).write(model, packageName);
  }

  private List<String> write(GrammarModel model, String packageName) {
    Path dir = request.projectDir();
    Path antlrDir = dir.resolve("src/main/antlr");
    for (Path grammar : request.grammars()) {
      files.copy(grammar, antlrDir.resolve(grammar.getFileName().toString()));
    }
    String id = Guesses.id(model);
    String packClass = JavaNames.className(id) + "Pack";
    String configFile = model.name() + ".antlr4ide.json";
    String startRule = Guesses.startRule(model).orElse("file");
    files.write(
        antlrDir.resolve(configFile),
        ConfigJson.minimal(id, Guesses.filePatterns(model), startRule));
    Path javaDir = dir.resolve("src/main/java").resolve(JavaNames.packagePath(packageName));
    for (Path lib : request.libs()) {
      files.copy(lib, javaDir.resolve(lib.getFileName().toString()));
    }
    String basePackClass = packClass + "Base";
    files.write(
        javaDir.resolve(packClass + ".java"),
        scaffold(
            "pack",
            Map.of(
                "packageName", packageName,
                "name", model.name(),
                "basePackClass", basePackClass,
                "configFile", configFile,
                "packClass", packClass)));
    files.write(dir.resolve(SERVICE_FILE), packageName + "." + packClass + "\n");
    if (request.buildFile()) {
      // A package the grammar does not set in its @header is passed to ANTLR and the generator.
      boolean passPackage = !packageName.equals(model.headerPackage());
      files.write(
          dir.resolve("build.gradle.kts"),
          scaffold(
              "buildGradle",
              Map.of(
                  "version",
                  Templates.versions().getProperty("version"),
                  "passPackage",
                  passPackage,
                  "quotedPackage",
                  JavaNames.quote(packageName),
                  "basePackClass",
                  basePackClass,
                  "configFile",
                  configFile,
                  "bundle",
                  request.bundle())));
    }
    Path testDir = dir.resolve("src/test/java").resolve(JavaNames.packagePath(packageName));
    files.write(
        testDir.resolve(packClass + "Test.java"),
        scaffold("packTest", Map.of("packageName", packageName, "packClass", packClass)));
    // An empty first suite, unless the pack has suites already.
    if (!Files.isDirectory(dir.resolve("src/test/suites"))) {
      files.write(dir.resolve("src/test/suites/" + id + "/valid/.gitkeep"), "");
    }
    return files.report();
  }

  private static String scaffold(String template, Map<String, ?> attributes) {
    return Templates.render("scaffold.stg", template, attributes);
  }
}
