package io.github.antlr4ide.lsp.gradle;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * The versions a pack's build gets: the plug-in's own, for the antlr4ide-lsp artifacts, and the
 * ANTLR version they are built with.
 *
 * @param version the antlr4ide-lsp version
 * @param antlr the ANTLR version
 */
record PluginVersions(String version, String antlr) {

  static PluginVersions load() {
    try (InputStream in = PluginVersions.class.getResourceAsStream("plugin.properties")) {
      if (in == null) {
        throw new IllegalStateException("plugin.properties is missing from the plug-in jar");
      }
      var properties = new Properties();
      properties.load(in);
      return new PluginVersions(
          properties.getProperty("version"), properties.getProperty("antlrVersion"));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** {@code io.github.antlr4ide:antlr4ide-lsp-<name>} at the plug-in's version. */
  String artifact(String name) {
    return "io.github.antlr4ide:antlr4ide-lsp-" + name + ":" + version;
  }
}
