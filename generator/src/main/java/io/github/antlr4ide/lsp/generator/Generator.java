package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The generator as a library, which the Gradle plug-in runs through {@link Main}.
 *
 * <ul>
 *   <li>{@link #generate} runs on every build and writes the pack: the config file only if it is
 *       missing, everything else into one output folder.
 *   <li>{@link #client} writes an editor client project for one or more packs, only the files that
 *       are missing.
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
   * @param packFiles the pack class, service entry and test class written, and the examples' {@code
   *     valid/.gitkeep} if this run wrote it
   * @param pack what the generated pack does
   * @param warnings problems that do not stop the run, in the grammars or the config file
   * @param notes guesses that the config file's lists leave out, to copy, and where to find the
   *     guesses after a config file was written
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

  /**
   * Writes the pack into the request's output folder: {@code <Name>PackBase.java} and {@code
   * <Name>Pack.java} under {@code main/java}, the service entry under {@code main/resources},
   * {@code <Name>PackTest.java} under {@code test/java}, the resolved config as {@code
   * <Name>.antlr4ide.resolved.json} and the guessed definitions and references as {@code
   * <id>.guesses.json}. A missing config file is written first, and a missing folder of examples.
   *
   * @throws GeneratorException listing every problem in the grammars or the config file
   */
  public GenerateResult generate(GenerateRequest request) {
    GrammarModel model = grammarReader.read(request.grammars());
    Path configFile = model.defaultConfigFile();
    Path writtenConfig = null;
    if (!Files.exists(configFile)) {
      write(configFile, ConfigJson.first(model));
      writtenConfig = configFile;
    }
    String source = configFile.getFileName().toString();
    PackConfig config = configReader.read(configFile);
    ResolvedPack pack = Resolver.resolve(model, config, source);
    String packageName = packageName(model, request.packageName());
    Path out = request.outDir();
    Path baseClass =
        out.resolve(GenerateRequest.MAIN_JAVA)
            .resolve(JavaNames.packagePath(packageName))
            .resolve(PackBaseWriter.baseClassName(pack) + ".java");
    Path resolved = out.resolve(model.name() + ".antlr4ide.resolved.json");
    Path guesses = out.resolve(pack.id() + ".guesses.json");
    write(baseClass, PackBaseWriter.write(model, pack, packageName, source));
    write(resolved, ConfigJson.resolved(model, pack));
    write(
        guesses, ConfigJson.entries(Suggestions.definitions(model), Suggestions.references(model)));
    var packFiles =
        new ArrayList<>(PackFilesWriter.write(request, model, pack, packageName, source));
    var warnings = new ArrayList<>(model.warnings());
    warnings.addAll(config.warnings());
    if (request.examples() != null) {
      TestExamples.Result examples = TestExamples.check(request.examples());
      if (examples.written() != null) {
        packFiles.add(examples.written());
      }
      warnings.addAll(examples.warnings());
    }
    var notes = new ArrayList<>(Suggestions.notListed(model, pack, source));
    if (writtenConfig != null) {
      notes.add(
          writtenConfig
              + " holds the guesses; "
              + out
              + " holds the resolved config and the guessed definitions and references");
    }
    return new GenerateResult(
        baseClass, resolved, guesses, writtenConfig, packFiles, pack, warnings, notes);
  }

  /**
   * Writes an editor client project for the packs whose config files the request names. Files that
   * exist are kept: to have one written again, delete it.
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
