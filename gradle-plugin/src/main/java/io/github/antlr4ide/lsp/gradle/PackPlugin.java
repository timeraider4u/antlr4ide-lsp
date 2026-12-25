package io.github.antlr4ide.lsp.gradle;

import java.util.ArrayList;
import java.util.List;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.plugins.antlr.AntlrTask;
import org.gradle.api.tasks.SourceSetContainer;

/**
 * {@code io.github.antlr4ide.pack}: builds a language pack from the {@code .g4} grammars and the
 * config file in {@code src/main/antlr}. It applies {@code java-library} and {@code antlr}, adds
 * the pack API, the testkit and the generator, writes the pack's base class on every build ({@code
 * antlr4ideGenerate}) and offers {@code antlr4ideScaffold} for the files people edit.
 */
public final class PackPlugin implements Plugin<Project> {

  /** The extension, {@code antlr4ide { }}. */
  public static final String EXTENSION = "antlr4ide";

  /** The configuration that holds the generator. */
  public static final String GENERATOR = PackSetup.GENERATOR;

  /** The configuration that holds the server core, for {@code antlr4ideServerJar}. */
  public static final String SERVER = PackSetup.SERVER;

  @Override
  public void apply(Project project) {
    PackSetup.apply(project);
    PackExtension extension = project.getExtensions().create(EXTENSION, PackExtension.class);
    extension.getServer().convention(false);
    extension.getClients().convention(List.of());
    configureAntlr(project, extension);
    var tasks = new PackTasks(project, extension);
    project
        .getExtensions()
        .getByType(SourceSetContainer.class)
        .named("main", main -> main.getJava().srcDir(tasks.generate()));
    tasks.scaffold();
    tasks.serverJar();
  }

  private static void configureAntlr(Project project, PackExtension extension) {
    // ANTLR takes plain arguments, not providers: the package is known once the build file ran.
    project.afterEvaluate(p -> {
      if (extension.getPackageName().isPresent()) {
        p.getTasks()
            .withType(AntlrTask.class)
            .configureEach(task ->
                task.getArguments().addAll(List.of("-package", extension.getPackageName().get())));
      }
    });
  }

  /** {@code --package <name>} for the generator, from the ANTLR arguments, or nothing. */
  static List<String> packageArguments(List<String> antlrArguments) {
    var result = new ArrayList<String>();
    int index = antlrArguments.indexOf("-package");
    if (index >= 0 && index + 1 < antlrArguments.size()) {
      result.add("--package");
      result.add(antlrArguments.get(index + 1));
    }
    return result;
  }
}
