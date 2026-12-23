package io.github.antlr4ide.lsp.testkit;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Where go to definition and find references must lead from one caret marker. An entry of {@code
 * foo.g4.navigation.json}, one per marker in the order of the markers. Positions are {@code
 * "line:column"}, 1-based, of the start of each name:
 *
 * <pre>
 * [
 *   { "definition": ["12:1"], "references": ["3:9", "12:1", "20:5"] },
 *   { "definition": [] }
 * ]
 * </pre>
 *
 * <p>References include the definition itself. A key left out is not checked.
 *
 * @param definition where go to definition must lead, or null to skip the check
 * @param references every reference that must be found, or null to skip the check
 */
public record NavigationExpectation(List<String> definition, List<String> references) {

  public static List<NavigationExpectation> read(Path file) throws IOException {
    return JsonEntries.read(
        file,
        "one entry per caret marker",
        Set.of("definition", "references"),
        o -> {
          if (o.isEmpty()) {
            throw new IOException("an entry needs definition or references");
          }
          return new NavigationExpectation(positions(o, "definition"), positions(o, "references"));
        });
  }

  private static List<String> positions(JsonObject o, String key) throws IOException {
    List<String> list = JsonEntries.strings(o, key);
    if (list == null) {
      return null;
    }
    for (String p : list) {
      if (!p.matches("\\d+:\\d+")) {
        throw new IOException("'" + p + "' is not line:column");
      }
    }
    return list.stream().sorted(NavigationExpectation::compare).toList();
  }

  /** Orders "line:column" positions by line, then column. */
  static int compare(String a, String b) {
    int line = Integer.compare(part(a, 0), part(b, 0));
    return line != 0 ? line : Integer.compare(part(a, 1), part(b, 1));
  }

  private static int part(String position, int index) {
    int colon = position.indexOf(':');
    return Integer.parseInt(
        index == 0 ? position.substring(0, colon) : position.substring(colon + 1));
  }
}
