package io.github.antlr4ide.lsp.gradle;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.gradle.api.GradleException;

/**
 * The Node that packages a .vsix, downloaded from {@code nodejs.org} once per version and platform
 * into a cache folder, so that no machine needs Node installed. The download is checked against the
 * release's {@code SHASUMS256.txt}. The plug-in downloads it itself rather than through a Gradle
 * repository, as a build whose settings forbid project repositories would reject one.
 */
final class NodeDistribution {

  static final String DIST_URL = "https://nodejs.org/dist/";

  /** Unpacks the parts of a Node archive that the plug-in needs into a folder. */
  interface Unpacker {
    void unpack(Path archive, Platform platform, Path target);
  }

  /**
   * A platform that Node is released for.
   *
   * @param os {@code linux}, {@code darwin} or {@code win}
   * @param arch {@code x64} or {@code arm64}
   */
  record Platform(String os, String arch) {

    static Platform current() {
      return of(System.getProperty("os.name"), System.getProperty("os.arch"));
    }

    /** The platform for Java's {@code os.name} and {@code os.arch}. */
    static Platform of(String osName, String osArch) {
      String name = osName.toLowerCase(Locale.ROOT);
      String os;
      if (name.startsWith("windows")) {
        os = "win";
      } else if (name.startsWith("mac") || name.startsWith("darwin")) {
        os = "darwin";
      } else if (name.startsWith("linux")) {
        os = "linux";
      } else {
        throw new GradleException("There is no Node to package a .vsix on " + osName);
      }
      String arch =
          switch (osArch.toLowerCase(Locale.ROOT)) {
            case "amd64", "x86_64", "x64" -> "x64";
            case "aarch64", "arm64" -> "arm64";
            default ->
                throw new GradleException(
                    "There is no Node to package a .vsix on " + osName + " " + osArch);
          };
      return new Platform(os, arch);
    }

    boolean windows() {
      return os.equals("win");
    }

    /** The release's folder name, such as {@code node-v26.15.1-linux-x64}. */
    String folder(String version) {
      return "node-v" + version + "-" + os + "-" + arch;
    }

    /** The release's archive: a zip on Windows, else a gzipped tar. */
    String archive(String version) {
      return folder(version) + (windows() ? ".zip" : ".tar.gz");
    }

    /** The node executable in an unpacked release. */
    Path node(Path home) {
      return windows() ? home.resolve("node.exe") : home.resolve("bin/node");
    }

    /** npm's folder in an unpacked release, relative to it. */
    String npmFolder() {
      return windows() ? "node_modules/npm" : "lib/node_modules/npm";
    }

    /** npm's command line script in an unpacked release. */
    Path npm(Path home) {
      return home.resolve(npmFolder()).resolve("bin/npm-cli.js");
    }
  }

  private final URI distribution;
  private final String version;
  private final Platform platform;
  private final Path cache;

  /**
   * @param distribution where the releases are, such as {@link #DIST_URL}
   * @param version the Node version, such as {@code 26.15.1}
   * @param platform the platform to download for
   * @param cache the folder that holds the unpacked releases
   */
  NodeDistribution(URI distribution, String version, Platform platform, Path cache) {
    this.distribution = distribution;
    this.version = version;
    this.platform = platform;
    this.cache = cache;
  }

  Platform platform() {
    return platform;
  }

  /** The unpacked release's folder, which {@link #install} fills. */
  Path home() {
    return cache.resolve(platform.folder(version));
  }

  /**
   * Downloads and unpacks the release unless it is in the cache already.
   *
   * @param offline whether Gradle runs with {@code --offline}, which allows no download
   * @return the unpacked release's folder
   */
  Path install(Unpacker unpacker, boolean offline) {
    Path home = home();
    if (Files.isDirectory(home)) {
      return home;
    }
    if (offline) {
      throw new GradleException(
          "Node "
              + version
              + " is needed to package the .vsix, but Gradle is offline. Build once online, and it"
              + " stays in "
              + cache);
    }
    return CachedInstall.once(
        home,
        tmp -> {
          String name = platform.archive(version);
          Path archive = tmp.resolve(name);
          download(name, archive);
          String expected =
              checksum(name, new String(fetch("SHASUMS256.txt"), StandardCharsets.UTF_8));
          String actual = sha256(archive);
          if (!actual.equals(expected)) {
            throw new GradleException(
                name + " has the SHA-256 " + actual + ", but SHASUMS256.txt says " + expected);
          }
          Path unpacked = tmp.resolve("unpacked");
          unpacker.unpack(archive, platform, unpacked);
          return unpacked.resolve(platform.folder(version));
        });
  }

  private static final Pattern SHASUM_LINE = Pattern.compile("(\\p{XDigit}{64})\\s+(\\S+)");

  /** The SHA-256 that a release's {@code SHASUMS256.txt} gives for one of its files. */
  static String checksum(String file, String shasums) {
    for (String line : shasums.lines().toList()) {
      Matcher m = SHASUM_LINE.matcher(line.trim());
      if (m.matches() && m.group(2).equals(file)) {
        return m.group(1).toLowerCase(Locale.ROOT);
      }
    }
    throw new GradleException("SHASUMS256.txt of Node has no checksum for " + file);
  }

  static String sha256(Path file) {
    try (InputStream in = Files.newInputStream(file)) {
      return sha256(in);
    } catch (IOException e) {
      throw new GradleException("Cannot read " + file, e);
    }
  }

  static String sha256(InputStream in) throws IOException {
    MessageDigest digest;
    try {
      digest = MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("Java has no SHA-256", e);
    }
    byte[] buffer = new byte[1 << 16];
    for (int n = in.read(buffer); n > 0; n = in.read(buffer)) {
      digest.update(buffer, 0, n);
    }
    return HexFormat.of().formatHex(digest.digest());
  }

  private URI uri(String file) {
    return distribution.resolve("v" + version + "/" + file);
  }

  private byte[] fetch(String file) {
    return send(file, HttpResponse.BodyHandlers.ofByteArray()).body();
  }

  private void download(String file, Path target) {
    send(file, HttpResponse.BodyHandlers.ofFile(target));
  }

  private <T> HttpResponse<T> send(String file, HttpResponse.BodyHandler<T> handler) {
    URI uri = uri(file);
    // The default proxy selector follows the http(s).proxyHost properties, as Gradle does.
    HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build();
    try {
      HttpResponse<T> response = client.send(HttpRequest.newBuilder(uri).GET().build(), handler);
      if (response.statusCode() != 200) {
        throw new GradleException("Cannot download " + uri + ": HTTP " + response.statusCode());
      }
      return response;
    } catch (IOException e) {
      throw new GradleException("Cannot download " + uri + ": " + e.getMessage(), e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new GradleException("Interrupted while downloading " + uri, e);
    }
  }
}
