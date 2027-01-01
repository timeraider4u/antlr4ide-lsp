package io.github.antlr4ide.lsp.gradle;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.gradle.api.Project;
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
 * The plug-in's tasks: for each pack an ANTLR task and a generator run, then one file of service
 * entries for all of them.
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

  LanguageTasks(Project project) {
    this.project = project;
    var sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
    this.main = sourceSets.getByName("main");
    this.test = sourceSets.getByName("test");
    this.serviceDirs = project.files();
  }

  private Provider<Directory> build(String path) {
    return project.getLayout().getBuildDirectory().dir(path);
  }

  /** The pack's package for ANTLR and the generator, or {@code null} if a grammar sets one. */
  private String packageName(GrammarFolder pack) {
    if (pack.headerPackage() != null) {
      return null;
    }
    return pack.defaultPackage(String.valueOf(project.getGroup()));
  }

  /** {@code generate<Pack>GrammarSource} and {@code antlr4ideGenerate<Pack>}. */
  void pack(GrammarFolder pack) {
    Provider<Directory> parsers = build("generated-src/antlr/" + pack.name());
    TaskProvider<AntlrTask> antlr =
        project
            .getTasks()
            .register(
                "generate" + pack.taskName() + "GrammarSource",
                AntlrTask.class,
                task -> {
                  task.setDescription(
                      "Generates the lexer and parser of the " + pack.name() + " pack.");
                  task.setSource(project.fileTree(pack.folder(), tree -> tree.include("*.g4")));
                  task.setOutputDirectory(parsers.get().getAsFile());
                  // The antlr plug-in gives every ANTLR task the antlr configuration.
                });
    // ANTLR takes plain arguments: the group is known once the build file ran.
    project.afterEvaluate(p -> {
      String packageName = packageName(pack);
      if (packageName != null) {
        antlr.configure(task -> task.getArguments().addAll(List.of("-package", packageName)));
      }
    });
    main.getJava().srcDir(antlr);
    generate(pack);
  }

  /**
   * {@code antlr4ideGenerate<Pack>}: the generator writes everything of the pack into {@code
   * build/antlr4ide/<pack>/}, the guessed settings files too, and a missing config file into the
   * project.
   */
  private void generate(GrammarFolder pack) {
    Provider<Directory> out = build("antlr4ide/" + pack.name());
    String examples = EXAMPLES + "/" + pack.name();
    List<File> ownSources = List.of(project.file("src/main/java"), project.file("src/test/java"));
    var ci = project.getProviders().environmentVariable("CI");
    TaskProvider<JavaExec> generate =
        project
            .getTasks()
            .register(
                generateTask(pack),
                JavaExec.class,
                task -> {
                  task.setDescription(
                      "Writes the "
                          + pack.name()
                          + " pack's classes from its grammars and config"
                          + " file, and the config file first if it is missing.");
                  task.setGroup("build");
                  task.setClasspath(project.getConfigurations().getByName(PackSetup.GENERATOR));
                  task.getMainClass().set(MAIN_CLASS);
                  task.getInputs()
                      .dir(pack.folder())
                      .withPathSensitivity(PathSensitivity.RELATIVE)
                      .withPropertyName("grammars");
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
                  task.getInputs()
                      .property(
                          "packageName", project.provider(() -> String.valueOf(packageName(pack))));
                  task.getOutputs().dir(out).withPropertyName("pack");
                  // Files of an earlier id or package would still be compiled.
                  task.doFirst(t -> project.delete(out));
                  boolean configMissing = configs(pack).isEmpty();
                  task.doLast(t -> {
                    if (wroteConfig(pack, configMissing, ci.isPresent())) {
                      t.getLogger()
                          .warn(
                              "{}: no config file was committed, so this build wrote one with the"
                                  + " guesses; commit it",
                              pack.folder());
                    }
                  });
                  task.getArgumentProviders().add(() -> arguments(pack, out, examples, ownSources));
                });
    main.getJava().srcDir(project.files(out.map(d -> d.dir(MAIN_JAVA))).builtBy(generate));
    test.getJava().srcDir(project.files(out.map(d -> d.dir(TEST_JAVA))).builtBy(generate));
    serviceDirs.from(project.files(out.map(d -> d.dir(MAIN_RESOURCES))).builtBy(generate));
  }

  /** {@code antlr4ideGenerate<Pack>}. */
  static String generateTask(GrammarFolder pack) {
    return "antlr4ideGenerate" + pack.taskName();
  }

  /** Whether a CI build wrote the pack's config file: one that should have been committed. */
  static boolean wroteConfig(GrammarFolder pack, boolean configMissing, boolean onCi) {
    return configMissing && onCi && !configs(pack).isEmpty();
  }

  /** The pack's config files, once its generator run wrote a missing one. */
  static List<File> configs(GrammarFolder pack) {
    File[] files = pack.folder().listFiles(f -> f.getName().endsWith(".antlr4ide.json"));
    return files == null ? List.of() : List.of(files);
  }

  private List<String> arguments(
      GrammarFolder pack, Provider<Directory> out, String examples, List<File> ownSources) {
    var args = new ArrayList<String>();
    args.addAll(List.of("generate", "--out", path(out), "--examples", examples));
    args.addAll(List.of("--settings", project.file(SETTINGS).getPath()));
    for (File dir : ownSources) {
      args.addAll(List.of("--own-sources", dir.getPath()));
    }
    String packageName = packageName(pack);
    if (packageName != null) {
      args.addAll(List.of("--package", packageName));
    }
    pack.grammars().forEach(grammar -> args.add(grammar.getPath()));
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
