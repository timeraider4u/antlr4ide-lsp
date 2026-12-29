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
  static final String SERVICE_FILE = "META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack";

  /** The generator's internal entry point, which the plug-in runs in a separate process. */
  static final String MAIN_CLASS = "io.github.antlr4ide.lsp.generator.Main";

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

  private void generate(GrammarFolder pack) {
    Provider<Directory> out = build("generated-src/antlr4ide/" + pack.name());
    Provider<Directory> testOut = build("generated-src/antlr4ide-test/" + pack.name());
    Provider<Directory> services = build("generated-resources/antlr4ide/" + pack.name());
    Provider<Directory> guesses = build("antlr4ide/" + pack.name());
    List<File> ownSources = List.of(project.file("src/main/java"), project.file("src/test/java"));
    var ci = project.getProviders().environmentVariable("CI");
    TaskProvider<JavaExec> generate =
        project
            .getTasks()
            .register(
                "antlr4ideGenerate" + pack.taskName(),
                JavaExec.class,
                task -> {
                  task.setDescription(
                      "Writes the "
                          + pack.name()
                          + " pack's classes from its grammars and config"
                          + " file, and the config file first if it is missing.");
                  task.setGroup("build");
                  task.setClasspath(project.getConfigurations().getByName(PackSetup.GENERATOR));
                  task.getMainClass().set(LanguageTasks.MAIN_CLASS);
                  task.getInputs()
                      .dir(pack.folder())
                      .withPathSensitivity(PathSensitivity.RELATIVE)
                      .withPropertyName("grammars");
                  // A class of one's own replaces the generated one.
                  task.getInputs()
                      .files(ownSources)
                      .withPathSensitivity(PathSensitivity.RELATIVE)
                      .withPropertyName("ownSources");
                  task.getInputs()
                      .property(
                          "packageName", project.provider(() -> String.valueOf(packageName(pack))));
                  task.getOutputs().dir(out).withPropertyName("sources");
                  task.getOutputs().dir(testOut).withPropertyName("testSources");
                  task.getOutputs().dir(services).withPropertyName("services");
                  task.getOutputs().dir(guesses).withPropertyName("guesses");
                  task.doFirst(t -> project.delete(out, testOut, services));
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
                  task.getArgumentProviders()
                      .add(() -> arguments(pack, out, testOut, services, guesses, ownSources));
                });
    main.getJava().srcDir(project.files(out).builtBy(generate));
    test.getJava().srcDir(project.files(testOut).builtBy(generate));
    serviceDirs.from(project.files(services).builtBy(generate));
  }

  /** Whether a CI build wrote the pack's config file: one that should have been committed. */
  static boolean wroteConfig(GrammarFolder pack, boolean configMissing, boolean onCi) {
    return configMissing && onCi && !configs(pack).isEmpty();
  }

  private static List<File> configs(GrammarFolder pack) {
    File[] files = pack.folder().listFiles(f -> f.getName().endsWith(".antlr4ide.json"));
    return files == null ? List.of() : List.of(files);
  }

  private List<String> arguments(
      GrammarFolder pack,
      Provider<Directory> out,
      Provider<Directory> testOut,
      Provider<Directory> services,
      Provider<Directory> guesses,
      List<File> ownSources) {
    var args = new ArrayList<String>();
    args.addAll(List.of("generate", "--write-config", "--pack-class"));
    args.addAll(List.of("--out", path(out)));
    args.addAll(List.of("--test-out", path(testOut)));
    args.addAll(List.of("--suites", "src/test/suites/" + pack.name()));
    args.addAll(List.of("--service-file", services.get().file(SERVICE_FILE).getAsFile().getPath()));
    args.addAll(List.of("--guesses-dir", path(guesses)));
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
