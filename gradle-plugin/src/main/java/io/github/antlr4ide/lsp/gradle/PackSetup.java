package io.github.antlr4ide.lsp.gradle;

import java.util.List;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.artifacts.dsl.DependencyHandler;
import org.gradle.api.plugins.JavaLibraryPlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.plugins.antlr.AntlrPlugin;
import org.gradle.api.plugins.antlr.AntlrTask;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.testing.Test;
import org.gradle.jvm.toolchain.JavaLanguageVersion;

/**
 * What the plug-in sets up for a build of packs: {@code java-library} and {@code antlr}, Java 25,
 * the pack API, the testkit and the generator at the plug-in's version, and JUnit 5 tests that
 * rerun when an example changes.
 */
final class PackSetup {

  /** The configuration that holds the generator. */
  static final String GENERATOR = "antlr4ideGenerator";

  /** The configuration that holds the server core, for the server jar. */
  static final String SERVER = "antlr4ideServer";

  /** The system property that makes the testkit write its expected files. */
  static final String UPDATE_PROPERTY = "antlr4ide.updateExpected";

  /** Java 25, which the antlr4ide-lsp artifacts are built for. */
  static final int JAVA_VERSION = 25;

  /** ANTLR's options for every grammar: the parse tree visitor, and no listener. */
  static final List<String> ANTLR_ARGUMENTS = List.of("-visitor", "-no-listener");

  private PackSetup() {}

  static void apply(Project project) {
    project.getPluginManager().apply(JavaLibraryPlugin.class);
    project.getPluginManager().apply(AntlrPlugin.class);
    project
        .getExtensions()
        .getByType(JavaPluginExtension.class)
        .getToolchain()
        .getLanguageVersion()
        .convention(JavaLanguageVersion.of(JAVA_VERSION));
    addDependencies(project, PluginVersions.load());
    project
        .getTasks()
        .withType(AntlrTask.class)
        .configureEach(task -> task.getArguments().addAll(ANTLR_ARGUMENTS));
    configureTests(project);
  }

  private static void addDependencies(Project project, PluginVersions versions) {
    Configuration generator = project.getConfigurations().create(GENERATOR);
    generator.setDescription("The antlr4ide-lsp generator that antlr4ideGenerate runs.");
    generator.setCanBeConsumed(false);
    Configuration server = project.getConfigurations().create(SERVER);
    server.setDescription("The server core that the server jar bundles with the packs.");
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

  private static void configureTests(Project project) {
    var update = project.getProviders().systemProperty(UPDATE_PROPERTY);
    project
        .getTasks()
        .withType(Test.class)
        .configureEach(test -> {
          test.useJUnitPlatform();
          // The examples are read at run time: changing one must rerun the tests.
          test.getInputs()
              .files(project.fileTree(LanguageTasks.EXAMPLES))
              .withPathSensitivity(PathSensitivity.RELATIVE)
              .withPropertyName("antlr4ideExamples");
          // -Dantlr4ide.updateExpected=true writes the expected highlighting and outline.
          if (update.isPresent()) {
            test.systemProperty(UPDATE_PROPERTY, update.get());
            test.getOutputs().upToDateWhen(t -> false);
          }
        });
  }
}
