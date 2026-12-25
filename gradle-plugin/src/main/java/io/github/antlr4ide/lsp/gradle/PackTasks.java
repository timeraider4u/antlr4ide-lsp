package io.github.antlr4ide.lsp.gradle;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.file.Directory;
import org.gradle.api.file.DuplicatesStrategy;
import org.gradle.api.file.FileCollection;
import org.gradle.api.plugins.antlr.AntlrTask;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.JavaExec;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.jvm.tasks.Jar;

/**
 * The plug-in's tasks: each runs the generator from the {@code antlr4ideGenerator} configuration.
 */
final class PackTasks {

  static final String GENERATE = "antlr4ideGenerate";
  static final String SCAFFOLD = "antlr4ideScaffold";
  static final String SERVER_JAR = "antlr4ideServerJar";
  static final String MAIN_CLASS = "io.github.antlr4ide.lsp.generator.Main";
  static final String SERVER_MAIN_CLASS = "io.github.antlr4ide.lsp.core.ServerLauncher";

  private final Project project;
  private final PackExtension extension;
  private final Directory grammarDir;

  PackTasks(Project project, PackExtension extension) {
    this.project = project;
    this.extension = extension;
    this.grammarDir = project.getLayout().getProjectDirectory().dir("src/main/antlr");
  }

  private FileCollection grammars() {
    return project.fileTree(grammarDir, tree -> tree.include("*.g4"));
  }

  /** The package for the generator: the extension's, else one given to ANTLR with -package. */
  private Provider<List<String>> packageArguments() {
    Provider<List<String>> fromAntlr =
        project
            .getTasks()
            .named("generateGrammarSource", AntlrTask.class)
            .map(task -> PackPlugin.packageArguments(task.getArguments()));
    return extension.getPackageName().map(p -> List.of("--package", p)).orElse(fromAntlr);
  }

  /**
   * {@code antlr4ideGenerate}: writes {@code <Name>PackBase} on every build, and the guessed
   * definitions and references to {@code build/antlr4ide/<id>.guesses.json}.
   */
  TaskProvider<JavaExec> generate() {
    Provider<Directory> out =
        project.getLayout().getBuildDirectory().dir("generated-src/antlr4ide/main");
    Provider<Directory> guesses = project.getLayout().getBuildDirectory().dir("antlr4ide");
    FileCollection grammars = grammars();
    Provider<List<String>> packageArguments = packageArguments();
    return project
        .getTasks()
        .register(
            GENERATE,
            JavaExec.class,
            task -> {
              task.setDescription(
                  "Writes the pack's base class from its grammars and config file.");
              task.setGroup("build");
              task.setClasspath(project.getConfigurations().getByName(PackPlugin.GENERATOR));
              task.getMainClass().set(MAIN_CLASS);
              task.getInputs()
                  .dir(grammarDir)
                  .withPathSensitivity(PathSensitivity.RELATIVE)
                  .withPropertyName("grammars");
              task.getInputs().property("packageArguments", packageArguments);
              task.getOutputs().dir(out).withPropertyName("packBase");
              task.getOutputs().dir(guesses).withPropertyName("guesses");
              // Files of an earlier id or package would still be compiled.
              task.doFirst(t -> project.delete(out));
              task.getArgumentProviders()
                  .add(() -> {
                    var args = new ArrayList<String>();
                    args.add("generate");
                    args.add("--out");
                    args.add(out.get().getAsFile().getPath());
                    args.add("--guesses-dir");
                    args.add(guesses.get().getAsFile().getPath());
                    args.addAll(packageArguments.get());
                    args.addAll(sorted(grammars));
                    return args;
                  });
            });
  }

  /** {@code antlr4ideScaffold}: writes the files people edit, and the clients, when missing. */
  void scaffold() {
    FileCollection grammars = grammars();
    Provider<List<String>> packageArguments = packageArguments();
    File projectDir = project.getProjectDir();
    project
        .getTasks()
        .register(
            SCAFFOLD,
            ScaffoldTask.class,
            task -> {
              task.setDescription(
                  "Writes the config file, pack class, test class and clients when missing;"
                      + " --force overwrites them.");
              task.setGroup("build setup");
              task.setClasspath(project.getConfigurations().getByName(PackPlugin.GENERATOR));
              task.getMainClass().set(MAIN_CLASS);
              task.getForce().convention(false);
              task.doNotTrackState("It writes files that people edit.");
              var clients = extension.getClients();
              var force = task.getForce();
              task.getArgumentProviders()
                  .add(() -> {
                    var args = new ArrayList<String>();
                    args.addAll(List.of("scaffold", "--dir", projectDir.getPath()));
                    // The build file is the one applying this plug-in.
                    args.add("--no-build-file");
                    if (force.get()) {
                      args.add("--force");
                    }
                    args.addAll(packageArguments.get());
                    for (String client : clients.get()) {
                      args.addAll(List.of("--client", client));
                    }
                    args.addAll(sorted(grammars));
                    return args;
                  });
            });
  }

  /** {@code antlr4ideServerJar}: core and the pack in one runnable jar, built when asked for. */
  void serverJar() {
    var serverJar =
        project
            .getTasks()
            .register(
                SERVER_JAR,
                Jar.class,
                jar -> {
                  jar.setDescription(
                      "Builds a runnable language server of the core and this pack.");
                  jar.setGroup("build");
                  jar.getArchiveFileName().set(project.getName() + "-server.jar");
                  jar.getManifest().getAttributes().put("Main-Class", SERVER_MAIN_CLASS);
                  var main =
                      project.getExtensions().getByType(SourceSetContainer.class).getByName("main");
                  jar.from(main.getOutput());
                  FileCollection runtime =
                      main.getRuntimeClasspath()
                          .minus(main.getOutput())
                          .plus(project.getConfigurations().getByName(PackPlugin.SERVER));
                  jar.from(
                      project.provider(
                          () -> runtime.getFiles().stream().map(project::zipTree).toList()));
                  jar.exclude(
                      "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "module-info.class");
                  jar.setDuplicatesStrategy(DuplicatesStrategy.EXCLUDE);
                });
    Provider<List<Object>> whenWanted =
        extension.getServer().map(wanted -> wanted ? List.<Object>of(serverJar) : List.of());
    project.getTasks().named("assemble", (Task assemble) -> assemble.dependsOn(whenWanted));
  }

  private static List<String> sorted(FileCollection files) {
    return files.getFiles().stream().map(File::getPath).sorted().toList();
  }
}
