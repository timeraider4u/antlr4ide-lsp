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
 *   <li>{@link #client} writes an editor client's generated files for one or more packs, and its
 *       override file only if it is missing.
 * </ul>
 */
public final class Generator {

  private final GrammarReader grammarReader = new GrammarReader();
  private final ConfigReader configReader = new ConfigReader();
  private final SettingsReader settingsReader = new SettingsReader();

  /**
   * The files {@link #generate} wrote, and what it has to say.
   *
   * @param baseClass {@code <Name>PackBase.java}
   * @param highlighting the generated {@code highlighting.json}: the guessed highlights
   * @param navigation the generated {@code navigation.json}: the guessed definitions and references
   * @param writtenConfig the config file, if this run wrote it because it was missing; else {@code
   *     null}
   * @param packFiles the pack class, service entry and test class written
   * @param pack what the generated pack does
   * @param warnings problems that do not stop the run, in the grammars
   * @param notes guesses that the pack's own navigation file leaves out, to copy, and where to find
   *     the guesses after a config file was written
   */
  public record GenerateResult(
      Path baseClass,
      Path highlighting,
      Path navigation,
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
   * {@code <Name>PackTest.java} under {@code test/java}, and the guesses as {@code
   * highlighting.json} and {@code navigation.json}. The pack's own settings files, where there are
   * any, replace the guesses. A missing config file is written first.
   *
   * @throws GeneratorException listing every problem in the grammars, the config file or the
   *     settings files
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
    PackSettings settings =
        request.settings() != null && Resolver.validId(config.id())
            ? settingsReader.read(request.settings().resolve(config.id()))
            : PackSettings.NONE;
    ResolvedPack pack = Resolver.resolve(model, config, source, settings);
    String packageName = packageName(model, request.packageName());
    Path out = request.outDir();
    Path baseClass =
        out.resolve(GenerateRequest.MAIN_JAVA)
            .resolve(JavaNames.packagePath(packageName))
            .resolve(PackBaseWriter.baseClassName(pack) + ".java");
    Path highlighting = out.resolve(PackSettings.HIGHLIGHTING);
    Path navigation = out.resolve(PackSettings.NAVIGATION);
    write(baseClass, PackBaseWriter.write(model, pack, packageName, source));
    write(highlighting, ConfigJson.highlighting(Guesses.highlights(model)));
    write(
        navigation,
        ConfigJson.navigation(Suggestions.definitions(model), Suggestions.references(model)));
    var packFiles =
        new ArrayList<>(PackFilesWriter.write(request, model, pack, packageName, source));
    var notes = new ArrayList<String>();
    if (settings.navigation() != null) {
      notes.addAll(Suggestions.notListed(model, pack, settings.navigation().source()));
    }
    if (writtenConfig != null) {
      notes.add(
          writtenConfig
              + " holds the guesses; "
              + out
              + " holds the guessed highlighting.json and navigation.json");
    }
    return new GenerateResult(
        baseClass,
        highlighting,
        navigation,
        writtenConfig,
        packFiles,
        pack,
        model.warnings(),
        notes);
  }

  /**
   * Writes an editor client's files for the packs whose config files the request names: the
   * generated ones into the output folder, merged with the project's override files, and a missing
   * {@code package.override.json}.
   *
   * @return one line per file written, and notes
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
          new VscodeClient.Pack(pack.id(), model.name(), pack.filePatterns(), model.editorHints()));
    }
    return VscodeClient.write(request, packs);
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

  private ResolvedPack resolve(GrammarModel model, Path configFile) {
    PackConfig config = configReader.read(configFile);
    // The client needs the id and the file patterns only, not the pack's settings files.
    return Resolver.resolve(model, config, configFile.getFileName().toString(), PackSettings.NONE);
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
