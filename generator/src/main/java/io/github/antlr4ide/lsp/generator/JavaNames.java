package io.github.antlr4ide.lsp.generator;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/** Java names and literals for generated code. */
final class JavaNames {

  private JavaNames() {}

  /**
   * {@code dotconfig} gives {@code Dotconfig}, {@code kernel-config} gives {@code KernelConfig}.
   */
  static String className(String id) {
    return Arrays.stream(id.split("-"))
        .filter(part -> !part.isEmpty())
        .map(part -> part.substring(0, 1).toUpperCase(Locale.ROOT) + part.substring(1))
        .collect(Collectors.joining());
  }

  /** A Java string literal, quotes included. */
  static String quote(String text) {
    var quoted = new StringBuilder("\"");
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '"' -> quoted.append("\\\"");
        case '\\' -> quoted.append("\\\\");
        case '\n' -> quoted.append("\\n");
        case '\r' -> quoted.append("\\r");
        case '\t' -> quoted.append("\\t");
        default -> {
          if (c < ' ') {
            quoted.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
          } else {
            quoted.append(c);
          }
        }
      }
    }
    return quoted.append('"').toString();
  }

  /** {@code at.jku.weiner} gives {@code at/jku/weiner}. */
  static String packagePath(String packageName) {
    return packageName.replace('.', '/');
  }
}
