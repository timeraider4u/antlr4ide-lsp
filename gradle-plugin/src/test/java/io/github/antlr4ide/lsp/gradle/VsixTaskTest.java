package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.gradle.NodeDistribution.Platform;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

class VsixTaskTest {

  private static final String FOLDER = "node-v1.2.3-linux-x64";

  @TempDir Path dir;

  private VsixTask task() {
    Project project =
        ProjectBuilder.builder().withProjectDir(dir.resolve("project").toFile()).build();
    VsixTask task = project.getTasks().register("vsix", VsixTask.class).get();
    task.getExtensionDirectory().set(dir.resolve("extension").toFile());
    task.getVsixFile().set(dir.resolve("out/lang-1.0.0.vsix").toFile());
    task.getNodeVersion().set("1.2.3");
    task.getVsceLock().set(VsixTask.vsceLockHash());
    task.getNodeDistributionUrl().set("http://127.0.0.1:9/");
    task.getToolsDirectory().set(dir.resolve("tools").toFile());
    task.getOffline().set(false);
    return task;
  }

  @Test
  void commandLines() {
    Path vsce = Path.of("vsce");
    assertEquals(
        List.of(
            "vsce", "package", "--no-dependencies", "--ignoreFile", "ignore", "--out", "x.vsix"),
        VsixTask.vsceArguments(vsce, Path.of("ignore"), Path.of("x.vsix")));
    assertEquals(
        List.of("npm-cli.js", "ci", "--ignore-scripts", "--no-audit", "--no-fund"),
        VsixTask.npmArguments(Path.of("npm-cli.js")));
  }

  @Test
  void theLockHashIsTheShippedLockFiles() throws IOException {
    try (InputStream in = VsixTask.class.getResourceAsStream("vsce/package-lock.json")) {
      assertEquals(NodeDistribution.sha256(in), VsixTask.vsceLockHash());
    }
    assertTrue(VsixTask.class.getResource("vsce/package.json") != null);
  }

  /** A tar entry: a 512-byte header, then the content padded to 512 bytes. */
  private static void tarEntry(OutputStream out, String name, char type, byte[] body, int mode)
      throws IOException {
    byte[] header = new byte[512];
    put(header, 0, name);
    put(header, 100, String.format("%07o", mode));
    put(header, 108, "0000000");
    put(header, 116, "0000000");
    put(header, 124, String.format("%011o", type == '0' ? body.length : 0));
    put(header, 136, "00000000000");
    header[156] = (byte) type;
    if (type == '2') {
      put(header, 157, "../lib/node_modules/npm/bin/npm-cli.js");
    }
    put(header, 257, "ustar");
    put(header, 263, "00");
    java.util.Arrays.fill(header, 148, 156, (byte) ' ');
    int sum = 0;
    for (byte b : header) {
      sum += b & 0xff;
    }
    put(header, 148, String.format("%06o", sum) + "\0 ");
    out.write(header);
    if (type == '0') {
      out.write(body);
      out.write(new byte[(512 - body.length % 512) % 512]);
    }
  }

  private static void put(byte[] header, int at, String text) {
    byte[] bytes = text.getBytes(StandardCharsets.US_ASCII);
    System.arraycopy(bytes, 0, header, at, bytes.length);
  }

  private static byte[] utf8(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  @Test
  @DisabledOnOs(OS.WINDOWS)
  void unpacksNodeAndNpmFromATar() throws IOException {
    Path archive = dir.resolve(FOLDER + ".tar.gz");
    var tar = new ByteArrayOutputStream();
    tarEntry(tar, FOLDER + "/bin/node", '0', utf8("node"), 0755);
    tarEntry(tar, FOLDER + "/bin/npm", '2', new byte[0], 0777);
    tarEntry(tar, FOLDER + "/lib/node_modules/npm/bin/npm-cli.js", '0', utf8("npm"), 0644);
    tarEntry(tar, FOLDER + "/include/node/node.h", '0', utf8("h"), 0644);
    tarEntry(tar, FOLDER + "/LICENSE", '0', utf8("MIT"), 0644);
    tar.write(new byte[1024]);
    try (var gz = new GZIPOutputStream(Files.newOutputStream(archive))) {
      gz.write(tar.toByteArray());
    }
    Path target = dir.resolve("unpacked");
    var linux = new Platform("linux", "x64");
    task().unpack(archive, linux, target);
    Path home = target.resolve(FOLDER);
    assertEquals("node", Files.readString(linux.node(home)));
    assertEquals(
        "rwxr-xr-x",
        PosixFilePermissions.toString(Files.getPosixFilePermissions(linux.node(home))));
    assertEquals("npm", Files.readString(linux.npm(home)));
    assertEquals("MIT", Files.readString(home.resolve("LICENSE")));
    assertTrue(Files.notExists(home.resolve("bin/npm")));
    assertTrue(Files.notExists(home.resolve("include")));
  }

  @Test
  void unpacksNodeAndNpmFromAZip() throws IOException {
    String folder = "node-v1.2.3-win-x64";
    Path archive = dir.resolve(folder + ".zip");
    try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
      for (String name : List.of("node.exe", "node_modules/npm/bin/npm-cli.js", "npm.cmd")) {
        zip.putNextEntry(new ZipEntry(folder + "/" + name));
        zip.write(utf8(name));
        zip.closeEntry();
      }
    }
    Path target = dir.resolve("unpacked");
    var windows = new Platform("win", "x64");
    task().unpack(archive, windows, target);
    Path home = target.resolve(folder);
    assertEquals("node.exe", Files.readString(windows.node(home)));
    assertEquals("node_modules/npm/bin/npm-cli.js", Files.readString(windows.npm(home)));
    assertTrue(Files.notExists(home.resolve("npm.cmd")));
  }

  /**
   * A stand-in for node in the tools folder: as npm it installs an empty vsce, as vsce it writes
   * the .vsix and logs its arguments.
   */
  private void fakeNode() throws IOException {
    Path node =
        dir.resolve("tools/nodejs").resolve(Platform.current().folder("1.2.3")).resolve("bin/node");
    Files.createDirectories(node.getParent());
    Files.writeString(
        node,
        """
        #!/bin/sh
        echo "$PWD $*" >> "%s"
        case "$2" in
          ci) mkdir -p node_modules/@vscode/vsce && touch node_modules/@vscode/vsce/vsce ;;
          package) echo vsix > "$7" ;;
        esac
        """
            .formatted(dir.resolve("log")));
    node.toFile().setExecutable(true);
  }

  @Test
  @DisabledOnOs(OS.WINDOWS)
  void installsVsceOnceAndPackages() throws IOException {
    fakeNode();
    Files.createDirectories(dir.resolve("extension"));
    VsixTask task = task();
    task.packageVsix();
    task.packageVsix();
    assertEquals("vsix\n", Files.readString(dir.resolve("out/lang-1.0.0.vsix")));
    List<String> log = Files.readAllLines(dir.resolve("log"));
    assertEquals(3, log.size(), log.toString());
    Path vsce = dir.resolve("tools/vsce").resolve(VsixTask.vsceLockHash().substring(0, 16));
    assertTrue(log.get(0).endsWith(" ci --ignore-scripts --no-audit --no-fund"), log.get(0));
    assertTrue(Files.isRegularFile(vsce.resolve("package-lock.json")));
    assertTrue(log.get(1).startsWith(dir.resolve("extension") + " "), log.get(1));
    assertTrue(log.get(1).contains(vsce.resolve("node_modules/@vscode/vsce/vsce") + " package"));
    assertEquals(log.get(1), log.get(2));
  }

  @Test
  @DisabledOnOs(OS.WINDOWS)
  void offlineWithoutVsceFails() throws IOException {
    fakeNode();
    VsixTask task = task();
    task.getOffline().set(true);
    var e = assertThrows(GradleException.class, task::packageVsix);
    assertTrue(e.getMessage().startsWith("vsce is needed"), e.getMessage());
  }
}
