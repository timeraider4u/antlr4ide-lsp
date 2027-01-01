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
import org.gradle.api.file.FileCollection;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.JavaExec;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.Sync;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.jvm.tasks.Jar;

/**
 * The VS Code extension, with a {@code vscode { }} block: {@code antlr4ideVscodeGenerate} writes
 * {@code package.json}, the language configurations, the icon and the generic {@code extension.js}
 * into {@code build/antlr4ide/vscode/generated}; {@code antlr4ideVscodeExtension} puts them and the
 * server jar together as an unpacked extension in {@code build/antlr4ide/vscode/extension}; {@code
 * antlr4ideVscodePackage} packages that as {@code build/distributions/<project>-<version>.vsix}.
 */
final class VscodeTasks {

  static final String GENERATE = "antlr4ideVscodeGenerate";
  static final String EXTENSION = "antlr4ideVscodeExtension";
  static final String PACKAGE = "antlr4ideVscodePackage";

  /** The generic extension of antlr4ide-lsp-vscode-client, bundled into the plug-in jar. */
  static final String SCRIPT = "vscode/extension.js";

  private VscodeTasks() {}

  static void register(
      Project project,
      List<Language> languages,
      VscodeSettings vscode,
      TaskProvider<Jar> serverJar) {
    Provider<Directory> generated =
        project.getLayout().getBuildDirectory().dir("antlr4ide/vscode/generated");
    File settings = project.file(LanguageTasks.SETTINGS);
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
                  for (Language language : languages) {
                    task.getInputs()
                        .files(
                            project.provider(() -> LanguageGrammars.of(project, language).files()))
                        .withPathSensitivity(PathSensitivity.RELATIVE)
                        .withPropertyName(language.getName() + ".grammars");
                    LanguageTasks.entryInputs(task, language);
                  }
                  settingsInputs(task, vscode, project.fileTree(settings));
                  task.getInputs().property("name", project.getName());
                  task.getInputs().property("version", project.provider(() -> version(project)));
                  task.getOutputs().dir(generated).withPropertyName("generated");
                  task.doFirst(t -> project.delete(generated));
                  task.doLast(t -> writeScript(generated.get().getAsFile().toPath()));
                  task.getArgumentProviders()
                      .add(() -> arguments(project, languages, vscode, generated, settings));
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
    project.getTasks().named("assemble", (Task assemble) -> assemble.dependsOn(extension, vsix));
  }

  /** The block's settings and the packs' own language configurations, as inputs. */
  static void settingsInputs(Task task, VscodeSettings vscode, FileCollection settings) {
    // A pack's own vscode/language-configuration.json replaces the guess.
    task.getInputs()
        .files(settings)
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("settings");
    task.getInputs().property("publisher", vscode.getPublisher()).optional(true);
    task.getInputs().property("displayName", vscode.getDisplayName()).optional(true);
    task.getInputs()
        .files(vscode.getIcon())
        .withPathSensitivity(PathSensitivity.NONE)
        .withPropertyName("icon")
        .optional(true);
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
      Project project,
      List<Language> languages,
      VscodeSettings vscode,
      Provider<Directory> out,
      File settings) {
    var args = new ArrayList<String>();
    args.addAll(List.of("client", "vscode", "--out", out.get().getAsFile().getPath()));
    args.addAll(List.of("--settings", settings.getPath()));
    args.addAll(List.of("--name", project.getName(), "--version", version(project)));
    if (vscode.getPublisher().isPresent()) {
      args.addAll(List.of("--publisher", vscode.getPublisher().get()));
    }
    if (vscode.getDisplayName().isPresent()) {
      args.addAll(List.of("--display-name", vscode.getDisplayName().get()));
    }
    if (vscode.getIcon().isPresent()) {
      args.addAll(List.of("--icon", vscode.getIcon().get().getAsFile().getPath()));
    }
    languages.forEach(language -> args.addAll(LanguageTasks.languageArguments(project, language)));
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
