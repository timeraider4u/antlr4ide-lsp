package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import org.gradle.api.Project;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MergeServicesTaskTest {

  private static final String SERVICE =
      "META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack";

  @TempDir Path dir;

  @Test
  void mergesFoldersAndJarsWithoutCommentsOrRepeats() throws IOException {
    Path folder = dir.resolve("classes");
    Files.createDirectories(folder.resolve("META-INF/services"));
    Files.writeString(folder.resolve(SERVICE), "# the packs\na.APack\nb.BPack # second\n\n");
    Path jar = dir.resolve("other.jar");
    try (var out = new JarOutputStream(Files.newOutputStream(jar))) {
      out.putNextEntry(new ZipEntry("META-INF/services/"));
      out.putNextEntry(new ZipEntry(SERVICE));
      out.write("b.BPack\nc.CPack\n".getBytes(StandardCharsets.UTF_8));
      out.putNextEntry(new ZipEntry("META-INF/services/x.Other"));
      out.write("x.Impl\n".getBytes(StandardCharsets.UTF_8));
      out.putNextEntry(new ZipEntry("a/APack.class"));
    }
    Path out = dir.resolve("out");
    Files.createDirectories(out.resolve("META-INF/services"));
    Files.writeString(out.resolve("META-INF/services/stale.Service"), "old\n");

    Project project = ProjectBuilder.builder().withProjectDir(dir.toFile()).build();
    var task = project.getTasks().register("merge", MergeServicesTask.class).get();
    task.getClasspath().from(folder, jar, dir.resolve("missing.jar"), dir.resolve("empty"));
    Files.createDirectories(dir.resolve("empty"));
    task.getOutputDirectory().set(out.toFile());
    task.merge();

    assertEquals("a.APack\nb.BPack\nc.CPack\n", Files.readString(out.resolve(SERVICE)));
    assertEquals("x.Impl\n", Files.readString(out.resolve("META-INF/services/x.Other")));
    assertFalse(Files.exists(out.resolve("META-INF/services/stale.Service")));
  }
}
