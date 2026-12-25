package at.jku.weiner.kefax.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;

/** The server jar as people run it: one jar, every pack found. */
class ServerJarTest {

  private static final Path JAR = Path.of(System.getProperty("antlr4ide.serverJar"));

  @Test
  void runsTheServer() throws IOException {
    try (var jar = new JarFile(JAR.toFile())) {
      assertEquals(
          "io.github.antlr4ide.lsp.core.ServerLauncher",
          jar.getManifest().getMainAttributes().getValue("Main-Class"));
    }
  }

  @Test
  void findsEveryPack() throws Exception {
    URL[] urls = {JAR.toUri().toURL()};
    // Only the jar: nothing from the test's own class path.
    try (var loader = new URLClassLoader(urls, ClassLoader.getPlatformClassLoader())) {
      Class<?> pack = loader.loadClass("io.github.antlr4ide.lsp.pack.LanguagePack");
      List<String> ids = new ArrayList<>();
      for (Object each : ServiceLoader.load(pack, loader)) {
        ids.add((String) pack.getMethod("id").invoke(each));
      }
      ids.sort(null);
      assertEquals(List.of("cmdargs", "dotconfig", "kbuild"), ids);
    }
  }
}
