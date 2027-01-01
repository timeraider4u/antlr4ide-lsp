package io.github.antlr4ide.lsp.gradle;

import java.util.List;
import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.jvm.tasks.Jar;

/**
 * {@code io.github.antlr4ide.lsp}: builds a whole language server from one project. Each entry of
 * {@code antlr4ide { languages { ... } }} is one pack. Every build generates everything into {@code
 * build/}: the parsers, the pack and test classes, the guessed settings files and the service
 * entries; it writes nothing into {@code src/}. {@code assemble} builds {@code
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
    var tasks = new LanguageTasks(project);
    settings.getLanguages().all(tasks::pack);
    tasks.services();
    var serverJar =
        ServerJar.register(
            project, "Builds the runnable language server: the core and every pack in one jar.");
    project.getTasks().named("assemble", (Task assemble) -> assemble.dependsOn(serverJar));
    tasks.handServerJarToTests(serverJar);
    project.afterEvaluate(p ->
        clients(p, settings.getClients().get(), List.copyOf(settings.getLanguages()), serverJar));
  }

  static void clients(
      Project project, List<String> clients, List<Language> languages, TaskProvider<Jar> jar) {
    var unknown = clients.stream().filter(c -> !Antlr4ideLspExtension.CLIENTS.contains(c)).toList();
    if (!unknown.isEmpty()) {
      throw new GradleException(
          "antlr4ide.clients: there is no client "
              + String.join(", ", unknown)
              + "; there is "
              + String.join(", ", Antlr4ideLspExtension.CLIENTS));
    }
    if (clients.contains("vscode")) {
      VscodeTasks.register(project, languages, jar);
    }
  }
}
