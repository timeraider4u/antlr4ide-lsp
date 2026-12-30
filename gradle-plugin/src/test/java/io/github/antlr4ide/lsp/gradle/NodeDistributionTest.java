package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import io.github.antlr4ide.lsp.gradle.NodeDistribution.Platform;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.gradle.api.GradleException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NodeDistributionTest {

  private static final String VERSION = "1.2.3";
  private static final Platform LINUX = new Platform("linux", "x64");
  private static final byte[] ARCHIVE = "not really a tar".getBytes(StandardCharsets.UTF_8);

  @TempDir Path dir;

  private HttpServer server;
  private final Map<String, byte[]> files = new HashMap<>();
  private final List<String> requests = new ArrayList<>();

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/",
        exchange -> {
          String path = exchange.getRequestURI().getPath();
          requests.add(path);
          byte[] body = files.get(path);
          exchange.sendResponseHeaders(body == null ? 404 : 200, body == null ? -1 : body.length);
          if (body != null) {
            exchange.getResponseBody().write(body);
          }
          exchange.close();
        });
    server.start();
  }

  @AfterEach
  void stopServer() {
    server.stop(0);
  }

  private void serveRelease(String checksum) {
    files.put("/dist/v1.2.3/node-v1.2.3-linux-x64.tar.gz", ARCHIVE);
    files.put(
        "/dist/v1.2.3/SHASUMS256.txt",
        ("0000000000000000000000000000000000000000000000000000000000000000  node-v1.2.3.tar.gz\n"
                + checksum
                + "  node-v1.2.3-linux-x64.tar.gz\n")
            .getBytes(StandardCharsets.UTF_8));
  }

  private NodeDistribution node() {
    URI dist = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/dist/");
    return new NodeDistribution(dist, VERSION, LINUX, dir.resolve("cache"));
  }

  /** Unpacks as a real release would: one folder named like the release, with bin/node in it. */
  private final List<Path> unpacked = new ArrayList<>();

  private void unpack(Path archive, Platform platform, Path target) {
    unpacked.add(archive);
    try {
      assertEquals(ARCHIVE.length, Files.size(archive));
      Path node = platform.node(target.resolve(platform.folder(VERSION)));
      Files.createDirectories(node.getParent());
      Files.writeString(node, "node");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  void platformsFromJavasNames() {
    assertEquals(new Platform("linux", "x64"), Platform.of("Linux", "amd64"));
    assertEquals(new Platform("linux", "arm64"), Platform.of("Linux", "aarch64"));
    assertEquals(new Platform("darwin", "arm64"), Platform.of("Mac OS X", "aarch64"));
    assertEquals(new Platform("darwin", "x64"), Platform.of("Darwin", "x86_64"));
    assertEquals(new Platform("win", "x64"), Platform.of("Windows 11", "amd64"));
    assertEquals(new Platform("win", "arm64"), Platform.of("Windows 11", "arm64"));
    var os = assertThrows(GradleException.class, () -> Platform.of("FreeBSD", "amd64"));
    assertTrue(os.getMessage().contains("FreeBSD"), os.getMessage());
    var arch = assertThrows(GradleException.class, () -> Platform.of("Linux", "s390x"));
    assertTrue(arch.getMessage().contains("s390x"), arch.getMessage());
    assertTrue(Platform.current().os().matches("linux|darwin|win"));
  }

  @Test
  void releaseFilesPerPlatform() {
    Path home = Path.of("home");
    assertEquals("node-v1.2.3-linux-x64.tar.gz", LINUX.archive(VERSION));
    assertEquals(home.resolve("bin/node"), LINUX.node(home));
    assertEquals(home.resolve("lib/node_modules/npm/bin/npm-cli.js"), LINUX.npm(home));
    var windows = new Platform("win", "x64");
    assertEquals("node-v1.2.3-win-x64.zip", windows.archive(VERSION));
    assertEquals(home.resolve("node.exe"), windows.node(home));
    assertEquals(home.resolve("node_modules/npm/bin/npm-cli.js"), windows.npm(home));
  }

  @Test
  void checksumsFromShasums() {
    String sum = "AB".repeat(32);
    assertEquals("ab".repeat(32), NodeDistribution.checksum("a.zip", "\n" + sum + "  a.zip\n"));
    var e =
        assertThrows(GradleException.class, () -> NodeDistribution.checksum("b.zip", sum + " a"));
    assertTrue(e.getMessage().contains("b.zip"), e.getMessage());
  }

  @Test
  void sha256() throws IOException {
    String abc = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    var in = new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8));
    assertEquals(abc, NodeDistribution.sha256(in));
    Path file = dir.resolve("abc");
    Files.writeString(file, "abc");
    assertEquals(abc, NodeDistribution.sha256(file));
    assertThrows(GradleException.class, () -> NodeDistribution.sha256(dir.resolve("missing")));
  }

  @Test
  void downloadsChecksAndUnpacksOnce() throws IOException {
    serveRelease(NodeDistribution.sha256(new ByteArrayInputStream(ARCHIVE)));
    NodeDistribution node = node();
    Path home = node.install(this::unpack, false);
    assertEquals(dir.resolve("cache/node-v1.2.3-linux-x64"), home);
    assertEquals("node", Files.readString(LINUX.node(home)));
    // Nothing but the release is left in the cache.
    try (var listing = Files.list(dir.resolve("cache"))) {
      assertEquals(List.of(home), listing.toList());
    }
    assertEquals(2, requests.size());
    // The next build finds it, also offline.
    assertEquals(home, node.install(this::unpack, true));
    assertEquals(2, requests.size());
    assertEquals(1, unpacked.size());
  }

  @Test
  void aWrongChecksumFails() {
    serveRelease("cd".repeat(32));
    var e = assertThrows(GradleException.class, () -> node().install(this::unpack, false));
    assertTrue(e.getMessage().contains("SHASUMS256.txt says " + "cd".repeat(32)), e.getMessage());
    assertTrue(unpacked.isEmpty());
    assertFalse(Files.exists(node().home()));
  }

  @Test
  void aMissingReleaseFails() {
    var e = assertThrows(GradleException.class, () -> node().install(this::unpack, false));
    assertTrue(e.getMessage().contains("HTTP 404"), e.getMessage());
  }

  @Test
  void noServerFails() {
    server.stop(0);
    var e = assertThrows(GradleException.class, () -> node().install(this::unpack, false));
    assertTrue(e.getMessage().startsWith("Cannot download"), e.getMessage());
  }

  @Test
  void anInterruptedDownloadFails() {
    Thread.currentThread().interrupt();
    try {
      var e = assertThrows(GradleException.class, () -> node().install(this::unpack, false));
      assertTrue(e.getMessage().startsWith("Interrupted"), e.getMessage());
      assertTrue(Thread.currentThread().isInterrupted());
    } finally {
      Thread.interrupted();
    }
  }

  @Test
  void offlineWithoutTheReleaseFails() {
    var e = assertThrows(GradleException.class, () -> node().install(this::unpack, true));
    assertTrue(e.getMessage().contains("Gradle is offline"), e.getMessage());
    assertTrue(requests.isEmpty());
  }
}
