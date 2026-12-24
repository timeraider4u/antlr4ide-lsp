package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The plug-in in a real build, as a pack applies it from its build file. */
class PackPluginFunctionalTest {

  @TempDir Path dir;

  @Test
  void aBuildFileAppliesThePluginAndSeesItsTasks() throws IOException {
    Files.writeString(dir.resolve("settings.gradle.kts"), "rootProject.name = \"calc\"\n");
    Files.writeString(
        dir.resolve("build.gradle.kts"),
        """
        plugins {
            id("io.github.antlr4ide.pack")
        }

        antlr4ide {
            packageName = "com.example.calc"
            server = true
            clients = listOf("vscode")
        }
        """);
    BuildResult result =
        GradleRunner.create()
            .withProjectDir(dir.toFile())
            .withPluginClasspath()
            .withArguments("help", "--task", "antlr4ideScaffold")
            .build();
    String output = result.getOutput();
    assertTrue(output.contains("--force"), output);
    assertTrue(output.contains("Overwrites the files that exist."), output);
    assertTrue(
        output.contains("Writes the config file, pack class, test class and clients"), output);
  }
}
