package io.github.antlr4ide.lsp.gradle;

import java.util.ArrayList;
import java.util.List;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.dsl.DependencyHandler;
import org.gradle.api.plugins.JavaLibraryPlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.plugins.antlr.AntlrPlugin;
import org.gradle.api.plugins.antlr.AntlrTask;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.testing.Test;
import org.gradle.jvm.toolchain.JavaLanguageVersion;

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
  public static final String GENERATOR = "antlr4ideGenerator";

  /** The configuration that holds the server core, for {@code antlr4ideServerJar}. */
  public static final String SERVER = "antlr4ideServer";

  /** The system property that makes the testkit write its expected files. */
  static final String UPDATE_PROPERTY = "antlr4ide.updateExpected";

  /** Java 25, which the antlr4ide-lsp artifacts are built for. */
  static final int JAVA_VERSION = 25;

  @Override
  public void apply(Project project) {
    project.getPluginManager().apply(JavaLibraryPlugin.class);
    project.getPluginManager().apply(AntlrPlugin.class);
    PluginVersions versions = PluginVersions.load();
    PackExtension extension = project.getExtensions().create(EXTENSION, PackExtension.class);
    extension.getServer().convention(false);
    extension.getClients().convention(List.of());
    project
        .getExtensions()
        .getByType(JavaPluginExtension.class)
        .getToolchain()
        .getLanguageVersion()
        .convention(JavaLanguageVersion.of(JAVA_VERSION));

    addDependencies(project, versions);
    configureAntlr(project, extension);
    var tasks = new PackTasks(project, extension);
    project
        .getExtensions()
        .getByType(SourceSetContainer.class)
        .named("main", main -> main.getJava().srcDir(tasks.generate()));
    tasks.scaffold();
    tasks.serverJar();
    configureTests(project);
  }

  private static void addDependencies(Project project, PluginVersions versions) {
    Configuration generator = project.getConfigurations().create(GENERATOR);
    generator.setDescription("The antlr4ide-lsp generator that antlr4ideGenerate runs.");
    generator.setCanBeConsumed(false);
    Configuration server = project.getConfigurations().create(SERVER);
    server.setDescription("The server core that antlr4ideServerJar bundles with the pack.");
    server.setCanBeConsumed(false);
    DependencyHandler dependencies = project.getDependencies();
    dependencies.add(AntlrPlugin.ANTLR_CONFIGURATION_NAME, "org.antlr:antlr4:" + versions.antlr());
    dependencies.add("implementation", "org.antlr:antlr4-runtime:" + versions.antlr());
    dependencies.add("api", versions.artifact("pack-api"));
    dependencies.add("testImplementation", versions.artifact("testkit"));
    dependencies.add("testRuntimeOnly", "org.junit.platform:junit-platform-launcher");
    dependencies.add(GENERATOR, versions.artifact("generator"));
    dependencies.add(SERVER, versions.artifact("core"));
    // The antlr plugin puts the whole ANTLR tool on the api classpath. A pack needs the runtime.
    Configuration api = project.getConfigurations().getByName("api");
    api.setExtendsFrom(
        api.getExtendsFrom().stream()
            .filter(c -> !c.getName().equals(AntlrPlugin.ANTLR_CONFIGURATION_NAME))
            .toList());
  }

  private static void configureAntlr(Project project, PackExtension extension) {
    project
        .getTasks()
        .withType(AntlrTask.class)
        .configureEach(task -> task.getArguments().addAll(List.of("-visitor", "-no-listener")));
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

  private static void configureTests(Project project) {
    var update = project.getProviders().systemProperty(UPDATE_PROPERTY);
    project
        .getTasks()
        .withType(Test.class)
        .configureEach(test -> {
          test.useJUnitPlatform();
          // The suites are read at run time: changing an example must rerun the tests.
          test.getInputs()
              .files(project.fileTree("src/test/suites"))
              .withPathSensitivity(org.gradle.api.tasks.PathSensitivity.RELATIVE)
              .withPropertyName("antlr4ideSuites");
          // -Dantlr4ide.updateExpected=true writes the expected highlighting and outline.
          if (update.isPresent()) {
            test.systemProperty(UPDATE_PROPERTY, update.get());
            test.getOutputs().upToDateWhen(t -> false);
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
