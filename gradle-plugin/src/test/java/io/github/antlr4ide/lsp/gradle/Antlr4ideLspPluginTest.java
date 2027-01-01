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
import org.gradle.jvm.tasks.Jar;
import org.gradle.process.CommandLineArgumentProvider;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.io.TempDir;

class Antlr4ideLspPluginTest {

  @TempDir Path dir;

  private void write(String path, String text) throws IOException {
    Files.createDirectories(dir.resolve(path).getParent());
    Files.writeString(dir.resolve(path), text);
  }

  /**
   * Two languages: kbuild sets its package in the grammar and has every setting, calc has neither.
   */
  private Project project() throws IOException {
    write("src/main/antlr/calc/Calc.g4", "grammar Calc;\n");
    write(
        "src/main/antlr/kbuild/KbuildParser.g4",
        """
        parser grammar KbuildParser;
        options { tokenVocab = KbuildLexer; }
        @header { package at.example.kbuild; }
        """);
    write("src/main/antlr/kbuild/KbuildLexer.g4", "lexer grammar KbuildLexer;\n");
    Project project =
        ProjectBuilder.builder().withProjectDir(dir.toFile()).withName("lang").build();
    project.getPluginManager().apply("io.github.antlr4ide.lsp");
    project.setGroup("com.example");
    var languages = project.getExtensions().getByType(Antlr4ideLspExtension.class).getLanguages();
    languages.register(
        "calc",
        calc -> {
          calc.getGrammar().set(project.file("src/main/antlr/calc/Calc.g4"));
          calc.getFilePatterns().add("*.calc");
        });
    languages.register(
        "kbuild",
        kbuild -> {
          kbuild.getGrammar().set(project.file("src/main/antlr/kbuild/KbuildParser.g4"));
          kbuild.getFilePatterns().addAll("Kbuild", "*.kbuild");
          kbuild.getStartRule().set("file");
          kbuild.getOpenCompletionAfter().addAll("=", ":");
        });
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
    assertEquals(LanguageTasks.MAIN_CLASS, generate.getMainClass().get());
    assertEquals(
        List.of(
            "generate",
            "--out",
            build("antlr4ide/calc"),
            "--examples",
            "src/test/antlr4ide/calc",
            "--settings",
            dir.resolve("src/main/antlr4ide").toString(),
            "--own-sources",
            dir.resolve("src/main/java").toString(),
            "--own-sources",
            dir.resolve("src/test/java").toString(),
            "--package",
            "com.example.calc",
            "--language",
            "calc",
            "--file-pattern",
            "*.calc",
            dir.resolve("src/main/antlr/calc/Calc.g4").toString()),
        arguments(generate));
    var kbuild = (JavaExec) project.getTasks().getByName("antlr4ideGenerateKbuild");
    List<String> kbuildArgs = arguments(kbuild);
    assertFalse(kbuildArgs.contains("--package"));
    String antlr = dir.resolve("src/main/antlr/kbuild").toString();
    assertEquals(
        List.of(
            "--language",
            "kbuild",
            "--file-pattern",
            "Kbuild",
            "--file-pattern",
            "*.kbuild",
            "--start-rule",
            "file",
            "--open-completion-after",
            "=",
            "--open-completion-after",
            ":",
            antlr + File.separator + "KbuildParser.g4",
            antlr + File.separator + "KbuildLexer.g4"),
        kbuildArgs.subList(kbuildArgs.indexOf("--language"), kbuildArgs.size()));
  }

  @org.junit.jupiter.api.Test
  void theEntryIsAnInputOfTheGenerator() throws IOException {
    Project project = project();
    var inputs =
        project.getTasks().getByName("antlr4ideGenerateKbuild").getInputs().getProperties();
    assertEquals(List.of("Kbuild", "*.kbuild"), inputs.get("kbuild.filePatterns"));
    assertEquals("file", inputs.get("kbuild.startRule"));
    assertEquals(List.of("=", ":"), inputs.get("kbuild.openCompletionAfter"));
    var calc = project.getTasks().getByName("antlr4ideGenerateCalc").getInputs().getProperties();
    assertEquals(null, calc.get("calc.startRule"));
    var languages = project.getExtensions().getByType(Antlr4ideLspExtension.class).getLanguages();
    // The whole folder of the grammar, for the grammars it imports.
    assertEquals(
        Set.of(dir.resolve("src/main/antlr/kbuild").toFile()),
        LanguageTasks.grammarFolder(project, languages.getByName("kbuild")).getFiles());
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
            .contains(new File(build("antlr4ide/kbuild/test/java"))));
    assertTrue(
        sourceSets
            .getByName("main")
            .getJava()
            .getSrcDirs()
            .contains(new File(build("antlr4ide/kbuild/main/java"))));
    assertEquals(
        Set.of(
            new File(build("antlr4ide/calc/main/resources")),
            new File(build("antlr4ide/kbuild/main/resources"))),
        services.getClasspath().getFiles());
  }

  @org.junit.jupiter.api.Test
  void assembleBuildsTheServerJarAndTheTestsGetIt() throws IOException {
    Project project = project();
    assertTrue(dependsOn(project.getTasks().getByName("assemble")).contains(ServerJar.TASK));
    var test = (Test) project.getTasks().getByName("test");
    assertTrue(dependsOn(test).contains(ServerJar.TASK));
    List<String> jvmArgs = new ArrayList<>();
    test.getJvmArgumentProviders().forEach(p -> p.asArguments().forEach(jvmArgs::add));
    assertTrue(
        jvmArgs.contains(
            "-D" + Antlr4ideLspPlugin.SERVER_JAR_PROPERTY + "=" + build("libs/lang-server.jar")),
        jvmArgs.toString());
  }

  @org.junit.jupiter.api.Test
  void noGrammarsNoPacks() {
    Project project =
        ProjectBuilder.builder().withProjectDir(dir.toFile()).withName("empty").build();
    project.getPluginManager().apply("io.github.antlr4ide.lsp");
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

  @org.junit.jupiter.api.Test
  void theLanguagesBlockAddsEntries() {
    Project project = ProjectBuilder.builder().withProjectDir(dir.toFile()).build();
    project.getPluginManager().apply("io.github.antlr4ide.lsp");
    var settings = project.getExtensions().getByType(Antlr4ideLspExtension.class);
    settings.languages(languages -> languages.register("lua"));
    assertEquals(Set.of("lua"), settings.getLanguages().getNames());
    assertTrue(project.getTasks().getNames().contains("antlr4ideGenerateLua"));
  }

  @org.junit.jupiter.api.Test
  void grammarsWithoutAnEntryAreLeftOut() throws IOException {
    write("src/main/antlr/Loose.g4", "grammar Loose;\n");
    write("src/main/antlr/other/Other.g4", "grammar Other;\n");
    Project project = project();
    assertEquals(
        Set.of("antlr4ideGenerateCalc", "antlr4ideGenerateKbuild"),
        project.getTasks().withType(JavaExec.class).stream()
            .map(Task::getName)
            .collect(Collectors.toSet()));
  }

  @org.junit.jupiter.api.Test
  void theServerJarRunsTheCoreWithMergedServiceFiles() throws IOException {
    Project project = project();
    var jar = (Jar) project.getTasks().getByName(ServerJar.TASK);
    assertEquals(ServerJar.MAIN_CLASS, jar.getManifest().getAttributes().get("Main-Class"));
    var merge = (MergeServicesTask) project.getTasks().getByName(ServerJar.MERGE_TASK);
    assertEquals(
        new File(build("antlr4ide/server-services")), merge.getOutputDirectory().get().getAsFile());
  }

  @org.junit.jupiter.api.Test
  void theGeneratorStartsFromEmptyFoldersAndSeesThePackage() throws IOException {
    Project project = project();
    var generate = (JavaExec) project.getTasks().getByName("antlr4ideGenerateCalc");
    assertEquals("com.example.calc", generate.getInputs().getProperties().get("packageName"));
    Path stale = dir.resolve("build/antlr4ide/calc/main/java/Stale.java");
    write("build/antlr4ide/calc/main/java/Stale.java", "class Stale {}\n");
    // The first action, before the generator runs.
    generate.getActions().get(0).execute(generate);
    assertFalse(Files.exists(stale));
    var kbuild = (JavaExec) project.getTasks().getByName("antlr4ideGenerateKbuild");
    assertEquals("null", kbuild.getInputs().getProperties().get("packageName"));
  }
}
