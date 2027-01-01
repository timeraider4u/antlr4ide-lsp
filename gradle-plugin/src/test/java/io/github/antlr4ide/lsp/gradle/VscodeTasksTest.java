package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.internal.project.ProjectInternal;
import org.gradle.api.tasks.JavaExec;
import org.gradle.api.tasks.Sync;
import org.gradle.process.CommandLineArgumentProvider;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VscodeTasksTest {

  @TempDir Path dir;

  private void write(String path, String text) throws IOException {
    Files.createDirectories(dir.resolve(path).getParent());
    Files.writeString(dir.resolve(path), text);
  }

  /** Two languages, calc and greet. */
  private Project project(List<String> clients) throws IOException {
    write("src/main/antlr/calc/Calc.g4", "grammar Calc;\n");
    write("src/main/antlr/greet/Greet.g4", "grammar Greet;\n");
    Project project =
        ProjectBuilder.builder().withProjectDir(dir.toFile()).withName("lang").build();
    project.getPluginManager().apply("io.github.antlr4ide.lsp");
    var settings = project.getExtensions().getByType(Antlr4ideLspExtension.class);
    settings.getClients().set(clients);
    for (String name : List.of("calc", "greet")) {
      String grammar = "src/main/antlr/" + name + "/" + LanguageGrammars.taskName(name) + ".g4";
      settings
          .getLanguages()
          .register(
              name,
              language -> {
                language.getGrammar().set(project.file(grammar));
                language.getFilePatterns().add("*." + name);
              });
    }
    ((ProjectInternal) project).evaluate();
    return project;
  }

  private static Set<String> dependsOn(Task task) {
    return task.getTaskDependencies().getDependencies(task).stream()
        .map(Task::getName)
        .collect(Collectors.toSet());
  }

  private static List<String> arguments(JavaExec task) {
    var args = new ArrayList<String>();
    for (CommandLineArgumentProvider provider : task.getArgumentProviders()) {
      provider.asArguments().forEach(args::add);
    }
    return args;
  }

  @Test
  void noClientsNoTasks() throws IOException {
    Project project = project(List.of());
    assertTrue(project.getTasks().findByName(VscodeTasks.GENERATE) == null);
    assertTrue(project.getTasks().findByName(VscodeTasks.EXTENSION) == null);
  }

  @Test
  void theVscodeClientIsGeneratedAndPutTogether() throws IOException {
    Project project = project(List.of("vscode"));
    var generate = (JavaExec) project.getTasks().getByName(VscodeTasks.GENERATE);
    assertEquals(LanguageTasks.MAIN_CLASS, generate.getMainClass().get());
    // The client needs no pack's generator run.
    assertEquals(
        Set.of(),
        dependsOn(generate).stream()
            .filter(t -> t.startsWith("antlr4ideGenerate"))
            .collect(Collectors.toSet()));
    assertEquals("lang", generate.getInputs().getProperties().get("name"));
    assertEquals("0.0.0", generate.getInputs().getProperties().get("version"));
    assertEquals(
        List.of("*.greet"), generate.getInputs().getProperties().get("greet.filePatterns"));
    String generated = dir.resolve("build/antlr4ide/vscode/generated").toString();
    assertEquals(
        List.of(
            "client",
            "vscode",
            "--out",
            generated,
            "--overrides",
            dir.resolve(VscodeTasks.OVERRIDES).toString(),
            "--name",
            "lang",
            "--version",
            "0.0.0",
            "--language",
            "calc",
            "--file-pattern",
            "*.calc",
            dir.resolve("src/main/antlr/calc/Calc.g4").toString(),
            "--language",
            "greet",
            "--file-pattern",
            "*.greet",
            dir.resolve("src/main/antlr/greet/Greet.g4").toString()),
        arguments(generate));

    var extension = (Sync) project.getTasks().getByName(VscodeTasks.EXTENSION);
    assertEquals(
        new File(dir.resolve("build/antlr4ide/vscode/extension").toString()),
        extension.getDestinationDir());
    assertTrue(dependsOn(extension).containsAll(Set.of(VscodeTasks.GENERATE, ServerJar.TASK)));
    assertTrue(
        dependsOn(project.getTasks().getByName("assemble"))
            .containsAll(Set.of(VscodeTasks.EXTENSION, VscodeTasks.PACKAGE)));

    var vsix = (VsixTask) project.getTasks().getByName(VscodeTasks.PACKAGE);
    assertEquals(extension.getDestinationDir(), vsix.getExtensionDirectory().get().getAsFile());
    assertTrue(dependsOn(vsix).contains(VscodeTasks.EXTENSION));
    assertEquals(
        dir.resolve("build/distributions/lang-0.0.0.vsix").toFile(),
        vsix.getVsixFile().get().getAsFile());
    assertEquals(PluginVersions.load().node(), vsix.getNodeVersion().get());
    assertTrue(vsix.getNodeVersion().get().matches("\\d+\\.\\d+\\.\\d+"));
    assertEquals(VsixTask.vsceLockHash(), vsix.getVsceLock().get());
    assertEquals(NodeDistribution.DIST_URL, vsix.getNodeDistributionUrl().get());
    assertEquals(
        new File(project.getGradle().getGradleUserHomeDir(), "caches/antlr4ide-lsp"),
        vsix.getToolsDirectory().get().getAsFile());
    assertFalse(vsix.getOffline().get());
  }

  @Test
  void theGenerateTaskStartsEmptyAndAddsTheScript() throws IOException {
    Project project = project(List.of("vscode"));
    var generate = (JavaExec) project.getTasks().getByName(VscodeTasks.GENERATE);
    write("build/antlr4ide/vscode/generated/stale.json", "{}\n");
    generate.getActions().get(0).execute(generate);
    assertFalse(Files.exists(dir.resolve("build/antlr4ide/vscode/generated/stale.json")));
    generate.getActions().get(generate.getActions().size() - 1).execute(generate);
    String script = Files.readString(dir.resolve("build/antlr4ide/vscode/generated/extension.js"));
    assertTrue(script.contains("antlr4ide"), "the bundled extension.js");
  }

  @Test
  void theProjectVersionIsTheExtensionsVersion() throws IOException {
    Project project = project(List.of("vscode"));
    project.setVersion("1.4.0");
    assertEquals("1.4.0", VscodeTasks.version(project));
  }

  @Test
  void anUnknownClientFails() {
    var e =
        assertThrows(
            GradleException.class,
            () -> Antlr4ideLspPlugin.clients(null, List.of("vscode", "emacs"), List.of(), null));
    assertEquals("antlr4ide.clients: there is no client emacs; there is vscode", e.getMessage());
  }

  @Test
  void aMissingResourceOrABlockedFolderFails() throws IOException {
    var missing =
        assertThrows(
            IllegalStateException.class,
            () -> VscodeTasks.copyResource("vscode/missing.js", dir.resolve("x.js")));
    assertEquals("vscode/missing.js is missing from the plug-in jar", missing.getMessage());
    write("blocked", "");
    assertThrows(
        UncheckedIOException.class,
        () -> VscodeTasks.copyResource(VscodeTasks.SCRIPT, dir.resolve("blocked/extension.js")));
  }
}
