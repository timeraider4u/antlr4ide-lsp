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
 *   <li>{@link #generate} runs on every build and writes the pack into one output folder.
 *   <li>{@link #client} writes an editor client's generated files for one or more packs.
 * </ul>
 */
public final class Generator {

  private final GrammarReader grammarReader = new GrammarReader();
  private final SettingsReader settingsReader = new SettingsReader();

  /**
   * The files {@link #generate} wrote, and what it has to say.
   *
   * @param baseClass {@code <Name>PackBase.java}
   * @param highlighting the generated {@code highlighting.json}: the guessed highlights
   * @param navigation the generated {@code navigation.json}: the guessed definitions and references
   * @param vscode the generated {@code vscode/language-configuration.json}, or {@code null}
   * @param packFiles the pack class, service entry and test class written
   * @param pack what the generated pack does
   * @param warnings problems that do not stop the run, in the grammars
   * @param notes guesses that the pack's own navigation file leaves out, to copy
   */
  public record GenerateResult(
      Path baseClass,
      Path highlighting,
      Path navigation,
      Path vscode,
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
   * highlighting.json} and {@code navigation.json}, and if asked {@code
   * vscode/language-configuration.json}. The pack's own settings files, where there are any,
   * replace the guesses.
   *
   * @throws GeneratorException listing every problem in the grammars, the language's entry or the
   *     settings files
   */
  public GenerateResult generate(GenerateRequest request) {
    Language language = request.language();
    GrammarModel model = grammarReader.read(language.grammars());
    PackSettings settings =
        request.settings() != null && Resolver.validId(language.id())
            ? settingsReader.read(request.settings().resolve(language.id()))
            : PackSettings.NONE;
    ResolvedPack pack = Resolver.resolve(model, language, settings);
    String source = "the build file's entry " + language.id();
    String packageName = packageName(model, request.packageName());
    Path out = request.outDir();
    Path baseClass =
        out.resolve(GenerateRequest.MAIN_JAVA)
            .resolve(JavaNames.packagePath(packageName))
            .resolve(PackBaseWriter.baseClassName(pack) + ".java");
    Path highlighting = out.resolve(PackSettings.HIGHLIGHTING);
    Path navigation = out.resolve(PackSettings.NAVIGATION);
    write(baseClass, PackBaseWriter.write(model, pack, packageName, source));
    write(highlighting, SettingsJson.highlighting(Guesses.highlights(model)));
    write(
        navigation,
        SettingsJson.navigation(Suggestions.definitions(model), Suggestions.references(model)));
    Path vscode = null;
    if (request.vscode()) {
      vscode = out.resolve(VscodeClient.LANGUAGE_CONFIGURATION);
      write(vscode, VscodeClient.json(VscodeClient.languageConfiguration(model.editorHints())));
    }
    var packFiles =
        new ArrayList<>(PackFilesWriter.write(request, model, pack, packageName, source));
    var notes = new ArrayList<String>();
    if (settings.navigation() != null) {
      notes.addAll(Suggestions.notListed(model, pack, settings.navigation().source()));
    }
    return new GenerateResult(
        baseClass, highlighting, navigation, vscode, packFiles, pack, model.warnings(), notes);
  }

  /**
   * Writes an editor client's files for the languages the request names into the output folder,
   * with the packs' own language configurations where they have one.
   *
   * @return one line per file written, and notes
   * @throws GeneratorException if a language's grammars or entry have errors
   */
  public List<String> client(ClientRequest request) {
    checkEditor(request.editor());
    if (request.languages().isEmpty()) {
      throw new GeneratorException("no languages given");
    }
    var packs = new ArrayList<VscodeClient.Pack>();
    for (Language language : request.languages()) {
      GrammarModel model = grammarReader.read(language.grammars());
      // The client needs the id and the file patterns only, not the pack's settings files.
      ResolvedPack pack = Resolver.resolve(model, language, PackSettings.NONE);
      if (packs.stream().anyMatch(p -> p.id().equals(pack.id()))) {
        throw new GeneratorException(language.source() + ": a second language with this id");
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
