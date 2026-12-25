package io.github.antlr4ide.lsp.gradle;

import org.gradle.api.Project;
import org.gradle.api.file.DuplicatesStrategy;
import org.gradle.api.file.FileCollection;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.jvm.tasks.Jar;

/**
 * {@code antlr4ideServerJar}: a runnable language server, {@code build/libs/<project>-server.jar},
 * of the core, the project's packs and everything they need, with their service files merged. Both
 * plug-ins build it with this code.
 */
final class ServerJar {

  static final String TASK = "antlr4ideServerJar";
  static final String MERGE_TASK = "antlr4ideMergeServices";
  static final String MAIN_CLASS = "io.github.antlr4ide.lsp.core.ServerLauncher";

  private ServerJar() {}

  static TaskProvider<Jar> register(Project project, String description) {
    SourceSet main = project.getExtensions().getByType(SourceSetContainer.class).getByName("main");
    FileCollection classpath =
        main.getRuntimeClasspath().plus(project.getConfigurations().getByName(PackSetup.SERVER));
    var merge =
        project
            .getTasks()
            .register(
                MERGE_TASK,
                MergeServicesTask.class,
                task -> {
                  task.setDescription("Merges the service files of the server jar's parts.");
                  task.getClasspath().from(classpath);
                  task.getOutputDirectory()
                      .set(
                          project.getLayout().getBuildDirectory().dir("antlr4ide/server-services"));
                });
    FileCollection jars = classpath.minus(main.getOutput());
    return project
        .getTasks()
        .register(
            TASK,
            Jar.class,
            jar -> {
              jar.setDescription(description);
              jar.setGroup("build");
              jar.getArchiveFileName().set(project.getName() + "-server.jar");
              jar.getManifest().getAttributes().put("Main-Class", MAIN_CLASS);
              jar.from(merge);
              jar.from(main.getOutput(), spec -> spec.exclude("META-INF/services/**"));
              jar.from(
                  project.provider(() -> jars.getFiles().stream().map(project::zipTree).toList()),
                  spec -> spec.exclude("META-INF/services/**"));
              jar.exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "module-info.class");
              jar.setDuplicatesStrategy(DuplicatesStrategy.EXCLUDE);
            });
  }
}
