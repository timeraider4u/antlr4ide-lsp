package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CachedInstallTest {

  @TempDir Path dir;

  private List<Path> listing() throws IOException {
    return listing(dir);
  }

  private static List<Path> listing(Path folder) throws IOException {
    try (var files = Files.list(folder)) {
      return files.toList();
    }
  }

  @Test
  void installsIntoTheTarget() throws IOException {
    Path target = dir.resolve("tool");
    Path made =
        CachedInstall.once(
            target,
            tmp -> {
              Path folder = Files.createDirectories(tmp.resolve("made/sub"));
              Files.writeString(folder.resolve("file"), "x");
              return tmp.resolve("made");
            });
    assertEquals(target, made);
    assertEquals("x", Files.readString(target.resolve("sub/file")));
    assertEquals(List.of(target), listing());
  }

  @Test
  void anExistingTargetIsKept() throws IOException {
    Path target = Files.createDirectories(dir.resolve("tool"));
    assertEquals(
        target,
        CachedInstall.once(
            target,
            tmp -> {
              throw new AssertionError("not installed again");
            }));
  }

  @Test
  void anotherBuildsInstallWins() throws IOException {
    Path target = dir.resolve("tool");
    Path made =
        CachedInstall.once(
            target,
            tmp -> {
              // Another build moves its install into place meanwhile.
              Files.createDirectories(target);
              Files.writeString(target.resolve("theirs"), "");
              Path mine = Files.createDirectories(tmp.resolve("mine"));
              Files.writeString(mine.resolve("mine"), "");
              return mine;
            });
    assertEquals(target, made);
    assertEquals(List.of(target.resolve("theirs")), listing(target));
    assertEquals(List.of(target), listing());
  }

  @Test
  void aFailedInstallLeavesNothing() throws IOException {
    Path target = dir.resolve("tool");
    assertThrows(
        UncheckedIOException.class,
        () ->
            CachedInstall.once(
                target,
                tmp -> {
                  Files.writeString(tmp.resolve("half"), "");
                  throw new IOException("no network");
                }));
    assertEquals(List.of(), listing());
  }

  @Test
  void aFailedMoveFails() throws IOException {
    Path target = dir.resolve("tool");
    assertThrows(
        UncheckedIOException.class, () -> CachedInstall.once(target, tmp -> tmp.resolve("none")));
    assertEquals(List.of(), listing());
  }

  @Test
  void deleteIgnoresAMissingFolder() {
    CachedInstall.delete(dir.resolve("missing"));
  }
}
