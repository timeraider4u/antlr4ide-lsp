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
 * </ul>
 */
public final class Generator {

  private final GrammarReader grammarReader = new GrammarReader();
  private final ConfigReader configReader = new ConfigReader();

  /** The files {@link #generate} wrote. */
  public record GenerateResult(
      Path baseClass, Path resolvedConfig, ResolvedPack pack, List<String> warnings) {

    public GenerateResult {
      warnings = List.copyOf(warnings);
    }
  }

  /** What {@link #scaffold} did: one line per file, then the suggested definitions. */
  public record ScaffoldResult(List<String> report, String suggestions) {

    public ScaffoldResult {
      report = List.copyOf(report);
    }
  }

  /**
   * Writes {@code <Name>PackBase.java} under the package folders of {@code outDir}, and the
   * resolved config, guesses included, as {@code <Name>.antlr4ide.resolved.json} in {@code outDir}.
   *
   * @throws GeneratorException listing every problem in the grammars or the config file
   */
  public GenerateResult generate(GenerateRequest request) {
    GrammarModel model = grammarReader.read(request.grammars());
    Path configFile = request.config() != null ? request.config() : model.defaultConfigFile();
    ResolvedPack pack = resolve(model, configFile);
    String packageName = packageName(model, request.packageName());
    String source = configFile.getFileName().toString();
    Path baseClass =
        request
            .outDir()
            .resolve(JavaNames.packagePath(packageName))
            .resolve(PackBaseWriter.baseClassName(pack) + ".java");
    Path resolved = request.outDir().resolve(model.name() + ".antlr4ide.resolved.json");
    write(baseClass, PackBaseWriter.write(model, pack, packageName, source));
    write(resolved, ConfigJson.resolved(model, pack));
    return new GenerateResult(baseClass, resolved, pack, model.warnings());
  }

  /**
   * Writes a new pack project. Existing files are kept unless the request says {@code force}.
   *
   * @throws GeneratorException if the grammars have errors or no package is known
   */
  public ScaffoldResult scaffold(ScaffoldRequest request) {
    GrammarModel model = grammarReader.read(request.grammars());
    String packageName = packageName(model, request.packageName());
    List<String> report = Scaffolder.scaffold(request, model, packageName);
    return new ScaffoldResult(report, Suggestions.text(model, model.name() + ".antlr4ide.json"));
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
