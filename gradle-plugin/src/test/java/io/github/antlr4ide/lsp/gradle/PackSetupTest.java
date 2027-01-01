package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Set;
import java.util.stream.Collectors;
import org.gradle.api.Project;
import org.gradle.api.artifacts.Dependency;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What the plug-in sets up for a build of packs: dependencies, Java and tests. */
class PackSetupTest {

  @TempDir Path dir;

  /** A project without grammars: what the plug-in sets up for every pack. */
  private Project project() {
    Project project =
        ProjectBuilder.builder().withProjectDir(dir.toFile()).withName("lang").build();
    project.getPluginManager().apply("io.github.antlr4ide.lsp");
    return project;
  }

  private static Set<String> dependencies(Project project, String configuration) {
    return project.getConfigurations().getByName(configuration).getDependencies().stream()
        .map(d ->
            d.getGroup() + ":" + d.getName() + (d.getVersion() == null ? "" : ":" + d.getVersion()))
        .collect(Collectors.toSet());
  }

  @Test
  void addsThePackDependenciesAtThePluginVersion() {
    Project project = project();
    PluginVersions versions = PluginVersions.load();
    String v = versions.version();
    assertEquals(
        Set.of("io.github.antlr4ide:antlr4ide-lsp-pack-api:" + v), dependencies(project, "api"));
    assertEquals(
        Set.of("org.antlr:antlr4-runtime:" + versions.antlr()),
        dependencies(project, "implementation"));
    assertEquals(Set.of("org.antlr:antlr4:" + versions.antlr()), dependencies(project, "antlr"));
    assertEquals(
        Set.of("io.github.antlr4ide:antlr4ide-lsp-testkit:" + v),
        dependencies(project, "testImplementation"));
    assertEquals(
        Set.of("io.github.antlr4ide:antlr4ide-lsp-generator:" + v),
        dependencies(project, PackSetup.GENERATOR));
    assertEquals(
        Set.of("io.github.antlr4ide:antlr4ide-lsp-core:" + v),
        dependencies(project, PackSetup.SERVER));
    // The ANTLR tool stays off the pack's api.
    assertTrue(
        project.getConfigurations().getByName("api").getExtendsFrom().stream()
            .noneMatch(c -> c.getName().equals("antlr")));
    assertEquals(
        25,
        project
            .getExtensions()
            .getByType(JavaPluginExtension.class)
            .getToolchain()
            .getLanguageVersion()
            .get()
            .asInt());
  }

  @Test
  void testsRunOnJUnitPlatform() {
    Project project = project();
    var test = (org.gradle.api.tasks.testing.Test) project.getTasks().getByName("test");
    assertTrue(
        test.getTestFramework()
            instanceof
            org.gradle.api.internal.tasks.testing.junitplatform.JUnitPlatformTestFramework);
    Dependency launcher =
        project
            .getConfigurations()
            .getByName("testRuntimeOnly")
            .getDependencies()
            .iterator()
            .next();
    assertEquals("junit-platform-launcher", launcher.getName());
  }

  @Test
  void theTestsWriteTheirActualResultsIntoAnEmptiedFolder() throws Exception {
    Project project = project();
    var test = (org.gradle.api.tasks.testing.Test) project.getTasks().getByName("test");
    File actual = project.getLayout().getBuildDirectory().dir("antlr4ide/actual").get().getAsFile();
    var arguments = new ArrayList<String>();
    test.getJvmArgumentProviders().forEach(p -> p.asArguments().forEach(arguments::add));
    assertTrue(
        arguments.contains("-D" + PackSetup.ACTUAL_PROPERTY + "=" + actual.getAbsolutePath()),
        arguments.toString());
    assertTrue(test.getOutputs().getFiles().getFiles().contains(actual));

    // The first action, before the tests: the last run's results go, and a missing folder is fine.
    var emptyFolder = test.getActions().get(0);
    emptyFolder.execute(test);
    Path stale = actual.toPath().resolve("calc/a.calc.tree");
    Files.createDirectories(stale.getParent());
    Files.writeString(stale, "file\n");
    emptyFolder.execute(test);
    assertFalse(Files.exists(actual.toPath()));
  }
}
