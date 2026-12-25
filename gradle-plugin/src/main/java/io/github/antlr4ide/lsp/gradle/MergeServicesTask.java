package io.github.antlr4ide.lsp.gradle;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.tasks.Classpath;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.TaskAction;

/**
 * Merges the {@code META-INF/services} files of a class path, jars and folders alike, so that a jar
 * built from all of them still finds every pack: a plain copy would keep only the first file of
 * each name.
 */
public abstract class MergeServicesTask extends DefaultTask {

  private static final String SERVICES = "META-INF/services/";

  /** The jars and class folders whose service files are merged. */
  @Classpath
  public abstract ConfigurableFileCollection getClasspath();

  /** Where the merged {@code META-INF/services} files go. */
  @OutputDirectory
  public abstract DirectoryProperty getOutputDirectory();

  @TaskAction
  void merge() throws IOException {
    Map<String, Set<String>> merged = new TreeMap<>();
    for (File file : getClasspath().getFiles()) {
      if (file.isDirectory()) {
        readFolder(file.toPath(), merged);
      } else if (file.isFile()) {
        readJar(file, merged);
      }
    }
    Path out = getOutputDirectory().get().getAsFile().toPath();
    deleteTree(out);
    for (var entry : merged.entrySet()) {
      Path target = out.resolve(SERVICES + entry.getKey());
      Files.createDirectories(target.getParent());
      Files.writeString(target, String.join("\n", entry.getValue()) + "\n");
    }
  }

  private static void readFolder(Path root, Map<String, Set<String>> merged) throws IOException {
    Path services = root.resolve(SERVICES);
    if (!Files.isDirectory(services)) {
      return;
    }
    try (Stream<Path> files = Files.list(services)) {
      for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
        add(merged, file.getFileName().toString(), Files.readString(file));
      }
    }
  }

  private static void readJar(File jar, Map<String, Set<String>> merged) throws IOException {
    try (var zip = new ZipFile(jar)) {
      for (ZipEntry entry : zip.stream().toList()) {
        String name = entry.getName();
        if (entry.isDirectory() || !name.startsWith(SERVICES)) {
          continue;
        }
        try (InputStream in = zip.getInputStream(entry)) {
          String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
          add(merged, name.substring(SERVICES.length()), text);
        }
      }
    }
  }

  private static void deleteTree(Path dir) throws IOException {
    if (!Files.exists(dir)) {
      return;
    }
    try (Stream<Path> paths = Files.walk(dir)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(path);
      }
    }
  }

  /** The service's provider names, without comments and blank lines, each once. */
  private static void add(Map<String, Set<String>> merged, String service, String text) {
    Set<String> names = merged.computeIfAbsent(service, s -> new LinkedHashSet<>());
    for (String line : text.split("\n", -1)) {
      int comment = line.indexOf('#');
      String name = (comment >= 0 ? line.substring(0, comment) : line).trim();
      if (!name.isEmpty()) {
        names.add(name);
      }
    }
  }
}
