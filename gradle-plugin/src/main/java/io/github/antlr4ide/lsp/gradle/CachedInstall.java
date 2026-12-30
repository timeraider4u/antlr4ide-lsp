package io.github.antlr4ide.lsp.gradle;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * A tool installed once into a cache folder that several builds may share. Each install is made in
 * a temporary folder next to the target and then moved into place in one step, so that a build
 * never sees a half-made install, and two builds that install at once both end with a whole one.
 */
final class CachedInstall {

  /** Makes an install in a temporary folder and says which folder in it becomes the target. */
  interface Installer {
    Path install(Path tmp) throws IOException;
  }

  private CachedInstall() {}

  /** The target folder; made by the installer unless it exists already. */
  static Path once(Path target, Installer installer) {
    if (Files.isDirectory(target)) {
      return target;
    }
    Path tmp = target.resolveSibling(".tmp-" + target.getFileName() + "-" + UUID.randomUUID());
    try {
      Files.createDirectories(tmp);
      Path made = installer.install(tmp);
      try {
        Files.move(made, target, StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException e) {
        // Another build was quicker, and its install is as good as this one. File systems report
        // the taken target differently, as a file or a folder that exists or is not empty.
        if (!Files.isDirectory(target)) {
          throw e;
        }
      }
      return target;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } finally {
      delete(tmp);
    }
  }

  static void delete(Path folder) {
    if (!Files.exists(folder)) {
      return;
    }
    try (Stream<Path> paths = Files.walk(folder)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(path);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
