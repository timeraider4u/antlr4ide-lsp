package io.github.antlr4ide.lsp.gradle;

import java.io.File;
import java.util.List;
import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.jvm.tasks.Jar;

/**
 * {@code io.github.antlr4ide.lsp}: builds a whole language server from one project. Each sub-folder
 * of {@code src/main/antlr} with {@code .g4} grammars is one pack. The first build writes each
 * pack's missing config file; every build generates the rest into {@code build/}: the parsers, the
 * pack and test classes and the service entries. {@code assemble} builds {@code
 * build/libs/<project>-server.jar}, the core and every pack in one runnable jar, and the editor
 * clients that {@code antlr4ide { clients = listOf("vscode") }} names.
 */
public final class Antlr4ideLspPlugin implements Plugin<Project> {

  /** The system property that names the server jar in the project's tests. */
  public static final String SERVER_JAR_PROPERTY = "antlr4ide.serverJar";

  @Override
  public void apply(Project project) {
    var settings =
        project.getExtensions().create(Antlr4ideLspExtension.NAME, Antlr4ideLspExtension.class);
    PackSetup.apply(project);
    // Each pack has ANTLR tasks of its own, for its own package.
    project.getTasks().named("generateGrammarSource", task -> task.setEnabled(false));
    File antlrDir = project.file("src/main/antlr");
    List<File> loose = GrammarFolder.loose(antlrDir);
    if (!loose.isEmpty()) {
      project
          .getLogger()
          .warn(
              "{}: {} are not in a pack's folder and are left out; put each pack's grammars in a"
                  + " folder of src/main/antlr, such as src/main/antlr/{}/",
              project.getPath(),
              loose.stream().map(File::getName).sorted().toList(),
              "mylang");
    }
    var tasks = new LanguageTasks(project);
    List<GrammarFolder> packs = GrammarFolder.find(antlrDir);
    packs.forEach(tasks::pack);
    tasks.services();
    var serverJar =
        ServerJar.register(
            project, "Builds the runnable language server: the core and every pack in one jar.");
    project.getTasks().named("assemble", (Task assemble) -> assemble.dependsOn(serverJar));
    tasks.handServerJarToTests(serverJar);
    project.afterEvaluate(p -> clients(p, settings.getClients().get(), packs, serverJar));
  }

  static void clients(
      Project project, List<String> clients, List<GrammarFolder> packs, TaskProvider<Jar> jar) {
    var unknown = clients.stream().filter(c -> !Antlr4ideLspExtension.CLIENTS.contains(c)).toList();
    if (!unknown.isEmpty()) {
      throw new GradleException(
          "antlr4ide.clients: there is no client "
              + String.join(", ", unknown)
              + "; there is "
              + String.join(", ", Antlr4ideLspExtension.CLIENTS));
    }
    if (clients.contains("vscode")) {
      VscodeTasks.register(project, packs, jar);
    }
  }
}
