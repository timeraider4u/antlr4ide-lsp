package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;

/** The scaffold's file templates, with {@code {{name}}} placeholders, and the build's versions. */
final class Templates {

  private Templates() {}

  static String fill(String template, Map<String, String> values) {
    String text = resource(template);
    for (var entry : values.entrySet()) {
      text = text.replace("{{" + entry.getKey() + "}}", entry.getValue());
    }
    return text;
  }

  /** The generator's own version and the ANTLR version it was built with. */
  static Properties versions() {
    var properties = new Properties();
    try (InputStream in = open("generator.properties")) {
      properties.load(in);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return properties;
  }

  private static String resource(String name) {
    try (InputStream in = open(name)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static InputStream open(String name) throws IOException {
    InputStream in = Templates.class.getResourceAsStream(name);
    if (in == null) {
      throw new IOException("missing resource " + name);
    }
    return in;
  }
}
