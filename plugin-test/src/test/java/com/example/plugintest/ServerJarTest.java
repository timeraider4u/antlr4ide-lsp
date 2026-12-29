package com.example.plugintest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;

/**
 * Both packs in the server jar, each in its package: calc in the group plus its folder's name,
 * greet in the package its grammar's {@code @header} sets, with its lexer and parser.
 */
class ServerJarTest {

  private static final Path JAR = Path.of(System.getProperty("antlr4ide.serverJar"));

  @Test
  void findsBothPacksInTheirPackages() throws Exception {
    URL[] urls = {JAR.toUri().toURL()};
    // Only the jar: nothing from the test's own class path.
    try (var loader = new URLClassLoader(urls, ClassLoader.getPlatformClassLoader())) {
      Class<?> pack = loader.loadClass("io.github.antlr4ide.lsp.pack.LanguagePack");
      List<String> packs =
          ServiceLoader.load(pack, loader).stream()
              .map(provider -> provider.type().getName())
              .sorted()
              .toList();
      assertEquals(
          List.of("com.example.plugintest.calc.CalcPack", "org.example.greet.GreetPack"), packs);
      for (String parser :
          List.of(
              "com.example.plugintest.calc.CalcParser",
              "org.example.greet.GreetLexer",
              "org.example.greet.GreetParser")) {
        assertEquals(parser, loader.loadClass(parser).getName());
      }
    }
  }
}
