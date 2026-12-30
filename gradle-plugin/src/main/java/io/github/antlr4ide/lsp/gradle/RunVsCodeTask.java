package io.github.antlr4ide.lsp.gradle;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFile;
import org.gradle.api.provider.Property;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Sync;
import org.gradle.api.tasks.TaskAction;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.jvm.tasks.Jar;
import org.gradle.process.ExecOperations;

/**
 * {@code runVsCode}: opens the project in a VS Code Extension Development Host with the extension
 * of {@code build/antlr4ide/vscode-dev}. That folder, which {@code antlr4ideVscodeDev} writes on
 * every {@code assemble}, holds the generated extension and {@code antlr4ide-dev.json}, which names
 * the server jar in {@code build/libs}: the extension restarts the server when a build replaces the
 * jar, and offers a reload when package.json changes.
 */
public abstract class RunVsCodeTask extends DefaultTask {

  static final String TASK = "runVsCode";
  static final String DEV = "antlr4ideVscodeDev";

  /** The file that puts the generic extension in its development mode (vscode-client, dev.ts). */
  static final String DEV_FILE = "antlr4ide-dev.json";

  /** The unpacked development extension. */
  @Internal
  public abstract DirectoryProperty getExtensionDirectory();

  /** The folder the window opens. */
  @Internal
  public abstract DirectoryProperty getWorkspace();

  /** {@code VSCODE_EXECUTABLE}: VS Code's executable, as for VS Code's own test runner. */
  @Internal
  public abstract Property<String> getVscodeExecutable();

  /** The {@code PATH}, searched for {@code code} without {@code VSCODE_EXECUTABLE}. */
  @Internal
  public abstract Property<String> getSearchPath();

  @Inject
  @SuppressWarnings("JavaxInjectOnAbstractMethod")
  protected abstract ExecOperations getExec();

  @TaskAction
  void run() {
    String code =
        executable(
            getVscodeExecutable().getOrNull(),
            getSearchPath().getOrElse(""),
            File.pathSeparator,
            NodeDistribution.Platform.current().windows());
    Path extension = getExtensionDirectory().get().getAsFile().toPath();
    Path workspace = getWorkspace().get().getAsFile().toPath();
    getLogger().lifecycle("Opening {} in VS Code with the extension of {}", workspace, extension);
    getExec()
        .exec(spec -> {
          spec.setExecutable(code);
          spec.args(arguments(extension, workspace));
        });
  }

  static List<String> arguments(Path extension, Path workspace) {
    return List.of("--new-window", "--extensionDevelopmentPath=" + extension, workspace.toString());
  }

  /** {@code VSCODE_EXECUTABLE} if set, else {@code code} on the search path. */
  static String executable(String explicit, String searchPath, String separator, boolean windows) {
    if (explicit != null && !explicit.isBlank()) {
      return explicit;
    }
    String name = windows ? "code.cmd" : "code";
    for (String dir : searchPath.split(separator, -1)) {
      if (dir.isEmpty()) {
        continue;
      }
      Path candidate = Path.of(dir, name);
      if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
        return candidate.toString();
      }
    }
    throw new GradleException(
        "runVsCode needs VS Code: put its command "
            + name
            + " on the PATH, or set VSCODE_EXECUTABLE to its executable");
  }

  /**
   * Registers {@code antlr4ideVscodeDev}, which {@code assemble} runs, and {@code runVsCode}. The
   * development extension is the generated one without server/: its dev file names the server jar
   * relative to the extension, so the folder can move with the project.
   */
  static void register(Project project, TaskProvider<?> generated, TaskProvider<Jar> serverJar) {
    var dir = project.getLayout().getBuildDirectory().dir("antlr4ide/vscode-dev");
    Provider<RegularFile> jar = serverJar.flatMap(Jar::getArchiveFile);
    Provider<String> devFile =
        dir.zip(jar, (d, j) -> devFileText(d.getAsFile().toPath(), j.getAsFile().toPath()));
    TaskProvider<Sync> dev =
        project
            .getTasks()
            .register(
                DEV,
                Sync.class,
                task -> {
                  task.setDescription(
                      "Puts the VS Code extension of runVsCode together, on build/libs' server.");
                  task.setGroup("build");
                  task.from(generated);
                  task.into(dir);
                  task.getInputs().property("devFile", devFile);
                  task.doLast(t -> writeDevFile(task.getDestinationDir().toPath(), devFile.get()));
                });
    project.getTasks().named("assemble", (Task assemble) -> assemble.dependsOn(dev));
    project
        .getTasks()
        .register(
            TASK,
            RunVsCodeTask.class,
            task -> {
              task.setDescription(
                  "Opens the project in VS Code with the extension and the server of this build.");
              task.setGroup("application");
              task.dependsOn(dev, serverJar);
              task.getExtensionDirectory().set(dir);
              task.getWorkspace().set(project.getLayout().getProjectDirectory());
              task.getVscodeExecutable()
                  .set(project.getProviders().environmentVariable("VSCODE_EXECUTABLE"));
              task.getSearchPath().set(project.getProviders().environmentVariable("PATH"));
            });
  }

  /** The dev file: the server jar, relative to the extension and with forward slashes. */
  static String devFileText(Path extension, Path jar) {
    String path = extension.relativize(jar).toString().replace(File.separatorChar, '/');
    return "{\n  \"serverJar\": \"" + path.replace("\\", "\\\\").replace("\"", "\\\"") + "\"\n}\n";
  }

  static void writeDevFile(Path extension, String text) {
    try {
      Files.writeString(extension.resolve(DEV_FILE), text, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new GradleException("Cannot write " + extension.resolve(DEV_FILE), e);
    }
  }
}
