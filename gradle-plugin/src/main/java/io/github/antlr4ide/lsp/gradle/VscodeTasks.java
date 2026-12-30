package io.github.antlr4ide.lsp.gradle;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.file.Directory;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.JavaExec;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.Sync;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.jvm.tasks.Jar;

/**
 * The VS Code client: {@code antlr4ideVscodeGenerate} writes {@code package.json}, the language
 * configurations and the generic {@code extension.js} into {@code
 * build/antlr4ide/vscode/generated}; {@code antlr4ideVscodeExtension} puts them and the server jar
 * together as an unpacked extension in {@code build/antlr4ide/vscode/extension}; {@code
 * antlr4ideVscodePackage} packages that as {@code build/distributions/<project>-<version>.vsix}.
 * {@code runVsCode} opens the extension in VS Code, on the server jar of the build (see {@link
 * RunVsCodeTask}).
 */
final class VscodeTasks {

  static final String GENERATE = "antlr4ideVscodeGenerate";
  static final String EXTENSION = "antlr4ideVscodeExtension";
  static final String PACKAGE = "antlr4ideVscodePackage";

  /** The project's own files for the client, such as {@code package.override.json}. */
  static final String OVERRIDES = "src/main/antlr4ide/vscode";

  /** The generic extension of antlr4ide-lsp-vscode-client, bundled into the plug-in jar. */
  static final String SCRIPT = "vscode/extension.js";

  private VscodeTasks() {}

  static void register(Project project, List<GrammarFolder> packs, TaskProvider<Jar> serverJar) {
    Provider<Directory> generated =
        project.getLayout().getBuildDirectory().dir("antlr4ide/vscode/generated");
    File overrides = project.file(OVERRIDES);
    TaskProvider<JavaExec> generate =
        project
            .getTasks()
            .register(
                GENERATE,
                JavaExec.class,
                task -> {
                  task.setDescription(
                      "Writes the VS Code extension's package.json and language configurations.");
                  task.setGroup("build");
                  task.setClasspath(project.getConfigurations().getByName(PackSetup.GENERATOR));
                  task.getMainClass().set(LanguageTasks.MAIN_CLASS);
                  // The packs' config files must exist: their generator runs write missing ones.
                  packs.forEach(pack -> task.dependsOn(LanguageTasks.generateTask(pack)));
                  for (GrammarFolder pack : packs) {
                    task.getInputs()
                        .dir(pack.folder())
                        .withPathSensitivity(PathSensitivity.RELATIVE)
                        .withPropertyName("pack " + pack.name());
                  }
                  task.getInputs()
                      .files(project.fileTree(overrides))
                      .withPathSensitivity(PathSensitivity.RELATIVE)
                      .withPropertyName("overrides");
                  task.getInputs().property("name", project.getName());
                  task.getInputs().property("version", project.provider(() -> version(project)));
                  task.getOutputs().dir(generated).withPropertyName("generated");
                  task.doFirst(t -> project.delete(generated));
                  task.doLast(t -> writeScript(generated.get().getAsFile().toPath()));
                  task.getArgumentProviders()
                      .add(() -> arguments(project, packs, generated, overrides));
                });
    TaskProvider<Sync> extension =
        project
            .getTasks()
            .register(
                EXTENSION,
                Sync.class,
                task -> {
                  task.setDescription(
                      "Puts the VS Code extension together, with the server jar in server/.");
                  task.setGroup("build");
                  task.from(generate);
                  task.from(serverJar, spec -> spec.into("server"));
                  task.into(
                      project.getLayout().getBuildDirectory().dir("antlr4ide/vscode/extension"));
                });
    TaskProvider<VsixTask> vsix = registerPackage(project, extension);
    RunVsCodeTask.register(project, generate, serverJar);
    project.getTasks().named("assemble", (Task assemble) -> assemble.dependsOn(extension, vsix));
  }

  /**
   * {@code antlr4ideVscodePackage}: the extension as {@code
   * build/distributions/<name>-<version>.vsix}.
   */
  static TaskProvider<VsixTask> registerPackage(Project project, TaskProvider<Sync> extension) {
    String name = "distributions/" + project.getName() + "-";
    return project
        .getTasks()
        .register(
            PACKAGE,
            VsixTask.class,
            task -> {
              task.setDescription("Packages the VS Code extension as a .vsix with vsce.");
              task.setGroup("build");
              task.getExtensionDirectory().fileProvider(extension.map(Sync::getDestinationDir));
              task.getVsixFile()
                  .set(
                      project
                          .getLayout()
                          .getBuildDirectory()
                          .file(project.provider(() -> name + version(project) + ".vsix")));
              task.getNodeVersion().set(PluginVersions.load().node());
              task.getVsceLock().set(project.provider(VsixTask::vsceLockHash));
              task.getNodeDistributionUrl().convention(NodeDistribution.DIST_URL);
              task.getToolsDirectory().set(toolsDirectory(project));
              task.getOffline().set(project.getGradle().getStartParameter().isOffline());
            });
  }

  /** Node and vsce, kept in the Gradle user home for every build of the machine. */
  static File toolsDirectory(Project project) {
    return new File(project.getGradle().getGradleUserHomeDir(), "caches/antlr4ide-lsp");
  }

  /** The project's version; Gradle's default, {@code unspecified}, is none. */
  static String version(Project project) {
    String version = String.valueOf(project.getVersion());
    return version.equals(Project.DEFAULT_VERSION) ? "0.0.0" : version;
  }

  static List<String> arguments(
      Project project, List<GrammarFolder> packs, Provider<Directory> out, File overrides) {
    var args = new ArrayList<String>();
    args.addAll(List.of("client", "vscode", "--out", out.get().getAsFile().getPath()));
    args.addAll(List.of("--overrides", overrides.getPath()));
    args.addAll(List.of("--name", project.getName(), "--version", version(project)));
    for (GrammarFolder pack : packs) {
      LanguageTasks.configs(pack).forEach(config -> args.add(config.getPath()));
    }
    return args;
  }

  /** Copies the generic extension.js out of the plug-in jar. */
  static void writeScript(Path dir) {
    copyResource(SCRIPT, dir.resolve("extension.js"));
  }

  static void copyResource(String resource, Path target) {
    try (InputStream in = VscodeTasks.class.getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalStateException(resource + " is missing from the plug-in jar");
      }
      Files.createDirectories(target.getParent());
      Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
