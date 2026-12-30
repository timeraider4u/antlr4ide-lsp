package io.github.antlr4ide.lsp.gradle;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * The versions a pack's build gets: the plug-in's own, for the antlr4ide-lsp artifacts, the ANTLR
 * version they are built with, and the Node that packages a .vsix.
 *
 * @param version the antlr4ide-lsp version
 * @param antlr the ANTLR version
 * @param node the Node version, such as {@code 26.15.1}
 */
record PluginVersions(String version, String antlr, String node) {

  static PluginVersions load() {
    try (InputStream in = PluginVersions.class.getResourceAsStream("plugin.properties")) {
      if (in == null) {
        throw new IllegalStateException("plugin.properties is missing from the plug-in jar");
      }
      var properties = new Properties();
      properties.load(in);
      return new PluginVersions(
          properties.getProperty("version"),
          properties.getProperty("antlrVersion"),
          properties.getProperty("nodejsVersion"));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** {@code io.github.antlr4ide:antlr4ide-lsp-<name>} at the plug-in's version. */
  String artifact(String name) {
    return "io.github.antlr4ide:antlr4ide-lsp-" + name + ":" + version;
  }
}
