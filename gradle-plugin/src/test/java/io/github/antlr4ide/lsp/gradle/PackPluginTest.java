package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.artifacts.Dependency;
import org.gradle.api.internal.project.ProjectInternal;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.plugins.antlr.AntlrTask;
import org.gradle.api.tasks.JavaExec;
import org.gradle.process.CommandLineArgumentProvider;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PackPluginTest {

  @TempDir Path dir;

  private Project project() throws IOException {
    Files.createDirectories(dir.resolve("src/main/antlr"));
    Files.writeString(dir.resolve("src/main/antlr/CalcParser.g4"), "parser grammar CalcParser;\n");
    Files.writeString(dir.resolve("src/main/antlr/CalcLexer.g4"), "lexer grammar CalcLexer;\n");
    Project project =
        ProjectBuilder.builder().withProjectDir(dir.toFile()).withName("calc").build();
    project.getPluginManager().apply("io.github.antlr4ide.pack");
    return project;
  }

  private static PackExtension extension(Project project) {
    return project.getExtensions().getByType(PackExtension.class);
  }

  /** Runs what Gradle runs after the build file: the plug-in's afterEvaluate. */
  private static void evaluate(Project project) {
    ((ProjectInternal) project).evaluate();
  }

  private static List<String> arguments(JavaExec task) {
    var args = new ArrayList<String>();
    for (CommandLineArgumentProvider provider : task.getArgumentProviders()) {
      provider.asArguments().forEach(args::add);
    }
    return args;
  }

  private static Set<String> dependencies(Project project, String configuration) {
    return project.getConfigurations().getByName(configuration).getDependencies().stream()
        .map(d ->
            d.getGroup() + ":" + d.getName() + (d.getVersion() == null ? "" : ":" + d.getVersion()))
        .collect(Collectors.toSet());
  }

  @Test
  void addsThePackDependenciesAtThePluginVersion() throws IOException {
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
        dependencies(project, PackPlugin.GENERATOR));
    assertEquals(
        Set.of("io.github.antlr4ide:antlr4ide-lsp-core:" + v),
        dependencies(project, PackPlugin.SERVER));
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
  void generateRunsTheGeneratorOnTheGrammars() throws IOException {
    Project project = project();
    evaluate(project);
    var generate = (JavaExec) project.getTasks().getByName(PackTasks.GENERATE);
    assertEquals(PackTasks.MAIN_CLASS, generate.getMainClass().get());
    String out =
        project
            .getLayout()
            .getBuildDirectory()
            .dir("generated-src/antlr4ide/main")
            .get()
            .getAsFile()
            .getPath();
    String guesses =
        project.getLayout().getBuildDirectory().dir("antlr4ide").get().getAsFile().getPath();
    assertEquals(
        List.of(
            "generate",
            "--out",
            out,
            "--guesses-dir",
            guesses,
            dir.resolve("src/main/antlr/CalcLexer.g4").toString(),
            dir.resolve("src/main/antlr/CalcParser.g4").toString()),
        arguments(generate));
    // The generated base class is compiled with the pack.
    assertTrue(
        project
            .getTasks()
            .getByName("compileJava")
            .getTaskDependencies()
            .getDependencies(null)
            .contains(generate));
    var antlr = (AntlrTask) project.getTasks().getByName("generateGrammarSource");
    assertEquals(List.of("-visitor", "-no-listener"), antlr.getArguments());
  }

  @Test
  void thePackageGoesToAntlrAndTheGenerator() throws IOException {
    Project project = project();
    extension(project).getPackageName().set("com.example.calc");
    evaluate(project);
    var antlr = (AntlrTask) project.getTasks().getByName("generateGrammarSource");
    assertEquals(
        List.of("-visitor", "-no-listener", "-package", "com.example.calc"), antlr.getArguments());
    var generate = (JavaExec) project.getTasks().getByName(PackTasks.GENERATE);
    assertEquals(List.of("--package", "com.example.calc"), arguments(generate).subList(5, 7));
  }

  @Test
  void aPackageGivenToAntlrGoesToTheGeneratorToo() throws IOException {
    Project project = project();
    var antlr = (AntlrTask) project.getTasks().getByName("generateGrammarSource");
    antlr.getArguments().addAll(List.of("-package", "com.example.other"));
    evaluate(project);
    var generate = (JavaExec) project.getTasks().getByName(PackTasks.GENERATE);
    assertEquals(List.of("--package", "com.example.other"), arguments(generate).subList(5, 7));
  }

  @Test
  void scaffoldWritesNoBuildFileAndPassesForceAndClients() throws IOException {
    Project project = project();
    extension(project).getClients().set(List.of("vscode"));
    evaluate(project);
    var scaffold = (ScaffoldTask) project.getTasks().getByName(PackTasks.SCAFFOLD);
    List<String> grammars =
        List.of(
            dir.resolve("src/main/antlr/CalcLexer.g4").toString(),
            dir.resolve("src/main/antlr/CalcParser.g4").toString());
    var expected = new ArrayList<>(List.of("scaffold", "--dir", dir.toString(), "--no-build-file"));
    expected.addAll(List.of("--client", "vscode"));
    expected.addAll(grammars);
    assertEquals(expected, arguments(scaffold));

    scaffold.getForce().set(true);
    expected.add(4, "--force");
    assertEquals(expected, arguments(scaffold));
  }

  @Test
  void theServerJarIsBuiltOnlyWhenAskedFor() throws IOException {
    Project project = project();
    evaluate(project);
    Task assemble = project.getTasks().getByName("assemble");
    Task serverJar = project.getTasks().getByName(PackTasks.SERVER_JAR);
    assertFalse(assemble.getTaskDependencies().getDependencies(assemble).contains(serverJar));

    extension(project).getServer().set(true);
    assertTrue(assemble.getTaskDependencies().getDependencies(assemble).contains(serverJar));
    var jar = (org.gradle.jvm.tasks.Jar) serverJar;
    assertEquals("calc-server.jar", jar.getArchiveFileName().get());
    assertEquals(PackTasks.SERVER_MAIN_CLASS, jar.getManifest().getAttributes().get("Main-Class"));
  }

  @Test
  void packageArgumentsFromAntlr() {
    assertEquals(
        List.of("--package", "p.q"),
        PackPlugin.packageArguments(List.of("-visitor", "-package", "p.q")));
    assertEquals(List.of(), PackPlugin.packageArguments(List.of("-visitor")));
    // A -package without its value is ANTLR's problem, not the generator's.
    assertEquals(List.of(), PackPlugin.packageArguments(List.of("-package")));
  }

  @Test
  void testsRunOnJUnitPlatform() throws IOException {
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
  void updateExpectedReachesTheTestsAndAlwaysRunsThem() throws IOException {
    System.setProperty(PackSetup.UPDATE_PROPERTY, "true");
    try {
      Project project = project();
      var test = (org.gradle.api.tasks.testing.Test) project.getTasks().getByName("test");
      assertEquals("true", test.getSystemProperties().get(PackSetup.UPDATE_PROPERTY));
      assertFalse(test.getOutputs().getUpToDateSpec().isSatisfiedBy(test));
    } finally {
      System.clearProperty(PackSetup.UPDATE_PROPERTY);
    }
  }

  @Test
  void withoutUpdateExpectedTheTestsGetNoProperty() throws IOException {
    Project project = project();
    var test = (org.gradle.api.tasks.testing.Test) project.getTasks().getByName("test");
    assertFalse(test.getSystemProperties().containsKey(PackSetup.UPDATE_PROPERTY));
  }
}
