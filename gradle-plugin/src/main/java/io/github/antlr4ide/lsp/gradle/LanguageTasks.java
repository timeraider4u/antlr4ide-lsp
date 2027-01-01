package io.github.antlr4ide.lsp.gradle;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.Directory;
import org.gradle.api.file.FileCollection;
import org.gradle.api.plugins.antlr.AntlrTask;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.JavaExec;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.testing.Test;
import org.gradle.jvm.tasks.Jar;

/**
 * The plug-in's tasks: for each language an ANTLR task and a generator run, then one file of
 * service entries for all of them.
 */
final class LanguageTasks {

  static final String SERVICES = "antlr4idePackServices";

  /** The generator's internal entry point, which the plug-in runs in a separate process. */
  static final String MAIN_CLASS = "io.github.antlr4ide.lsp.generator.Main";

  /** The folder of every pack's test examples, one sub-folder per pack (decision 23). */
  static final String EXAMPLES = "src/test/antlr4ide";

  /** The folder of the packs' own settings files, one sub-folder per pack id. */
  static final String SETTINGS = "src/main/antlr4ide";

  // The folders in build/antlr4ide/<pack>/ that the generator writes.
  static final String MAIN_JAVA = "main/java";
  static final String MAIN_RESOURCES = "main/resources";
  static final String TEST_JAVA = "test/java";

  private final Project project;
  private final SourceSet main;
  private final SourceSet test;
  private final ConfigurableFileCollection serviceDirs;
  private final BooleanSupplier vscode;

  /**
   * @param vscode whether the build file has a {@code vscode { }} block, known once it ran
   */
  LanguageTasks(Project project, BooleanSupplier vscode) {
    this.project = project;
    this.vscode = vscode;
    var sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
    this.main = sourceSets.getByName("main");
    this.test = sourceSets.getByName("test");
    this.serviceDirs = project.files();
  }

  private Provider<Directory> build(String path) {
    return project.getLayout().getBuildDirectory().dir(path);
  }

  /** The pack's package for ANTLR and the generator, or {@code null} if a grammar sets one. */
  private String packageName(Language language) {
    if (LanguageGrammars.of(project, language).headerPackage() != null) {
      return null;
    }
    return LanguageGrammars.defaultPackage(language.getName(), String.valueOf(project.getGroup()));
  }

  /** {@code generate<Pack>GrammarSource} and {@code antlr4ideGenerate<Pack>}. */
  void pack(Language language) {
    String name = language.getName();
    Provider<Directory> parsers = build("generated-src/antlr/" + name);
    TaskProvider<AntlrTask> antlr =
        project
            .getTasks()
            .register(
                "generate" + LanguageGrammars.taskName(name) + "GrammarSource",
                AntlrTask.class,
                task -> {
                  task.setDescription("Generates the lexer and parser of the " + name + " pack.");
                  task.setSource(
                      project.provider(() -> LanguageGrammars.of(project, language).files()));
                  task.setOutputDirectory(parsers.get().getAsFile());
                  // The antlr plug-in gives every ANTLR task the antlr configuration.
                });
    // ANTLR takes plain arguments: the group and the grammar are known once the build file ran.
    project.afterEvaluate(p -> {
      String packageName = packageName(language);
      if (packageName != null) {
        antlr.configure(task -> task.getArguments().addAll(List.of("-package", packageName)));
      }
    });
    main.getJava().srcDir(antlr);
    generate(language);
  }

  /**
   * {@code antlr4ideGenerate<Pack>}: the generator writes everything of the pack into {@code
   * build/antlr4ide/<pack>/}, the guessed settings files too, with a {@code vscode { }} block also
   * {@code vscode-language-configuration.json}.
   */
  private void generate(Language language) {
    String name = language.getName();
    Provider<Directory> out = build("antlr4ide/" + name);
    String examples = EXAMPLES + "/" + name;
    List<File> ownSources = List.of(project.file("src/main/java"), project.file("src/test/java"));
    TaskProvider<JavaExec> generate =
        project
            .getTasks()
            .register(
                generateTask(name),
                JavaExec.class,
                task -> {
                  task.setDescription(
                      "Writes the "
                          + name
                          + " pack's classes from its grammars, its entry in the build file and"
                          + " its settings files.");
                  task.setGroup("build");
                  task.setClasspath(project.getConfigurations().getByName(PackSetup.GENERATOR));
                  task.getMainClass().set(MAIN_CLASS);
                  task.getInputs()
                      .files(grammarFolder(project, language))
                      .withPathSensitivity(PathSensitivity.RELATIVE)
                      .withPropertyName("grammars");
                  entryInputs(task, language);
                  // A class of one's own replaces the generated one.
                  task.getInputs()
                      .files(ownSources)
                      .withPathSensitivity(PathSensitivity.RELATIVE)
                      .withPropertyName("ownSources");
                  // A pack's own highlighting.json and navigation.json replace the guesses.
                  task.getInputs()
                      .files(project.fileTree(SETTINGS))
                      .withPathSensitivity(PathSensitivity.RELATIVE)
                      .withPropertyName("settings");
                  // The generator warns about what looks wrong among the examples.
                  task.getInputs()
                      .files(project.fileTree(examples))
                      .withPathSensitivity(PathSensitivity.RELATIVE)
                      .withPropertyName("examples");
                  task.getInputs().property("vscode", project.provider(vscode::getAsBoolean));
                  task.getInputs()
                      .property(
                          "packageName",
                          project.provider(() -> String.valueOf(packageName(language))));
                  task.getOutputs().dir(out).withPropertyName("pack");
                  // Files of an earlier id or package would still be compiled.
                  task.doFirst(t -> project.delete(out));
                  task.getArgumentProviders()
                      .add(() -> arguments(language, out, examples, ownSources));
                });
    main.getJava().srcDir(project.files(out.map(d -> d.dir(MAIN_JAVA))).builtBy(generate));
    test.getJava().srcDir(project.files(out.map(d -> d.dir(TEST_JAVA))).builtBy(generate));
    serviceDirs.from(project.files(out.map(d -> d.dir(MAIN_RESOURCES))).builtBy(generate));
  }

  /** The folder of the language's grammar, whole, for the grammars the grammar imports. */
  static FileCollection grammarFolder(Project project, Language language) {
    return project.files(
        project.provider(() -> LanguageGrammars.of(project, language).parser().getParentFile()));
  }

  /** {@code antlr4ideGenerate<Pack>}. */
  static String generateTask(String name) {
    return "antlr4ideGenerate" + LanguageGrammars.taskName(name);
  }

  /** The entry's values, as inputs of a task that passes them to the generator. */
  static void entryInputs(Task task, Language language) {
    String prefix = language.getName() + ".";
    task.getInputs().property(prefix + "grammar", language.getGrammar()).optional(true);
    task.getInputs().property(prefix + "filePatterns", language.getFilePatterns());
    task.getInputs().property(prefix + "startRule", language.getStartRule()).optional(true);
    task.getInputs().property(prefix + "openCompletionAfter", language.getOpenCompletionAfter());
  }

  /** The language for the generator: {@code --language <id>}, its values, its grammars. */
  static List<String> languageArguments(Project project, Language language) {
    var args = new ArrayList<String>(List.of("--language", language.getName()));
    for (String pattern : language.getFilePatterns().get()) {
      args.addAll(List.of("--file-pattern", pattern));
    }
    if (language.getStartRule().isPresent()) {
      args.addAll(List.of("--start-rule", language.getStartRule().get()));
    }
    for (String character : language.getOpenCompletionAfter().get()) {
      args.addAll(List.of("--open-completion-after", character));
    }
    LanguageGrammars.of(project, language).files().forEach(grammar -> args.add(grammar.getPath()));
    return args;
  }

  private List<String> arguments(
      Language language, Provider<Directory> out, String examples, List<File> ownSources) {
    var args = new ArrayList<String>();
    args.addAll(List.of("generate", "--out", path(out), "--examples", examples));
    args.addAll(List.of("--settings", project.file(SETTINGS).getPath()));
    if (vscode.getAsBoolean()) {
      args.add("--vscode");
    }
    for (File dir : ownSources) {
      args.addAll(List.of("--own-sources", dir.getPath()));
    }
    String packageName = packageName(language);
    if (packageName != null) {
      args.addAll(List.of("--package", packageName));
    }
    args.addAll(languageArguments(project, language));
    return args;
  }

  private static String path(Provider<Directory> dir) {
    return dir.get().getAsFile().getPath();
  }

  /** {@code antlr4idePackServices}: one service file for every pack of the project. */
  void services() {
    var merge =
        project
            .getTasks()
            .register(
                SERVICES,
                MergeServicesTask.class,
                task -> {
                  task.setDescription("Lists every pack of the project in one service file.");
                  task.getClasspath().from(serviceDirs);
                  task.getOutputDirectory().set(build("generated-resources/antlr4ide-services"));
                });
    main.getResources().srcDir(merge);
  }

  /** The tests get the server jar's path as {@code antlr4ide.serverJar}. */
  void handServerJarToTests(TaskProvider<Jar> serverJar) {
    // The path is known before the jar is built; the input below makes the tests wait for it.
    Provider<File> jar = project.provider(() -> serverJar.get().getArchiveFile().get().getAsFile());
    FileCollection jarFile = project.files(jar).builtBy(serverJar);
    project
        .getTasks()
        .withType(Test.class)
        .configureEach(task -> {
          task.getInputs().files(jarFile).withPropertyName("serverJar");
          task.getJvmArgumentProviders()
              .add(() -> List.of("-D" + Antlr4ideLspPlugin.SERVER_JAR_PROPERTY + "=" + jar.get()));
        });
  }
}
