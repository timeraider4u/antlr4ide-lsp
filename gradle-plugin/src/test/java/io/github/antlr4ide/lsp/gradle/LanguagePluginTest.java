package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.internal.project.ProjectInternal;
import org.gradle.api.plugins.antlr.AntlrTask;
import org.gradle.api.tasks.JavaExec;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.testing.Test;
import org.gradle.process.CommandLineArgumentProvider;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.io.TempDir;

class LanguagePluginTest {

  @TempDir Path dir;

  private void write(String path, String text) throws IOException {
    Files.createDirectories(dir.resolve(path).getParent());
    Files.writeString(dir.resolve(path), text);
  }

  /** Two packs: kbuild sets its package in the grammar, calc does not. */
  private Project project() throws IOException {
    write("src/main/antlr/calc/Calc.g4", "grammar Calc;\n");
    write(
        "src/main/antlr/kbuild/KbuildParser.g4",
        "parser grammar KbuildParser;\n@header { package at.example.kbuild; }\n");
    write("src/main/antlr/kbuild/KbuildLexer.g4", "lexer grammar KbuildLexer;\n");
    Project project =
        ProjectBuilder.builder().withProjectDir(dir.toFile()).withName("lang").build();
    project.getPluginManager().apply("io.github.antlr4ide.language");
    project.setGroup("com.example");
    ((ProjectInternal) project).evaluate();
    return project;
  }

  private static List<String> arguments(JavaExec task) {
    var args = new ArrayList<String>();
    for (CommandLineArgumentProvider provider : task.getArgumentProviders()) {
      provider.asArguments().forEach(args::add);
    }
    return args;
  }

  private static Set<String> dependsOn(Task task) {
    return task.getTaskDependencies().getDependencies(task).stream()
        .map(Task::getName)
        .collect(Collectors.toSet());
  }

  private String build(String path) {
    return dir.resolve("build").resolve(path).toString();
  }

  @org.junit.jupiter.api.Test
  void oneAntlrTaskPerPackWithItsPackage() throws IOException {
    Project project = project();
    assertFalse(project.getTasks().getByName("generateGrammarSource").getEnabled());
    var calc = (AntlrTask) project.getTasks().getByName("generateCalcGrammarSource");
    assertEquals(
        List.of("-visitor", "-no-listener", "-package", "com.example.calc"), calc.getArguments());
    assertEquals(new File(build("generated-src/antlr/calc")), calc.getOutputDirectory());
    var kbuild = (AntlrTask) project.getTasks().getByName("generateKbuildGrammarSource");
    // The grammar's @header sets the package.
    assertEquals(List.of("-visitor", "-no-listener"), kbuild.getArguments());
    assertEquals(2, kbuild.getSource().getFiles().size());
  }

  @org.junit.jupiter.api.Test
  void theGeneratorWritesEveryPackFile() throws IOException {
    Project project = project();
    var generate = (JavaExec) project.getTasks().getByName("antlr4ideGenerateCalc");
    assertEquals(PackTasks.MAIN_CLASS, generate.getMainClass().get());
    assertEquals(
        List.of(
            "generate",
            "--write-config",
            "--pack-class",
            "--out",
            build("generated-src/antlr4ide/calc"),
            "--test-out",
            build("generated-src/antlr4ide-test/calc"),
            "--suites",
            "src/test/suites/calc",
            "--service-file",
            build(
                "generated-resources/antlr4ide/calc/META-INF/services/"
                    + "io.github.antlr4ide.lsp.pack.LanguagePack"),
            "--guesses-dir",
            build("antlr4ide/calc"),
            "--own-sources",
            dir.resolve("src/main/java").toString(),
            "--own-sources",
            dir.resolve("src/test/java").toString(),
            "--package",
            "com.example.calc",
            dir.resolve("src/main/antlr/calc/Calc.g4").toString()),
        arguments(generate));
    var kbuild = (JavaExec) project.getTasks().getByName("antlr4ideGenerateKbuild");
    assertFalse(arguments(kbuild).contains("--package"));
  }

  @org.junit.jupiter.api.Test
  void theGeneratedFilesAreCompiledAndPackaged() throws IOException {
    Project project = project();
    assertTrue(
        dependsOn(project.getTasks().getByName("compileJava"))
            .containsAll(
                Set.of(
                    "generateCalcGrammarSource",
                    "generateKbuildGrammarSource",
                    "antlr4ideGenerateCalc",
                    "antlr4ideGenerateKbuild")));
    assertTrue(
        dependsOn(project.getTasks().getByName("compileTestJava"))
            .contains("antlr4ideGenerateCalc"));
    assertTrue(
        dependsOn(project.getTasks().getByName("processResources"))
            .contains(LanguageTasks.SERVICES));
    var services = (MergeServicesTask) project.getTasks().getByName(LanguageTasks.SERVICES);
    assertEquals(2, services.getClasspath().getFiles().size());
    var sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
    assertTrue(
        sourceSets
            .getByName("test")
            .getJava()
            .getSrcDirs()
            .contains(new File(build("generated-src/antlr4ide-test/kbuild"))));
  }

  @org.junit.jupiter.api.Test
  void assembleBuildsTheServerJarAndTheTestsGetIt() throws IOException {
    Project project = project();
    assertTrue(dependsOn(project.getTasks().getByName("assemble")).contains(ServerJar.TASK));
    var test = (Test) project.getTasks().getByName("test");
    assertTrue(dependsOn(test).contains(ServerJar.TASK));
    List<String> jvmArgs = new ArrayList<>();
    test.getJvmArgumentProviders().forEach(p -> p.asArguments().forEach(jvmArgs::add));
    assertEquals(
        List.of("-D" + LanguagePlugin.SERVER_JAR_PROPERTY + "=" + build("libs/lang-server.jar")),
        jvmArgs);
  }

  @org.junit.jupiter.api.Test
  void noGrammarsNoPacks() {
    Project project =
        ProjectBuilder.builder().withProjectDir(dir.toFile()).withName("empty").build();
    project.getPluginManager().apply("io.github.antlr4ide.language");
    ((ProjectInternal) project).evaluate();
    // Only the antlr plug-in's own tasks, and no pack's.
    assertEquals(
        Set.of("generateGrammarSource", "generateTestGrammarSource"),
        project.getTasks().withType(AntlrTask.class).stream()
            .map(Task::getName)
            .collect(Collectors.toSet()));
    assertEquals(
        Set.of(),
        project.getTasks().withType(JavaExec.class).stream()
            .map(Task::getName)
            .collect(Collectors.toSet()));
  }
}
