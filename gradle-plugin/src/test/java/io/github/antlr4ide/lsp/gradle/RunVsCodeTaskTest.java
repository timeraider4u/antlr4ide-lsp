package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.internal.project.ProjectInternal;
import org.gradle.api.tasks.Sync;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

class RunVsCodeTaskTest {

  @TempDir Path dir;

  private Project project() throws IOException {
    Files.createDirectories(dir.resolve("project/src/main/antlr/calc"));
    Files.writeString(dir.resolve("project/src/main/antlr/calc/Calc.g4"), "grammar Calc;\n");
    Project project =
        ProjectBuilder.builder()
            .withProjectDir(dir.resolve("project").toFile())
            .withName("lang")
            .build();
    project.getPluginManager().apply("io.github.antlr4ide.lsp");
    project
        .getExtensions()
        .getByType(Antlr4ideLspExtension.class)
        .getClients()
        .set(List.of("vscode"));
    ((ProjectInternal) project).evaluate();
    return project;
  }

  private static Set<String> dependsOn(Task task) {
    return task.getTaskDependencies().getDependencies(task).stream()
        .map(Task::getName)
        .collect(Collectors.toSet());
  }

  /** An executable file, such as a fake code command. */
  private Path executable(Path file, String text) throws IOException {
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
    if (!OS.WINDOWS.isCurrentOs()) {
      Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwxr-xr-x"));
    }
    return file;
  }

  @Test
  void theDevExtensionIsBuiltAndOpened() throws IOException {
    Project project = project();
    var dev = (Sync) project.getTasks().getByName(RunVsCodeTask.DEV);
    Path devDir = dir.resolve("project/build/antlr4ide/vscode-dev");
    assertEquals(devDir.toFile(), dev.getDestinationDir());
    assertTrue(dependsOn(dev).contains(VscodeTasks.GENERATE));
    assertTrue(dependsOn(project.getTasks().getByName("assemble")).contains(RunVsCodeTask.DEV));
    String devFile = "{\n  \"serverJar\": \"../../libs/lang-server.jar\"\n}\n";
    assertEquals(devFile, dev.getInputs().getProperties().get("devFile"));

    Files.createDirectories(devDir);
    dev.getActions().get(dev.getActions().size() - 1).execute(dev);
    assertEquals(devFile, Files.readString(devDir.resolve(RunVsCodeTask.DEV_FILE)));

    var run = (RunVsCodeTask) project.getTasks().getByName(RunVsCodeTask.TASK);
    assertEquals(Set.of(RunVsCodeTask.DEV, ServerJar.TASK), dependsOn(run));
    assertEquals(devDir.toFile(), run.getExtensionDirectory().get().getAsFile());
    assertEquals(dir.resolve("project").toFile(), run.getWorkspace().get().getAsFile());
    assertEquals(System.getenv("PATH"), run.getSearchPath().getOrNull());
  }

  @Test
  void theDevFileNamesTheJarRelativeToTheExtension() {
    assertEquals(
        "{\n  \"serverJar\": \"../../libs/x-server.jar\"\n}\n",
        RunVsCodeTask.devFileText(
            Path.of("/p/build/antlr4ide/vscode-dev"), Path.of("/p/build/libs/x-server.jar")));
    assertEquals(
        "{\n  \"serverJar\": \"../a\\\"b.jar\"\n}\n",
        RunVsCodeTask.devFileText(Path.of("/p/dev"), Path.of("/p/a\"b.jar")));
  }

  @Test
  void aDevFileThatCannotBeWrittenFails() {
    var e =
        assertThrows(
            GradleException.class, () -> RunVsCodeTask.writeDevFile(dir.resolve("missing"), "{}"));
    assertTrue(e.getMessage().startsWith("Cannot write "), e.getMessage());
  }

  @Test
  void theCommandLine() {
    Path extension = Path.of("/p/build/antlr4ide/vscode-dev");
    assertEquals(
        List.of(
            "--new-window", "--extensionDevelopmentPath=" + extension, Path.of("/p").toString()),
        RunVsCodeTask.arguments(extension, Path.of("/p")));
  }

  @Test
  void vscodeExecutableComesFirst() {
    assertEquals("/opt/code", RunVsCodeTask.executable("/opt/code", "", ":", false));
  }

  @Test
  @DisabledOnOs(OS.WINDOWS)
  void thenCodeOnThePath() throws IOException {
    Path notExecutable = dir.resolve("a/code");
    Files.createDirectories(notExecutable.getParent());
    Files.writeString(notExecutable, "");
    Path code = executable(dir.resolve("b/code"), "#!/bin/sh\n");
    // An empty entry, a missing folder and a code that is not executable are passed over.
    String path = String.join(":", "", dir + "/missing", dir + "/a", dir + "/b");
    assertEquals(code.toString(), RunVsCodeTask.executable(" ", path, ":", false));
    Path cmd = executable(dir.resolve("c/code.cmd"), "");
    assertEquals(cmd.toString(), RunVsCodeTask.executable(null, dir + "/c", ":", true));
  }

  @Test
  void withoutVsCodeItSaysWhatToDo() {
    var e =
        assertThrows(
            GradleException.class,
            () -> RunVsCodeTask.executable(null, dir.toString(), File.pathSeparator, false));
    assertEquals(
        "runVsCode needs VS Code: put its command code on the PATH, or set VSCODE_EXECUTABLE to"
            + " its executable",
        e.getMessage());
  }

  @Test
  @DisabledOnOs(OS.WINDOWS)
  void runStartsVsCode() throws IOException {
    Project project = project();
    var run = (RunVsCodeTask) project.getTasks().getByName(RunVsCodeTask.TASK);
    Path out = dir.resolve("args.txt");
    Path code =
        executable(dir.resolve("bin/code"), "#!/bin/sh\nprintf '%s\\n' \"$@\" > " + out + "\n");
    run.getVscodeExecutable().set(code.toString());
    run.getActions().get(0).execute(run);
    assertEquals(
        List.of(
            "--new-window",
            "--extensionDevelopmentPath=" + dir.resolve("project/build/antlr4ide/vscode-dev"),
            dir.resolve("project").toString()),
        Files.readAllLines(out));
  }
}
