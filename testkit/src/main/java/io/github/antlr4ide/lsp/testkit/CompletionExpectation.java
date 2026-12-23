package io.github.antlr4ide.lsp.testkit;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * What completion must offer at one caret marker. An entry of {@code foo.config.completion.json},
 * one per marker in the order of the markers:
 *
 * <pre>
 * [
 *   { "includes": ["y", "n", "m"], "excludes": ["yes"] },
 *   { "empty": true }
 * ]
 * </pre>
 *
 * @param includes labels that must be offered
 * @param excludes labels that must not be offered
 * @param empty whether nothing at all may be offered
 */
public record CompletionExpectation(List<String> includes, List<String> excludes, boolean empty) {

  public static List<CompletionExpectation> read(Path file) throws IOException {
    return JsonEntries.read(
        file,
        "one entry per caret marker",
        Set.of("includes", "excludes", "empty"),
        o -> {
          var expectation =
              new CompletionExpectation(
                  orEmpty(JsonEntries.strings(o, "includes")),
                  orEmpty(JsonEntries.strings(o, "excludes")),
                  o.has("empty") && o.get("empty").getAsBoolean());
          if (expectation.includes().isEmpty()
              && expectation.excludes().isEmpty()
              && !expectation.empty()) {
            throw new IOException("an entry needs includes, excludes or empty");
          }
          return expectation;
        });
  }

  private static List<String> orEmpty(List<String> list) {
    return list == null ? List.of() : list;
  }

  /** A description of what is wrong with the offered labels, or null if they are fine. */
  String problem(List<String> offered) {
    if (empty && !offered.isEmpty()) {
      return "expected nothing, but got " + offered;
    }
    var missing = includes.stream().filter(l -> !offered.contains(l)).toList();
    var unwanted = excludes.stream().filter(offered::contains).toList();
    if (missing.isEmpty() && unwanted.isEmpty()) {
      return null;
    }
    var sb = new StringBuilder();
    if (!missing.isEmpty()) {
      sb.append("missing ").append(missing).append("; ");
    }
    if (!unwanted.isEmpty()) {
      sb.append("must not offer ").append(unwanted).append("; ");
    }
    return sb.append("offered ").append(offered).toString();
  }
}
