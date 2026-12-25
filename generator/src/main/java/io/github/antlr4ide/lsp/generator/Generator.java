package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The generator as a library: the command line, and later the Gradle plug-in, are thin layers over
 * these operations.
 *
 * <ul>
 *   <li>{@link #generate} runs on every build and writes {@code <Name>PackBase}, which nobody
 *       edits.
 *   <li>{@link #scaffold} runs once and writes the files people edit: the config file, the pack
 *       class, the build file and the test class.
 *   <li>{@link #client} runs once and writes an editor client project for one or more packs.
 * </ul>
 */
public final class Generator {

  private final GrammarReader grammarReader = new GrammarReader();
  private final ConfigReader configReader = new ConfigReader();

  /**
   * The files {@link #generate} wrote, and what it has to say.
   *
   * @param baseClass {@code <Name>PackBase.java}
   * @param resolvedConfig the config with every guess filled in
   * @param guesses {@code <id>.guesses.json}: the guessed definitions and references
   * @param writtenConfig the config file, if this run wrote it because it was missing; else {@code
   *     null}
   * @param packFiles the pack class, service entry and test class written, as the request asked
   * @param pack what the generated pack does
   * @param warnings problems that do not stop the run, in the grammars or the config file
   * @param notes guesses that the config file's lists leave out, to copy
   */
  public record GenerateResult(
      Path baseClass,
      Path resolvedConfig,
      Path guesses,
      Path writtenConfig,
      List<Path> packFiles,
      ResolvedPack pack,
      List<String> warnings,
      List<String> notes) {

    public GenerateResult {
      packFiles = List.copyOf(packFiles);
      warnings = List.copyOf(warnings);
      notes = List.copyOf(notes);
    }
  }

  /** What {@link #scaffold} did: one line per file, then the suggested definitions. */
  public record ScaffoldResult(List<String> report, String suggestions) {

    public ScaffoldResult {
      report = List.copyOf(report);
    }
  }

  /**
   * Writes {@code <Name>PackBase.java} under the package folders of {@code outDir}, the resolved
   * config, guesses included, as {@code <Name>.antlr4ide.resolved.json} in {@code outDir}, and the
   * guessed definitions and references as {@code <id>.guesses.json}. With {@code writeConfig}, a
   * missing config file is written first; {@code packFiles} adds the pack class, its service entry
   * and its test class.
   *
   * @throws GeneratorException listing every problem in the grammars or the config file
   */
  public GenerateResult generate(GenerateRequest request) {
    GrammarModel model = grammarReader.read(request.grammars());
    Path configFile = request.config() != null ? request.config() : model.defaultConfigFile();
    Path writtenConfig = null;
    if (request.writeConfig() && !Files.exists(configFile)) {
      write(configFile, ConfigJson.first(model));
      writtenConfig = configFile;
    }
    String source = configFile.getFileName().toString();
    PackConfig config = configReader.read(configFile);
    ResolvedPack pack = Resolver.resolve(model, config, source);
    String packageName = packageName(model, request.packageName());
    Path baseClass =
        request
            .outDir()
            .resolve(JavaNames.packagePath(packageName))
            .resolve(PackBaseWriter.baseClassName(pack) + ".java");
    Path resolved = request.outDir().resolve(model.name() + ".antlr4ide.resolved.json");
    Path guessesDir = request.guessesDir() != null ? request.guessesDir() : request.outDir();
    Path guesses = guessesDir.resolve(pack.id() + ".guesses.json");
    write(baseClass, PackBaseWriter.write(model, pack, packageName, source));
    write(resolved, ConfigJson.resolved(model, pack));
    write(
        guesses, ConfigJson.entries(Suggestions.definitions(model), Suggestions.references(model)));
    List<Path> packFiles =
        PackFilesWriter.write(
            request.packFiles(), model, pack, packageName, request.outDir(), source);
    var warnings = new ArrayList<>(model.warnings());
    warnings.addAll(config.warnings());
    return new GenerateResult(
        baseClass,
        resolved,
        guesses,
        writtenConfig,
        packFiles,
        pack,
        warnings,
        Suggestions.notListed(model, pack, source));
  }

  /**
   * Writes a new pack project. Existing files are kept unless the request says {@code force}.
   *
   * @throws GeneratorException if the grammars have errors or no package is known
   */
  public ScaffoldResult scaffold(ScaffoldRequest request) {
    for (String editor : request.clients()) {
      checkEditor(editor);
    }
    GrammarModel model = grammarReader.read(request.grammars());
    String packageName = packageName(model, request.packageName());
    var report = new ArrayList<>(Scaffolder.scaffold(request, model, packageName));
    if (request.clients().contains("vscode")) {
      // The pack is the root project of the build the client folder lies in.
      String id = Guesses.id(model);
      var pack =
          new VscodeClient.Pack(
              id, model.name(), Guesses.filePatterns(model), model.editorHints(), ":");
      var client =
          new ClientRequest(
              "vscode",
              List.of(),
              request.projectDir().resolve("vscode"),
              null,
              null,
              request.force());
      report.addAll(VscodeClient.write(client.withDefaults(id), List.of(pack)));
      report.add("add include(\"vscode\") to settings.gradle.kts to build the client's copyServer");
    }
    return new ScaffoldResult(report, Suggestions.text(model, model.name() + ".antlr4ide.json"));
  }

  /**
   * Writes an editor client project for the packs whose config files the request names. Files that
   * exist are kept unless the request says {@code force}.
   *
   * @return one line per file written or skipped
   * @throws GeneratorException if a pack's grammars or config file have errors
   */
  public List<String> client(ClientRequest request) {
    checkEditor(request.editor());
    if (request.configs().isEmpty()) {
      throw new GeneratorException("no config files given");
    }
    var packs = new ArrayList<VscodeClient.Pack>();
    for (Path config : request.configs()) {
      GrammarModel model = grammarReader.read(grammarsNextTo(config));
      ResolvedPack pack = resolve(model, config);
      if (packs.stream().anyMatch(p -> p.id().equals(pack.id()))) {
        throw new GeneratorException(config + ": a second pack with the id " + pack.id());
      }
      packs.add(
          new VscodeClient.Pack(
              pack.id(),
              model.name(),
              pack.filePatterns(),
              model.editorHints(),
              gradleProject(config)));
    }
    return VscodeClient.write(request.withDefaults(packs.get(0).id()), packs);
  }

  private static void checkEditor(String editor) {
    if (!ClientRequest.EDITORS.contains(editor)) {
      throw new GeneratorException(
          "no client template for " + editor + "; there is one for " + ClientRequest.EDITORS);
    }
  }

  /** The {@code .g4} files in the config file's folder, as the build passes them. */
  private static List<Path> grammarsNextTo(Path config) {
    Path folder = config.toAbsolutePath().getParent();
    try (var files = Files.list(folder)) {
      List<Path> grammars =
          files.filter(f -> f.getFileName().toString().endsWith(".g4")).sorted().toList();
      if (grammars.isEmpty()) {
        throw new GeneratorException(config + ": no .g4 grammar next to it");
      }
      return grammars;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * {@code :calc} for {@code calc/src/main/antlr/Calc.antlr4ide.json}, and {@code :kefax-lsp} for a
   * pack's folder in a language project, {@code kefax-lsp/src/main/antlr/kbuild/...}.
   */
  static String gradleProject(Path config) {
    Path antlrDir = Path.of("src", "main", "antlr");
    Path folder = config.toAbsolutePath().getParent();
    Path antlr = folder.endsWith(antlrDir) ? folder : folder.getParent();
    if (antlr == null || !antlr.endsWith(antlrDir)) {
      return ":";
    }
    Path project = antlr.getParent().getParent().getParent();
    return project.getFileName() == null ? ":" : ":" + project.getFileName();
  }

  /**
   * The resolved config, guesses included, and suggested definitions and references: what {@code
   * generate --explain} prints.
   */
  public String explain(List<Path> grammars, Path config) {
    GrammarModel model = grammarReader.read(grammars);
    Path configFile = config != null ? config : model.defaultConfigFile();
    ResolvedPack pack = resolve(model, configFile);
    var text = new ArrayList<String>();
    text.add("Resolved config, guesses included:");
    text.add(ConfigJson.resolved(model, pack));
    text.add(Suggestions.text(model, configFile.getFileName().toString()));
    return String.join("\n", text);
  }

  private ResolvedPack resolve(GrammarModel model, Path configFile) {
    PackConfig config = configReader.read(configFile);
    return Resolver.resolve(model, config, configFile.getFileName().toString());
  }

  private static String packageName(GrammarModel model, String requested) {
    if (requested != null) {
      if (model.headerPackage() != null && !requested.equals(model.headerPackage())) {
        throw new GeneratorException(
            "--package "
                + requested
                + " differs from the package "
                + model.headerPackage()
                + " in the grammar's @header; leave out --package or change the @header");
      }
      return requested;
    }
    if (model.headerPackage() != null) {
      return model.headerPackage();
    }
    throw new GeneratorException(
        "no Java package: pass --package, or set one in the grammar's @header { package ...; }");
  }

  private static void write(Path file, String text) {
    try {
      Files.createDirectories(file.getParent());
      Files.writeString(file, text);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
